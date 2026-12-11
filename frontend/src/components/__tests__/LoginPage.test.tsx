import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import LoginPage from '../LoginPage';
import { AuthContext, type AuthContextValue } from '../../auth/authContext';
import { I18nProvider } from '../../i18n/I18nProvider';
import { LANGUAGE_STORAGE_KEY } from '../../i18n/languagePreference';

// Google's real button needs Google's script; this stand-in hands over a fake credential when clicked
jest.mock('../GoogleLoginButton', () => ({
  __esModule: true,
  default: ({ onCredential }: { onCredential: (credential: string) => void }) => (
    <button type="button" onClick={() => onCredential('google-id-token')}>
      Continue with Google
    </button>
  ),
}));

const renderLoginPage = (overrides: Partial<AuthContextValue> = {}, withI18n = false) => {
  const auth: AuthContextValue = {
    user: null,
    login: jest.fn().mockResolvedValue(undefined),
    register: jest.fn().mockResolvedValue(undefined),
    loginWithGoogle: jest.fn().mockResolvedValue(undefined),
    logout: jest.fn(),
    updateSession: jest.fn(),
    ...overrides,
  };
  const onSuccess = jest.fn();
  const page = (
    <AuthContext.Provider value={auth}>
      <LoginPage onSuccess={onSuccess} />
    </AuthContext.Provider>
  );
  render(withI18n ? <I18nProvider>{page}</I18nProvider> : page);
  return { auth, onSuccess };
};

const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });
const submit = (name: string) => fireEvent.click(screen.getByRole('button', { name }));

