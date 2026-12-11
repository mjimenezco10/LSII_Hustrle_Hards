import { createContext, useContext } from 'react';
import type { AuthResponse, User } from './authApi';

/** Value of `AuthContext`: the logged-in user (null for visitors) and the session actions. */
export type AuthContextValue = {
  /** null when nobody is logged in */
  user: User | null;
  /** Logs in with the username or the email and the password and keeps the session. */
  login: (usernameOrEmail: string, password: string) => Promise<void>;
  /** Creates an account, logs in and keeps the session. */
  register: (username: string, email: string, password: string) => Promise<void>;
  /** credential: the Google ID token returned by the "Sign in with Google" button */
  loginWithGoogle: (credential: string) => Promise<void>;
  /**
   * Logs out: asks the backend to revoke the tokens, then forgets the session. The session is forgotten even if the
   * backend cannot be reached.
   */
  logout: () => Promise<void>;
  /** Replaces the session with the one returned by a change in the account settings (new token and user) */
  updateSession: (session: AuthResponse) => void;
};

/** Context with the session; read it with {@link useAuth}. */
export const AuthContext = createContext<AuthContextValue | null>(null);

/** Session of the app: the user and the login, register and logout actions. Must be used inside `AuthProvider`. */
export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used inside <AuthProvider>');
  }
  return context;
}
