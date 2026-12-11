import { useEffect, useId, useRef, type KeyboardEvent, type ReactNode } from 'react';
import { useTranslation } from '../i18n/i18nContext';

type Props = {
  title: string;
  /** What will happen, e.g. what is lost */
  children: ReactNode;
  confirmLabel: string;
  /** Text of the confirm button while `busy` */
  busyLabel: string;
  /** The action is running: the dialog cannot be closed nor confirmed again */
  busy: boolean;
  /** Why the action failed; the dialog stays open to try again */
  error: string | null;
  onConfirm: () => void;
  onCancel: () => void;
};

/**
 * Asks to confirm an action that cannot be undone. The focus starts on "Cancel", so Enter never confirms by accident,
 * stays inside the dialog and goes back to the button that opened it. Escape and a click outside cancel.
 */
const ConfirmDialog = ({ title, children, confirmLabel, busyLabel, busy, error, onConfirm, onCancel }: Props) => {
  const { t } = useTranslation();
  const id = useId();
  const cancelButton = useRef<HTMLButtonElement>(null);
  const confirmButton = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    const opener = document.activeElement as HTMLElement | null;
    cancelButton.current?.focus();
    return () => opener?.focus();
  }, []);

  useEffect(() => {
    const handleKey = (event: globalThis.KeyboardEvent) => {
      if (event.key === 'Escape' && !busy) onCancel();
    };
    document.addEventListener('keydown', handleKey);
    return () => document.removeEventListener('keydown', handleKey);
  }, [busy, onCancel]);

  // Only two buttons can have the focus, so Tab and Shift+Tab both go to the other one
  const keepFocusInside = (event: KeyboardEvent) => {
    if (event.key !== 'Tab') return;
    event.preventDefault();
    const next = document.activeElement === cancelButton.current ? confirmButton : cancelButton;
    next.current?.focus();
  };

  return (
    <div className="share-backdrop">
      {/* Clicking outside the dialog cancels; hidden from the keyboard, which has Escape and the cancel button */}
      <button
        type="button"
        className="share-backdrop-close"
        tabIndex={-1}
        aria-hidden="true"
        disabled={busy}
        onClick={onCancel}
      />
      <dialog
        open
        aria-modal="true"
        aria-labelledby={`${id}-title`}
        aria-describedby={`${id}-text`}
        aria-busy={busy}
        // Focusable by a click on its text, so Tab is still handled here and never reaches the page behind
        tabIndex={-1}
        className="share-dialog confirm-dialog"
        onKeyDown={keepFocusInside}
      >
        <div className="share-header">
          <h2 id={`${id}-title`}>{title}</h2>
        </div>
        <p id={`${id}-text`}>{children}</p>
        {error && (
          <p role="alert" className="confirm-error">
            {error}
          </p>
        )}
        {/* aria-disabled instead of disabled: a disabled button would lose the focus */}
        <div className="confirm-actions">
          <button
            ref={cancelButton}
            type="button"
            className="btn btn-outline-secondary"
            aria-disabled={busy}
            onClick={() => !busy && onCancel()}
          >
            {t('common.cancel')}
          </button>
          <button
            ref={confirmButton}
            type="button"
            className="btn btn-danger"
            aria-disabled={busy}
            onClick={() => !busy && onConfirm()}
          >
            {busy ? busyLabel : confirmLabel}
          </button>
        </div>
      </dialog>
    </div>
  );
};

export default ConfirmDialog;
