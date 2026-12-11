import axios from 'axios';
import {
  fetchCurrentUser,
  fetchGoogleClientId,
  isUnauthorized,
  login,
  loginWithGoogle,
  logout,
  refreshSession,
  register,
  toApiError,
} from '../authApi';

jest.mock('axios');
const mockedAxios = axios as jest.Mocked<typeof axios>;

const authResponse = { token: 'token', user: { id: 1, username: 'alice', email: 'alice@mail.com' } };

describe('authApi', () => {
  beforeEach(() => jest.resetAllMocks());

  it('registers a user', async () => {
    mockedAxios.post.mockResolvedValueOnce({ data: authResponse });

    await expect(register('alice', 'alice@mail.com', 'password123')).resolves.toEqual(authResponse);
    expect(mockedAxios.post).toHaveBeenCalledWith('other/auth/register', {
      username: 'alice',
      email: 'alice@mail.com',
      password: 'password123',
    });
  });

  it('logs a user in', async () => {
    mockedAxios.post.mockResolvedValueOnce({ data: authResponse });

    await expect(login('alice', 'password123')).resolves.toEqual(authResponse);
    expect(mockedAxios.post).toHaveBeenCalledWith('other/auth/login', { username: 'alice', password: 'password123' });
  });

  it('logs a user in with a Google credential', async () => {
    mockedAxios.post.mockResolvedValueOnce({ data: authResponse });

    await expect(loginWithGoogle('google-id-token')).resolves.toEqual(authResponse);
    expect(mockedAxios.post).toHaveBeenCalledWith('other/auth/google', { credential: 'google-id-token' });
  });

  it('fetches the current user with the token', async () => {
    mockedAxios.get.mockResolvedValueOnce({ data: authResponse.user });

    await expect(fetchCurrentUser('token')).resolves.toEqual(authResponse.user);
    expect(mockedAxios.get).toHaveBeenCalledWith('other/auth/me', { headers: { Authorization: 'Bearer token' } });
  });

  it('logs out on the server with the token', async () => {
    mockedAxios.post.mockResolvedValueOnce({ status: 204 });

    await expect(logout('token')).resolves.toBeUndefined();
    expect(mockedAxios.post).toHaveBeenCalledWith('other/auth/logout', null, {
      headers: { Authorization: 'Bearer token' },
    });
  });

  it('renews the session with the refresh token', async () => {
    mockedAxios.post.mockResolvedValueOnce({ data: authResponse });

    await expect(refreshSession('refresh-token')).resolves.toEqual(authResponse);
    expect(mockedAxios.post).toHaveBeenCalledWith('other/auth/refresh', { refreshToken: 'refresh-token' });
  });

  it('reads the Google client id from the backend', async () => {
    mockedAxios.get.mockResolvedValueOnce({ data: { clientId: 'client-id' } });

    await expect(fetchGoogleClientId()).resolves.toBe('client-id');
    expect(mockedAxios.get).toHaveBeenCalledWith('other/auth/google/config');
  });

  it('treats a missing Google client id as disabled', async () => {
    mockedAxios.get.mockResolvedValueOnce({ data: {} });

    await expect(fetchGoogleClientId()).resolves.toBe('');
  });

  it('detects unauthorized errors', () => {
    expect(isUnauthorized({ response: { status: 401 } })).toBe(true);
    expect(isUnauthorized({ response: { status: 500 } })).toBe(false);
    expect(isUnauthorized(new Error('network'))).toBe(false);
  });

  describe('toApiError', () => {
    it('uses the message and field errors sent by the backend', () => {
      const error = { response: { data: { message: 'Invalid data', fieldErrors: { email: 'Email is not valid' } } } };

      expect(toApiError(error)).toEqual({ message: 'Invalid data', fieldErrors: { email: 'Email is not valid' } });
    });

    it('falls back to a generic message when the backend sends no body', () => {
      expect(toApiError({ response: { data: undefined } })).toEqual({
        message: 'Unexpected error. Please try again.',
        fieldErrors: {},
      });
    });

    it('explains when the server cannot be reached', () => {
      expect(toApiError(new Error('Network Error')).message).toMatch(/could not connect/i);
    });

    it('writes its own messages in the language asked for', () => {
      expect(toApiError(new Error('Network Error'), 'es').message).toBe(
        'No se ha podido conectar con el servidor. Inténtalo de nuevo más tarde.'
      );
      expect(toApiError({ response: { data: undefined } }, 'ca').message).toBe('Error inesperat. Torna-ho a provar.');
    });
  });
});
