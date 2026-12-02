// User preferences shown in the settings page.
// The theme (ThemeProvider, dark mode), the language (I18nProvider) and the preferences of preferences.ts (text size
// and playback) are applied and saved on this device. Privacy is only kept in the page state for now: applying and
// saving it is still to be done.
// Labels shown to users live in src/i18n/messages; LANGUAGES keeps each language name in that language.

/** Theme chosen by the user; `system` follows the operating system. */
export type Theme = 'light' | 'dark' | 'system';

/** Themes offered in the settings and the theme menu. */
export const THEME_OPTIONS: { value: Theme; label: string }[] = [
  { value: 'light', label: 'Light' },
  { value: 'dark', label: 'Dark' },
  { value: 'system', label: 'System' },
];
/** Supported languages of the interface. */
export type Language = 'en' | 'es' | 'ca';
/** Text sizes offered in the settings. */
export type TextSize = 'small' | 'medium' | 'large';

/** Text size options of the settings. */
export const TEXT_SIZES: { value: TextSize; label: string }[] = [
  { value: 'small', label: 'Small' },
  { value: 'medium', label: 'Medium' },
  { value: 'large', label: 'Large' },
];

/** Not saved yet (see the note above) */
export type PendingSettings = {
  publicProfile: boolean;
  watchHistory: boolean;
};

/** Initial values of the settings that are not saved yet. */
export const DEFAULT_PENDING_SETTINGS: PendingSettings = {
  publicProfile: true,
  watchHistory: true,
};

/** Languages offered in the settings and the language menu, with their own name. */
export const LANGUAGES: { value: Language; label: string }[] = [
  { value: 'en', label: 'English' },
  { value: 'es', label: 'Español' },
  { value: 'ca', label: 'Català' },
];

/** Playback speeds offered in the settings. */
export const PLAYBACK_SPEEDS = [0.5, 0.75, 1, 1.25, 1.5, 2];
