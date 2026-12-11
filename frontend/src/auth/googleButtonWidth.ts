/** Widest Google button (in px), the width of the login form fields */
export const GOOGLE_BUTTON_MAX_WIDTH = 340;
/** Narrowest width Google accepts for its button (in px) */
export const GOOGLE_BUTTON_MIN_WIDTH = 200;

/**
 * Width for Google's button: Google only takes a fixed number of pixels, so it is the width available in the form,
 * capped at the width of the fields, so the button never makes a narrow phone scroll sideways (US-14).
 */
export function googleButtonWidth(availableWidth: number): number {
  if (availableWidth <= 0) return GOOGLE_BUTTON_MAX_WIDTH;
  return Math.max(GOOGLE_BUTTON_MIN_WIDTH, Math.min(GOOGLE_BUTTON_MAX_WIDTH, Math.floor(availableWidth)));
}
