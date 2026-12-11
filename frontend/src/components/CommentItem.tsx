import { useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { isUnauthorized } from '../auth/authApi';
import { useAuth } from '../auth/authContext';
import { useTranslation } from '../i18n/i18nContext';
import { formatRelativeTime } from '../utils/relativeTime';
import { setCommentLike, type CommentLike, type VideoComment } from '../videos/videosApi';
import Avatar from './Avatar';
import CommentDeleteConfirm from './CommentDeleteConfirm';
import CommentEditForm from './CommentEditForm';
import CommentForm from './CommentForm';

type Props = {
  videoId: number;
  comment: VideoComment;
  /** Receives the reply saved by the backend and the id of the comment it answers */
  onReplyAdded: (parentId: number, reply: VideoComment) => void;
  /** Receives the new like state of a comment or of one of its replies */
  onLikeChanged: (commentId: number, like: CommentLike) => void;
  /** Receives a comment or reply after its author edited it */
  onCommentEdited: (comment: VideoComment) => void;
  /** Receives the id of a comment or reply after its author deleted it */
  onCommentDeleted: (commentId: number) => void;
  /** Replies cannot be answered themselves: there is only one level */
  isReply?: boolean;
};

const ThumbIcon = () => (
  <svg width="14" height="14" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
    <path d="M8.86 1.1a1 1 0 0 0-1.7.33L6.1 4.9 4 7v7h7.6a1.5 1.5 0 0 0 1.47-1.2l.9-4.5A1.5 1.5 0 0 0 12.5 6.5H9.6l.6-2.7a2 2 0 0 0-.53-1.86zM1 7h2v7H1z" />
  </svg>
);

/**
 * One comment of a video (US-05) with its like button and, for top-level comments, the reply button and its replies
 * nested below (US-10). Its author can edit it in place and delete it; a deleted comment is only shown, as "[deleted]",
 * to hold its replies. Visitors who are not logged in are sent to the login page and come back to the video.
 */
const CommentItem = ({
  videoId,
  comment,
  onReplyAdded,
  onLikeChanged,
  onCommentEdited,
  onCommentDeleted,
  isReply = false,
}: Props) => {
  const { user } = useAuth();
  const { t, language } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const [replying, setReplying] = useState(false);
  const [liking, setLiking] = useState(false);
  const [likeError, setLikeError] = useState<string | null>(null);

  const [mode, setMode] = useState<'view' | 'edit' | 'delete'>('view');
  const previousMode = useRef(mode);
  const editButton = useRef<HTMLButtonElement>(null);
  const deleteButton = useRef<HTMLButtonElement>(null);
  const isMine = user !== null && comment.username === user.username;

  // The focus goes back to the button that opened the form or the question, as both disappear
  useEffect(() => {
    if (mode === 'view' && previousMode.current !== 'view') {
      (previousMode.current === 'edit' ? editButton : deleteButton).current?.focus();
    }
    previousMode.current = mode;
  }, [mode]);

  const goToLogin = () => navigate('/login', { state: { from: `${location.pathname}${location.search}` } });

  const toggleLike = async () => {
    if (!user) {
      goToLogin();
      return;
    }
    setLiking(true);
    setLikeError(null);
    try {
      onLikeChanged(comment.id, await setCommentLike(videoId, comment.id, !comment.likedByMe));
    } catch (err: unknown) {
      setLikeError(isUnauthorized(err) ? t('comments.likeSessionExpired') : t('comments.likeError'));
    } finally {
      setLiking(false);
    }
  };

  const openReplyForm = () => {
    if (!user) {
      goToLogin();
      return;
    }
    setReplying(true);
  };

  const likesLabel = t('comments.likes', { count: comment.likeCount });

  const replies = comment.replies.length > 0 && (
    <ul
      aria-label={
        comment.deleted ? t('comments.repliesToDeleted') : t('comments.repliesTo', { author: comment.author })
      }
      className="comment-replies list-unstyled mb-0"
    >
      {comment.replies.map((reply) => (
        <CommentItem
          key={reply.id}
          videoId={videoId}
          comment={reply}
          onReplyAdded={onReplyAdded}
          onLikeChanged={onLikeChanged}
          onCommentEdited={onCommentEdited}
          onCommentDeleted={onCommentDeleted}
          isReply
        />
      ))}
    </ul>
  );

  if (comment.deleted) {
    return (
      <li className="comment">
        <div className="flex-grow-1 min-w-0">
          <p className="comment-deleted mb-0">{t('comments.deleted')}</p>
          {replies}
        </div>
      </li>
    );
  }

  return (
    <li className={isReply ? 'comment is-reply' : 'comment'}>
      <Avatar name={comment.author} size="sm" />
      <div className="flex-grow-1 min-w-0">
        <p className="comment-header mb-1">
          <span className="comment-author">@{comment.author}</span>
          {comment.publishedAt && (
            <time className="comment-time" dateTime={comment.publishedAt}>
              {formatRelativeTime(comment.publishedAt, language)}
            </time>
          )}
          {comment.edited && <span className="comment-time">{t('comments.edited')}</span>}
        </p>
        {mode === 'edit' ? (
          <CommentEditForm
            videoId={videoId}
            comment={comment}
            onEdited={(edited) => {
              onCommentEdited(edited);
              setMode('view');
            }}
            onCancel={() => setMode('view')}
          />
        ) : (
          // dir="auto" aligns right-to-left languages (e.g. Arabic) correctly
          <p className="comment-text mb-2" dir="auto">
            {comment.text}
          </p>
        )}
        {mode === 'delete' && (
          <CommentDeleteConfirm
            videoId={videoId}
            comment={comment}
            onDeleted={onCommentDeleted}
            onCancel={() => setMode('view')}
          />
        )}

        {mode === 'view' && (
          <div className="comment-actions">
            <button
              type="button"
              className={comment.likedByMe ? 'comment-like is-liked' : 'comment-like'}
              aria-pressed={comment.likedByMe}
              aria-label={t('comments.likeComment', { author: comment.author, likes: likesLabel })}
              onClick={toggleLike}
              disabled={liking}
            >
              <ThumbIcon />
              <span aria-hidden="true">{comment.likeCount}</span>
            </button>
            {!isReply && (
              <button
                type="button"
                className="comment-reply-button"
                aria-label={t('comments.replyTo', { author: comment.author })}
                onClick={openReplyForm}
                aria-expanded={replying}
              >
                {t('comments.reply')}
              </button>
            )}
            {isMine && (
              <>
                <button
                  ref={editButton}
                  type="button"
                  className="comment-reply-button"
                  aria-label={t('comments.editLabel')}
                  onClick={() => setMode('edit')}
                >
                  {t('comments.edit')}
                </button>
                <button
                  ref={deleteButton}
                  type="button"
                  className="comment-reply-button"
                  aria-label={t('comments.deleteLabel')}
                  onClick={() => setMode('delete')}
                >
                  {t('comments.delete')}
                </button>
              </>
            )}
          </div>
        )}
        {likeError && (
          <p role="alert" className="text-danger small mt-2 mb-0">
            {likeError}
          </p>
        )}

        {replying && (
          <div className="mt-3">
            <CommentForm
              videoId={videoId}
              parentId={comment.id}
              onCommentAdded={(reply) => {
                onReplyAdded(comment.id, reply);
                setReplying(false);
              }}
              onCancel={() => setReplying(false)}
            />
          </div>
        )}

        {replies}
      </div>
    </li>
  );
};

export default CommentItem;
