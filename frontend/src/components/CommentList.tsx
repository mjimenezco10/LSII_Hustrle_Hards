import { useRef, type ReactNode } from 'react';
import { useTranslation } from '../i18n/i18nContext';
import type { CommentLike, VideoComment } from '../videos/videosApi';
import CommentItem from './CommentItem';

type Props = {
  videoId: number;
  /** Top-level comments, each with its replies */
  comments: VideoComment[];
  /** Shown above the list, e.g. the form to add a comment (US-09) */
  form?: ReactNode;
  /** US-10: a reply was published or a like changed */
  onReplyAdded: (parentId: number, reply: VideoComment) => void;
  onLikeChanged: (commentId: number, like: CommentLike) => void;
  /** A comment or reply was edited or deleted by its author */
  onCommentEdited: (comment: VideoComment) => void;
  onCommentDeleted: (commentId: number) => void;
};

/**
 * List of the comments of a video, newest first (US-05), with an optional form slot above it (US-09) and the replies
 * nested under each comment (US-10). The count includes the replies, but not the deleted comments that hold them.
 */
const CommentList = ({
  videoId,
  comments,
  form,
  onReplyAdded,
  onLikeChanged,
  onCommentEdited,
  onCommentDeleted,
}: Props) => {
  const { t } = useTranslation();
  const total = comments.reduce((count, comment) => count + (comment.deleted ? 0 : 1) + comment.replies.length, 0);
  const title = useRef<HTMLHeadingElement>(null);

  // The button with the focus is gone with the comment: without this, the keyboard would go back to the page start
  const handleDeleted = (commentId: number) => {
    onCommentDeleted(commentId);
    title.current?.focus();
  };

  return (
    <section aria-labelledby="comments-title" className="comments mt-4">
      <h2 id="comments-title" ref={title} tabIndex={-1} className="section-title">
        {t('comments.title')} <span className="count-pill">{total}</span>
      </h2>

      {form}

      {comments.length === 0 ? (
        <p className="comments-empty">{t('comments.empty')}</p>
      ) : (
        <ul aria-label={t('comments.listLabel')} className="list-unstyled d-flex flex-column gap-3 mb-0">
          {comments.map((comment) => (
            <CommentItem
              key={comment.id}
              videoId={videoId}
              comment={comment}
              onReplyAdded={onReplyAdded}
              onLikeChanged={onLikeChanged}
              onCommentEdited={onCommentEdited}
              onCommentDeleted={handleDeleted}
            />
          ))}
        </ul>
      )}
    </section>
  );
};

export default CommentList;
