import { render, screen, waitFor } from '@testing-library/react';
import GoogleLoginButton from '../GoogleLoginButton';
import { googleButtonWidth } from '../../auth/googleButtonWidth';
import { I18nProvider } from '../../i18n/I18nProvider';
import { LANGUAGE_STORAGE_KEY } from '../../i18n/languagePreference';
import { getEnv } from '../../utils/Env';
import { loadGoogleIdentity, type GoogleCredentialResponse } from '../../auth/googleIdentity';
import { fetchGoogleClientId } from '../../auth/authApi';

jest.mock('../../utils/Env', () => ({ getEnv: jest.fn() }));
jest.mock('../../auth/googleIdentity', () => ({ loadGoogleIdentity: jest.fn() }));
jest.mock('../../auth/authApi', () => ({ fetchGoogleClientId: jest.fn() }));

const mockedGetEnv = getEnv as jest.Mock;
const mockedLoad = loadGoogleIdentity as jest.Mock;
const mockedFetchClientId = fetchGoogleClientId as jest.Mock;

const initialize = jest.fn();
const renderButton = jest.fn();
const google = { accounts: { id: { initialize, renderButton } } };

const renderButtonWith = (clientId: string) => {
  mockedGetEnv.mockReturnValue({ API_BASE_URL: '/api', MEDIA_BASE_URL: '/media', GOOGLE_CLIENT_ID: clientId });
  const onCredential = jest.fn();
  const onError = jest.fn();
  const view = render(<GoogleLoginButton onCredential={onCredential} onError={onError} />);
  return { onCredential, onError, ...view };
};

describe('GoogleLoginButton', () => {
  beforeEach(() => {
    jest.resetAllMocks();
    mockedLoad.mockResolvedValue(google);
    mockedFetchClientId.mockResolvedValue('');
  });

  it('shows nothing when Google login is not configured', async () => {
    const { container } = renderButtonWith('');

    await waitFor(() => expect(mockedFetchClientId).toHaveBeenCalled());
    expect(container).toBeEmptyDOMElement();
    expect(mockedLoad).not.toHaveBeenCalled();
  });

  it('uses the client id of the backend when the build has none', async () => {
    mockedFetchClientId.mockResolvedValue('backend-client-id');

    renderButtonWith('');

    await waitFor(() =>
      expect(initialize).toHaveBeenCalledWith(expect.objectContaining({ client_id: 'backend-client-id' }))
    );
  });

  it('stays hidden when the backend cannot be reached', async () => {
    mockedFetchClientId.mockRejectedValue(new Error('Network Error'));

    const { container } = renderButtonWith('');

    await waitFor(() => expect(mockedFetchClientId).toHaveBeenCalled());
    expect(container).toBeEmptyDOMElement();
  });

  it('does not ask the backend when the build has a client id', async () => {
    renderButtonWith('client-id');

    await waitFor(() => expect(initialize).toHaveBeenCalled());
    expect(mockedFetchClientId).not.toHaveBeenCalled();
  });

  it("renders Google's button with our client id", async () => {
    renderButtonWith('client-id.apps.googleusercontent.com');

    expect(screen.getByText('or')).toBeInTheDocument();
    await waitFor(() => expect(renderButton).toHaveBeenCalled());
    expect(initialize).toHaveBeenCalledWith(
      expect.objectContaining({ client_id: 'client-id.apps.googleusercontent.com' })
    );
  });

  it('passes the credential chosen in Google to onCredential', async () => {
    const { onCredential } = renderButtonWith('client-id');
    await waitFor(() => expect(initialize).toHaveBeenCalled());

    const { callback } = initialize.mock.calls[0][0] as { callback: (r: GoogleCredentialResponse) => void };
    callback({ credential: 'google-id-token' });

    expect(onCredential).toHaveBeenCalledWith('google-id-token');
  });

  it('reports an error when Google cannot be loaded', async () => {
    mockedLoad.mockRejectedValue(new Error('offline'));

    const { onError } = renderButtonWith('client-id');

    await waitFor(() =>
      expect(onError).toHaveBeenCalledWith('Google login is not available right now. Please try again later.')
    );
  });

  it('does nothing if it is removed before Google loads', async () => {
    const { unmount } = renderButtonWith('client-id');
    unmount();

    await Promise.resolve();
    expect(initialize).not.toHaveBeenCalled();
  });

  it('draws the button as wide as the form fields when there is room', async () => {
    renderButtonWith('client-id');

    // jsdom does not lay out, so the container has no width and the button keeps the width of the fields
    await waitFor(() =>
      expect(renderButton).toHaveBeenCalledWith(expect.any(HTMLElement), expect.objectContaining({ width: 340 }))
    );
  });

  it('draws a narrower button on a narrow phone, so the page does not scroll sideways', async () => {
    const clientWidth = jest.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(290);

    renderButtonWith('client-id');

    await waitFor(() =>
      expect(renderButton).toHaveBeenCalledWith(expect.any(HTMLElement), expect.objectContaining({ width: 290 }))
    );
    clientWidth.mockRestore();
  });

  it("shows the divider and Google's button in the user's language", async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ca');
    mockedGetEnv.mockReturnValue({ API_BASE_URL: '/api', MEDIA_BASE_URL: '/media', GOOGLE_CLIENT_ID: 'client-id' });

    render(
      <I18nProvider>
        <GoogleLoginButton onCredential={jest.fn()} onError={jest.fn()} />
      </I18nProvider>
    );

    expect(screen.getByText('o')).toBeInTheDocument();
    await waitFor(() =>
      expect(renderButton).toHaveBeenCalledWith(expect.any(HTMLElement), expect.objectContaining({ locale: 'ca' }))
    );
    localStorage.clear();
  });
});

describe('googleButtonWidth', () => {
  it('uses the available width between the narrowest width of Google and the width of the fields', () => {
    expect(googleButtonWidth(500)).toBe(340);
    expect(googleButtonWidth(290.6)).toBe(290);
    expect(googleButtonWidth(150)).toBe(200);
  });

  it('keeps the width of the fields when the width is unknown', () => {
    expect(googleButtonWidth(0)).toBe(340);
  });
});