describe('LoginPage', () => {
  it('shows the login form by default', () => {
    renderLoginPage();

    expect(screen.getByRole('heading', { name: 'Log in' })).toBeInTheDocument();
    expect(screen.getByLabelText('Username or email')).toBeInTheDocument();
    expect(screen.queryByLabelText('Email')).not.toBeInTheDocument();
  });

  it('requires username or email and password to log in', () => {
    const { auth } = renderLoginPage();

    submit('Login');

    expect(screen.getByText('Username or email is required')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('logs in and calls onSuccess', async () => {
    const { auth, onSuccess } = renderLoginPage();

    type('Username or email', ' alice ');
    type('Password', 'password123');
    submit('Login');

    await waitFor(() => expect(onSuccess).toHaveBeenCalled());
    expect(auth.login).toHaveBeenCalledWith('alice', 'password123');
  });

  it('logs in with the email in the same field', async () => {
    const { auth, onSuccess } = renderLoginPage();

    type('Username or email', ' Alice@Mail.com ');
    type('Password', 'password123');
    submit('Login');

    await waitFor(() => expect(onSuccess).toHaveBeenCalled());
    expect(auth.login).toHaveBeenCalledWith('Alice@Mail.com', 'password123');
  });

  it.each([
    ['es', 'Nombre de usuario o correo electrónico'],
    ['ca', "Nom d'usuari o correu electrònic"],
  ])('labels the login field in %s', (language, label) => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
    renderLoginPage({}, true);

    expect(screen.getByLabelText(label)).toBeInTheDocument();
    localStorage.clear();
  });

  it('shows the error returned by the backend on wrong credentials', async () => {
    const { onSuccess } = renderLoginPage({
      login: jest.fn().mockRejectedValue({ response: { data: { message: 'Invalid username, email or password' } } }),
    });

    type('Username or email', 'alice');
    type('Password', 'wrong');
    submit('Login');

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid username, email or password');
    expect(onSuccess).not.toHaveBeenCalled();
  });

  it('shows and hides the password', () => {
    renderLoginPage();
    const password = screen.getByLabelText('Password');
    expect(password).toHaveAttribute('type', 'password');

    fireEvent.click(screen.getByRole('button', { name: 'Show password' }));
    expect(password).toHaveAttribute('type', 'text');

    fireEvent.click(screen.getByRole('button', { name: 'Hide password' }));
    expect(password).toHaveAttribute('type', 'password');
  });

  it('switches to the register form and back', () => {
    renderLoginPage();

    fireEvent.click(screen.getByRole('button', { name: 'Register' }));
    expect(screen.getByRole('heading', { name: 'Create account' })).toBeInTheDocument();
    expect(screen.getByLabelText('Email')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Log in' }));
    expect(screen.getByRole('heading', { name: 'Log in' })).toBeInTheDocument();
  });

  it('validates the register form before sending it', () => {
    const { auth } = renderLoginPage();
    fireEvent.click(screen.getByRole('button', { name: 'Register' }));

    type('Username', 'al');
    type('Email', 'not-an-email');
    type('Password', 'short');
    fireEvent.submit(screen.getByLabelText('Username').closest('form')!);

    expect(screen.getByText('Username must be between 3 and 30 characters')).toBeInTheDocument();
    expect(screen.getByText('Email is not valid')).toBeInTheDocument();
    expect(screen.getByText('Password must be between 8 and 72 characters')).toBeInTheDocument();
    expect(auth.register).not.toHaveBeenCalled();
  });

  it('rejects usernames with invalid characters and a missing email', () => {
    renderLoginPage();
    fireEvent.click(screen.getByRole('button', { name: 'Register' }));

    type('Username', 'alice smith');
    type('Password', 'password123');
    fireEvent.submit(screen.getByLabelText('Username').closest('form')!);

    expect(screen.getByText("Username can only contain letters, numbers, '.', '_' and '-'")).toBeInTheDocument();
    expect(screen.getByText('Email is required')).toBeInTheDocument();
  });

  it('registers a new user and calls onSuccess', async () => {
    const { auth, onSuccess } = renderLoginPage();
    fireEvent.click(screen.getByRole('button', { name: 'Register' }));

    type('Username', 'alice');
    type('Email', 'alice@mail.com');
    type('Password', 'password123');
    fireEvent.submit(screen.getByLabelText('Username').closest('form')!);

    await waitFor(() => expect(onSuccess).toHaveBeenCalled());
    expect(auth.register).toHaveBeenCalledWith('alice', 'alice@mail.com', 'password123');
  });

  it('shows the backend error next to the field when the email is already registered', async () => {
    renderLoginPage({
      register: jest.fn().mockRejectedValue({
        response: {
          data: { message: 'Email is already registered', fieldErrors: { email: 'Email is already registered' } },
        },
      }),
    });
    fireEvent.click(screen.getByRole('button', { name: 'Register' }));

    type('Username', 'alice');
    type('Email', 'alice@mail.com');
    type('Password', 'password123');
    fireEvent.submit(screen.getByLabelText('Username').closest('form')!);

    expect(await screen.findByRole('alert')).toHaveTextContent('Email is already registered');
    expect(screen.getByLabelText('Email')).toHaveClass('is-invalid');
  });

  // HH-109: screen readers announce which field is wrong (aria-invalid) and why (aria-describedby to its message)
  describe('accessible errors', () => {
    const field = (label: string) => screen.getByLabelText(label, { selector: 'input' });

    it('links the login errors to their inputs and removes them once corrected', async () => {
      const user = userEvent.setup();
      renderLoginPage();
      expect(field('Username or email')).not.toBeInvalid();
      expect(field('Username or email')).not.toHaveAttribute('aria-describedby');

      await user.click(screen.getByRole('button', { name: 'Login' }));

      expect(field('Username or email')).toBeInvalid();
      expect(field('Username or email')).toHaveAccessibleDescription('Username or email is required');
      expect(field('Password')).toBeInvalid();
      expect(field('Password')).toHaveAccessibleDescription('Password is required');

      await user.type(field('Username or email'), 'alice');
      await user.type(field('Password'), 'password123');
      await user.click(screen.getByRole('button', { name: 'Login' }));

      await waitFor(() => expect(field('Username or email')).not.toBeInvalid());
      expect(field('Username or email')).not.toHaveAttribute('aria-describedby');
      expect(field('Password')).not.toBeInvalid();
      expect(field('Password')).not.toHaveAttribute('aria-describedby');
    });

    it('links every register error to its input', async () => {
      const user = userEvent.setup();
      renderLoginPage();
      await user.click(screen.getByRole('button', { name: 'Register' }));

      await user.type(field('Username'), 'al');
      await user.type(field('Email'), 'not-an-email');
      await user.type(field('Password'), 'short');
      await user.click(screen.getByRole('button', { name: 'Register' }));

      expect(field('Username')).toBeInvalid();
      expect(field('Username')).toHaveAccessibleDescription('Username must be between 3 and 30 characters');
      expect(field('Email')).toBeInvalid();
      expect(field('Email')).toHaveAccessibleDescription('Email is not valid');
      expect(field('Password')).toBeInvalid();
      expect(field('Password')).toHaveAccessibleDescription('Password must be between 8 and 72 characters');
    });

    it('describes the register password with its policy while it has no error', async () => {
      const user = userEvent.setup();
      renderLoginPage();
      await user.click(screen.getByRole('button', { name: 'Register' }));

      expect(field('Password')).not.toBeInvalid();
      expect(field('Password')).toHaveAccessibleDescription('At least 8 characters.');
      expect(field('Username')).not.toHaveAttribute('aria-describedby');
      expect(field('Email')).not.toHaveAttribute('aria-describedby');

      await user.click(screen.getByRole('button', { name: 'Register' }));
      // The error replaces the hint on screen, and so in the description
      expect(field('Password')).toHaveAccessibleDescription('Password is required');

      await user.type(field('Password'), 'password123');
      await user.click(screen.getByRole('button', { name: 'Register' }));
      expect(field('Password')).not.toBeInvalid();
      expect(field('Password')).toHaveAccessibleDescription('At least 8 characters.');
    });

    it('links the errors of the backend to their inputs', async () => {
      const user = userEvent.setup();
      renderLoginPage({
        register: jest.fn().mockRejectedValue({
          response: {
            data: {
              message: 'Invalid data',
              fieldErrors: { username: 'Username is already taken', email: 'Email is already registered' },
            },
          },
        }),
      });
      await user.click(screen.getByRole('button', { name: 'Register' }));

      await user.type(field('Username'), 'alice');
      await user.type(field('Email'), 'alice@mail.com');
      await user.type(field('Password'), 'password123');
      await user.click(screen.getByRole('button', { name: 'Register' }));

      expect(await screen.findByRole('alert')).toHaveTextContent('Invalid data');
      expect(field('Username')).toBeInvalid();
      expect(field('Username')).toHaveAccessibleDescription('Username is already taken');
      expect(field('Email')).toBeInvalid();
      expect(field('Email')).toHaveAccessibleDescription('Email is already registered');
      expect(field('Password')).not.toBeInvalid();
      expect(field('Password')).toHaveAccessibleDescription('At least 8 characters.');
    });
  });

  it('logs in with Google and calls onSuccess', async () => {
    const { auth, onSuccess } = renderLoginPage();

    submit('Continue with Google');

    await waitFor(() => expect(onSuccess).toHaveBeenCalled());
    expect(auth.loginWithGoogle).toHaveBeenCalledWith('google-id-token');
  });

  it('shows the backend error when the Google login is rejected', async () => {
    const { onSuccess } = renderLoginPage({
      loginWithGoogle: jest.fn().mockRejectedValue({ response: { data: { message: 'Invalid Google credential' } } }),
    });

    submit('Continue with Google');

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid Google credential');
    expect(onSuccess).not.toHaveBeenCalled();
  });

  describe('in another language', () => {
    afterEach(() => localStorage.clear());

    it('shows the form and its validation errors in Spanish', () => {
      localStorage.setItem(LANGUAGE_STORAGE_KEY, 'es');
      renderLoginPage({}, true);

      expect(screen.getByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument();
      submit('Entrar');

      expect(screen.getByText('El nombre de usuario o el correo electrónico es obligatorio')).toBeInTheDocument();
      expect(screen.getByText('La contraseña es obligatoria')).toBeInTheDocument();
    });

    it('shows the registration form in Catalan', () => {
      localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ca');
      renderLoginPage({}, true);

      submit("Registra't");

      expect(screen.getByRole('heading', { name: 'Crea un compte' })).toBeInTheDocument();
      expect(screen.getByLabelText('Correu electrònic')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Mostra la contrasenya' })).toBeInTheDocument();
    });
  });
});
