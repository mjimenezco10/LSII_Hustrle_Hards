import { useEffect, useId, useRef, useState } from 'react';
import { isUnauthorized, toApiError } from '../auth/authApi';
import { useTranslation } from '../i18n/i18nContext';
import { deleteComment, isNotFound, type VideoComment } from '../videos/videosApi';

type Props = {
  videoId: number;
  comment: VideoComment;
  onDeleted: (commentId: number) => void;
  onCancel: () => void;
};

/**
 * Asks to confirm the deletion of a comment, under its text. The focus starts on "Cancel", so Enter never deletes by
 * accident; Escape cancels.
 */
const CommentDeleteConfirm = ({ videoId, comment, onDeleted, onCancel }: Props) => {
  const { t, language } = useTranslation();
  const questionId = useId();
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const cancelButton = useRef<HTMLButtonElement>(null);

  // At the start and after an error: the button that had the focus was disabled while deleting
  useEffect(() => {
    if (!deleting) cancelButton.current?.focus();
  }, [deleting]);

  const confirm = async () => {
    setDeleting(true);
    setError(null);
    try {
      await deleteComment(videoId, comment.id);
    } catch (err: unknown) {
      // Already deleted (e.g. in another tab): the result is the same
      if (!isNotFound(err)) {
        setDeleting(false);
        setError(isUnauthorized(err) ? t('comments.deleteSessionExpired') : toApiError(err, language).message);
        return;
      }
    }
    onDeleted(comment.id);
  };

  return (
    <div
      role="group"
      aria-labelledby={questionId}
      className="comment-delete"
      onKeyDown={(event) => {
        if (event.key === 'Escape' && !deleting) onCancel();
      }}
    >
      <p id={questionId} className="mb-0">
        {t(comment.replies.length > 0 ? 'comments.deleteQuestionReplies' : 'comments.deleteQuestion')}
      </p>
      {error && (
        <p role="alert" className="comment-error">
          {error}
        </p>
      )}
      <div className="comment-form-actions">
        <button
          ref={cancelButton}
          type="button"
          className="btn btn-outline-secondary btn-sm"
          onClick={onCancel}
          disabled={deleting}
        >
          {t('comments.cancel')}
        </button>
        <button type="button" className="btn btn-danger btn-sm" onClick={confirm} disabled={deleting}>
          {t(deleting ? 'comments.deleting' : 'comments.deleteConfirm')}
        </button>
      </div>
    </div>
  );
};

export default CommentDeleteConfirm;
