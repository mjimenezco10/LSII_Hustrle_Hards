import { useEffect, useId, useRef, useState, type FormEvent } from 'react';
import { isUnauthorized, toApiError } from '../auth/authApi';
import { useTranslation } from '../i18n/i18nContext';
import { editComment, MAX_COMMENT_LENGTH, type VideoComment } from '../videos/videosApi';

type Props = {
  videoId: number;
  comment: VideoComment;
  /** Receives the comment saved by the backend */
  onEdited: (comment: VideoComment) => void;
  onCancel: () => void;
};

/**
 * Edits the text of a comment in its place, with the same limits as a new comment.
 */
const CommentEditForm = ({ videoId, comment, onEdited, onCancel }: Props) => {
  const { t, language } = useTranslation();
  const textareaId = useId();
  const [text, setText] = useState(comment.text);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const textarea = useRef<HTMLTextAreaElement>(null);
  const trimmed = text.trim();
  const canSave = trimmed.length > 0 && trimmed !== comment.text && !saving;

  // Ready to type at the end of the text
  useEffect(() => {
    textarea.current?.focus();
    textarea.current?.setSelectionRange(textarea.current.value.length, textarea.current.value.length);
  }, []);

  // The button that had the focus was disabled while saving
  useEffect(() => {
    if (error) textarea.current?.focus();
  }, [error]);

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!canSave) return;
    setSaving(true);
    setError(null);
    try {
      onEdited(await editComment(videoId, comment.id, trimmed));
    } catch (err: unknown) {
      setSaving(false);
      if (isUnauthorized(err)) {
        setError(t('comments.editSessionExpired'));
        return;
      }
      const apiError = toApiError(err, language);
      setError(apiError.fieldErrors.text ?? apiError.message);
    }
  };

  return (
    <form className="comment-form is-reply" onSubmit={handleSubmit}>
      <div className="flex-grow-1 min-w-0">
        <label htmlFor={textareaId} className="visually-hidden">
          {t('comments.editLabel')}
        </label>
        <textarea
          id={textareaId}
          ref={textarea}
          className="form-control"
          rows={2}
          maxLength={MAX_COMMENT_LENGTH}
          value={text}
          onChange={(event) => setText(event.target.value)}
        />
        {error && (
          <p role="alert" className="comment-error">
            {error}
          </p>
        )}
        <div className="comment-form-actions">
          <button type="button" className="btn btn-outline-secondary btn-sm" onClick={onCancel} disabled={saving}>
            {t('comments.cancel')}
          </button>
          <button type="submit" className="btn btn-primary btn-sm" disabled={!canSave}>
            {t(saving ? 'comments.saving' : 'comments.save')}
          </button>
        </div>
      </div>
    </form>
  );
};

export default CommentEditForm;
