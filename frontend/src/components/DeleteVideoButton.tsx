import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { isUnauthorized, toApiError } from '../auth/authApi';
import { useTranslation } from '../i18n/i18nContext';
import { deleteVideo, isNotFound } from '../videos/videosApi';
import ConfirmDialog from './ConfirmDialog';

type Props = {
  videoId: number;
  title: string;
};

/**
 * "Delete" button of the video page, shown only to its owner: asks for confirmation, deletes the video and goes back
 * to the video list.
 */
const DeleteVideoButton = ({ videoId, title }: Props) => {
  const { t, language } = useTranslation();
  const navigate = useNavigate();
  const [confirming, setConfirming] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // The owner may leave the page while the video is being deleted
  const mounted = useRef(false);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const cancel = useCallback(() => {
    setConfirming(false);
    setError(null);
  }, []);

  const confirm = async () => {
    setDeleting(true);
    setError(null);
    try {
      await deleteVideo(videoId);
    } catch (e: unknown) {
      // Already deleted (e.g. in another tab): the result is the same
      if (!isNotFound(e)) {
        setDeleting(false);
        setError(isUnauthorized(e) ? t('video.deleteSessionExpired') : toApiError(e, language).message);
        return;
      }
    }
    // Replaced, so "Back" does not return to a video that no longer exists
    if (mounted.current) navigate('/', { replace: true });
  };

  return (
    <>
      <button type="button" className="pill-btn" onClick={() => setConfirming(true)}>
        <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true">
          <path fill="currentColor" d="M6 19a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7H6zM19 4h-3.5l-1-1h-5l-1 1H5v2h14z" />
        </svg>
        {t('video.delete')}
      </button>
      {confirming && (
        <ConfirmDialog
          title={t('video.deleteTitle')}
          confirmLabel={t('video.deleteConfirm')}
          busyLabel={t('video.deleting')}
          busy={deleting}
          error={error}
          onConfirm={confirm}
          onCancel={cancel}
        >
          {t('video.deleteWarning', { title })}
        </ConfirmDialog>
      )}
    </>
  );
};

export default DeleteVideoButton;
