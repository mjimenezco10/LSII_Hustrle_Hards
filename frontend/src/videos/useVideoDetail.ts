import { useCallback, useEffect, useState } from 'react';
import { fetchVideo, isNotFound, type CommentLike, type VideoComment, type VideoDetail } from './videosApi';

type Status = 'loading' | 'success' | 'not-found' | 'error';

/**
 * The comments after deleting one, as the backend leaves them: a comment with replies stays empty to hold them, and
 * goes away with its last reply.
 */
function withoutComment(comments: VideoComment[], commentId: number): VideoComment[] {
  return comments
    .map((comment) => {
      if (comment.id === commentId && comment.replies.length > 0) {
        return {
          ...comment,
          author: '',
          username: null,
          text: '',
          likeCount: 0,
          likedByMe: false,
          edited: false,
          deleted: true,
        };
      }
      return { ...comment, replies: comment.replies.filter((reply) => reply.id !== commentId) };
    })
    .filter((comment) => (comment.deleted ? comment.replies.length > 0 : comment.id !== commentId));
}

/**
 * Loads one video with its comments. A missing video ('not-found') is told apart from other errors, which can be
 * retried with retry(). addComment() shows a comment just published (US-09) first, without loading the video again.
 * US-10: addReply() shows a reply at the end of its comment and updateLike() shows a new like state, also without
 * loading the video again. updateComment() and removeComment() do the same for a comment edited or deleted.
 */
export function useVideoDetail(id: number) {
  const [video, setVideo] = useState<VideoDetail | null>(null);
  const [status, setStatus] = useState<Status>('loading');
  // Changing it requests the video again
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setStatus('loading');
    fetchVideo(id)
      .then((result) => {
        if (cancelled) return;
        setVideo(result);
        setStatus('success');
      })
      .catch((error: unknown) => {
        if (!cancelled) setStatus(isNotFound(error) ? 'not-found' : 'error');
      });
    return () => {
      cancelled = true;
    };
  }, [id, attempt]);

  const retry = useCallback(() => setAttempt((current) => current + 1), []);

  // The backend also returns the comments newest first, so a reload would show the same order
  const addComment = useCallback((comment: VideoComment) => {
    setVideo((current) => (current ? { ...current, comments: [comment, ...current.comments] } : current));
  }, []);

  // Replies are oldest first, as the backend returns them
  const addReply = useCallback((parentId: number, reply: VideoComment) => {
    setVideo((current) =>
      current
        ? {
            ...current,
            comments: current.comments.map((comment) =>
              comment.id === parentId ? { ...comment, replies: [...comment.replies, reply] } : comment
            ),
          }
        : current
    );
  }, []);

  // The comment can be a top-level comment or a reply
  const updateLike = useCallback((commentId: number, like: CommentLike) => {
    const apply = (comment: VideoComment): VideoComment =>
      comment.id === commentId
        ? { ...comment, likeCount: like.likeCount, likedByMe: like.liked }
        : { ...comment, replies: comment.replies.map(apply) };
    setVideo((current) => (current ? { ...current, comments: current.comments.map(apply) } : current));
  }, []);

  // Only what an edit changes: the likes and replies on screen may be newer
  const updateComment = useCallback((edited: VideoComment) => {
    const apply = (comment: VideoComment): VideoComment =>
      comment.id === edited.id
        ? { ...comment, text: edited.text, edited: edited.edited }
        : { ...comment, replies: comment.replies.map(apply) };
    setVideo((current) => (current ? { ...current, comments: current.comments.map(apply) } : current));
  }, []);

  const removeComment = useCallback((commentId: number) => {
    setVideo((current) => (current ? { ...current, comments: withoutComment(current.comments, commentId) } : current));
  }, []);

  return { video, status, retry, addComment, addReply, updateLike, updateComment, removeComment };
}
