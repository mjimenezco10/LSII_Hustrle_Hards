import { createContext, useContext } from 'react';
import type { Theme } from '../settings/settings';
import type { ResolvedTheme } from './themePreference';

/** Value of {@link ThemeContext}. */
export type ThemeContextValue = {
  /** What the user chose: light, dark or system (the default) */
  preference: Theme;
  /** What the page is drawn with right now ("system" already resolved) */
  theme: ResolvedTheme;
  /** Changes the chosen theme and remembers it. */
  setPreference: (preference: Theme) => void;
};

/** Context with the theme; read it with {@link useTheme}. */
export const ThemeContext = createContext<ThemeContextValue | null>(null);

/** Theme chosen by the user, the theme in use and its setter. Must be used inside `ThemeProvider`. */
export function useTheme(): ThemeContextValue {
  const context = useContext(ThemeContext);
  if (!context) {
    throw new Error('useTheme must be used inside <ThemeProvider>');
  }
  return context;
}
