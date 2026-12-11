import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { AxiosError, type AxiosResponse } from 'axios';
import CommentItem from '../CommentItem';
import { AuthContext, type AuthContextValue } from '../../auth/authContext';
import { deleteComment, editComment, postReply, setCommentLike, type VideoComment } from '../../videos/videosApi';
import { I18nProvider } from '../../i18n/I18nProvider';

jest.mock('../../videos/videosApi', () => ({
  ...jest.requireActual('../../videos/videosApi'),
  deleteComment: jest.fn(),
  editComment: jest.fn(),
  postReply: jest.fn(),
  setCommentLike: jest.fn(),
}));
const mockedDeleteComment = deleteComment as jest.MockedFunction<typeof deleteComment>;
const mockedEditComment = editComment as jest.MockedFunction<typeof editComment>;
const mockedPostReply = postReply as jest.MockedFunction<typeof postReply>;
const mockedSetCommentLike = setCommentLike as jest.MockedFunction<typeof setCommentLike>;

const alice = { id: 1, username: 'alice', email: 'alice@example.com' };

const bobComment = (overrides: Partial<VideoComment> = {}): VideoComment => ({
  id: 7,
  author: 'bob',
  text: 'Great song',
  likeCount: 2,
  publishedAt: null,
  likedByMe: false,
  username: null,
  edited: false,
  deleted: false,
  replies: [],
  ...overrides,
});

// Shows where the login redirect sends the user back to
const LoginStub = () => {
  const from = (useLocation().state as { from?: string } | null)?.from;
  return <p>Login page, back to {from}</p>;
};

const httpError = (status: number) =>
  new AxiosError('Request failed', 'ERR_BAD_REQUEST', undefined, undefined, {
    status,
    data: {},
  } as AxiosResponse);

const renderItem = (user: AuthContextValue['user'], comment = bobComment()) => {
  const onReplyAdded = jest.fn();
  const onLikeChanged = jest.fn();
  const onCommentEdited = jest.fn();
  const onCommentDeleted = jest.fn();
  render(
    <AuthContext.Provider
      value={{
        user,
        login: jest.fn(),
        register: jest.fn(),
        loginWithGoogle: jest.fn(),
        logout: jest.fn(),
        updateSession: jest.fn(),
      }}
    >
      <MemoryRouter initialEntries={['/videos/5']}>
        <Routes>
          <Route
            path="/videos/:id"
            element={
              <ul>
                <CommentItem
                  videoId={5}
                  comment={comment}
                  onReplyAdded={onReplyAdded}
                  onLikeChanged={onLikeChanged}
                  onCommentEdited={onCommentEdited}
                  onCommentDeleted={onCommentDeleted}
                />
              </ul>
            }
          />
          <Route path="/login" element={<LoginStub />} />
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>,
    { wrapper: I18nProvider }
  );
  return { onReplyAdded, onLikeChanged, onCommentEdited, onCommentDeleted };
};

describe('CommentItem', () => {
  beforeEach(() => {
    mockedDeleteComment.mockReset();
    mockedEditComment.mockReset();
    mockedPostReply.mockReset();
    mockedSetCommentLike.mockReset();
  });

  it('shows the like button as not pressed with the count', () => {
    renderItem(alice);

    const like = screen.getByRole('button', { name: 'Like comment by @bob, 2 likes' });
    expect(like).toHaveAttribute('aria-pressed', 'false');
  });

  it('likes the comment and reports the new count', async () => {
    const user = userEvent.setup();
    mockedSetCommentLike.mockResolvedValueOnce({ likeCount: 3, liked: true });
    const { onLikeChanged } = renderItem(alice);

    await user.click(screen.getByRole('button', { name: /Like comment by @bob/ }));

    expect(mockedSetCommentLike).toHaveBeenCalledWith(5, 7, true);
    expect(onLikeChanged).toHaveBeenCalledWith(7, { likeCount: 3, liked: true });
  });

  it('unlikes a comment the user already likes', async () => {
    const user = userEvent.setup();
    mockedSetCommentLike.mockResolvedValueOnce({ likeCount: 2, liked: false });
    const { onLikeChanged } = renderItem(alice, bobComment({ likeCount: 3, likedByMe: true }));

    const like = screen.getByRole('button', { name: 'Like comment by @bob, 3 likes' });
    expect(like).toHaveAttribute('aria-pressed', 'true');
    await user.click(like);

    expect(mockedSetCommentLike).toHaveBeenCalledWith(5, 7, false);
    expect(onLikeChanged).toHaveBeenCalledWith(7, { likeCount: 2, liked: false });
  });

  it('shows an error when the like fails', async () => {
    const user = userEvent.setup();
    mockedSetCommentLike.mockRejectedValueOnce(httpError(500));
    const { onLikeChanged } = renderItem(alice);

    await user.click(screen.getByRole('button', { name: /Like comment by @bob/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Could not update the like.');
    expect(onLikeChanged).not.toHaveBeenCalled();
  });

  it('asks to log in again when the session expired', async () => {
    const user = userEvent.setup();
    mockedSetCommentLike.mockRejectedValueOnce(httpError(401));
    renderItem(alice);

    await user.click(screen.getByRole('button', { name: /Like comment by @bob/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Your session has expired. Log in again to like.');
  });

  it('sends anonymous visitors to log in when they like', async () => {
    const user = userEvent.setup();
    renderItem(null);

    await user.click(screen.getByRole('button', { name: /Like comment by @bob/ }));

    expect(screen.getByText('Login page, back to /videos/5')).toBeInTheDocument();
    expect(mockedSetCommentLike).not.toHaveBeenCalled();
  });

  it('sends anonymous visitors to log in when they reply', async () => {
    const user = userEvent.setup();
    renderItem(null);

    await user.click(screen.getByRole('button', { name: 'Reply to @bob' }));

    expect(screen.getByText('Login page, back to /videos/5')).toBeInTheDocument();
  });

  it('opens the reply form and closes it with cancel', async () => {
    const user = userEvent.setup();
    renderItem(alice);

    const replyButton = screen.getByRole('button', { name: 'Reply to @bob' });
    expect(replyButton).toHaveAttribute('aria-expanded', 'false');
    await user.click(replyButton);

    expect(screen.getByLabelText('Add a reply')).toHaveFocus();
    expect(replyButton).toHaveAttribute('aria-expanded', 'true');
    await user.click(screen.getByRole('button', { name: 'Cancel' }));

    expect(screen.queryByLabelText('Add a reply')).not.toBeInTheDocument();
  });

  it('publishes a reply to the comment and closes the form', async () => {
    const user = userEvent.setup();
    const reply = bobComment({ id: 9, author: 'alice', text: 'Agree', likeCount: 0 });
    mockedPostReply.mockResolvedValueOnce(reply);
    const { onReplyAdded } = renderItem(alice);

    await user.click(screen.getByRole('button', { name: 'Reply to @bob' }));
    await user.type(screen.getByLabelText('Add a reply'), '  Agree  ');
    await user.click(screen.getByRole('button', { name: 'Reply' }));

    expect(mockedPostReply).toHaveBeenCalledWith(5, 7, 'Agree');
    expect(onReplyAdded).toHaveBeenCalledWith(7, reply);
    expect(screen.queryByLabelText('Add a reply')).not.toBeInTheDocument();
  });

  it('shows the replies without a reply button of their own', () => {
    renderItem(alice, bobComment({ replies: [bobComment({ id: 9, author: 'alice', text: 'Agree', likeCount: 1 })] }));

    expect(screen.getByRole('list', { name: 'Replies to @bob' })).toBeInTheDocument();
    expect(screen.getByText('Agree')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Like comment by @alice, 1 like' })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /Reply to/ })).toHaveLength(1);
  });

  describe('your own comment', () => {
    const mine = (overrides: Partial<VideoComment> = {}) =>
      bobComment({ author: 'alice', username: 'alice', text: 'My comment', ...overrides });
    const httpErrorWith = (status: number, data: object) =>
      new AxiosError('Request failed', 'ERR_BAD_REQUEST', undefined, undefined, { status, data } as AxiosResponse);

    it.each([
      ['someone else', bobComment({ username: 'bob' }), alice],
      ['an imported comment with your name', bobComment({ author: 'alice', username: null }), alice],
      ['a visitor', bobComment({ username: null }), null],
    ])('has no actions for %s', (_, comment, viewer) => {
      renderItem(viewer, comment);

      expect(screen.getByRole('button', { name: /Like comment/ })).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Edit your comment' })).not.toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Delete your comment' })).not.toBeInTheDocument();
    });

    it('is edited in its place', async () => {
      const user = userEvent.setup();
      const saved = mine({ text: 'My comment, better', edited: true });
      mockedEditComment.mockResolvedValueOnce(saved);
      const { onCommentEdited } = renderItem(alice, mine());

      await user.click(screen.getByRole('button', { name: 'Edit your comment' }));
      const box = screen.getByRole('textbox', { name: 'Edit your comment' });
      expect(box).toHaveFocus();
      expect(box).toHaveValue('My comment');
      // Nothing to save yet
      expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled();
      await user.type(box, ', better  ');
      await user.click(screen.getByRole('button', { name: 'Save' }));

      expect(mockedEditComment).toHaveBeenCalledWith(5, 7, 'My comment, better');
      expect(onCommentEdited).toHaveBeenCalledWith(saved);
      expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Edit your comment' })).toHaveFocus();
    });

    it('cannot be left blank, and Cancel keeps the text', async () => {
      const user = userEvent.setup();
      renderItem(alice, mine());

      await user.click(screen.getByRole('button', { name: 'Edit your comment' }));
      await user.clear(screen.getByRole('textbox'));
      expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled();
      await user.click(screen.getByRole('button', { name: 'Cancel' }));

      expect(screen.getByText('My comment')).toBeInTheDocument();
      expect(mockedEditComment).not.toHaveBeenCalled();
    });

    it.each([
      [httpErrorWith(401, {}), 'Log in again to edit your comment.'],
      [httpErrorWith(400, { message: 'Invalid', fieldErrors: { text: 'Comment is too long' } }), 'Comment is too long'],
      [httpErrorWith(404, { message: 'Comment 7 not found' }), 'Comment 7 not found'],
    ])('explains why it could not be edited (%#)', async (error, message) => {
      const user = userEvent.setup();
      mockedEditComment.mockRejectedValueOnce(error);
      renderItem(alice, mine());

      await user.click(screen.getByRole('button', { name: 'Edit your comment' }));
      await user.type(screen.getByRole('textbox'), '!');
      await user.click(screen.getByRole('button', { name: 'Save' }));

      expect(await screen.findByRole('alert')).toHaveTextContent(message);
      expect(screen.getByRole('textbox')).toHaveValue('My comment!');
      expect(screen.getByRole('textbox')).toHaveFocus();
    });

    it('is deleted after confirming', async () => {
      const user = userEvent.setup();
      mockedDeleteComment.mockResolvedValueOnce(undefined);
      const { onCommentDeleted } = renderItem(alice, mine());

      await user.click(screen.getByRole('button', { name: 'Delete your comment' }));
      expect(screen.getByRole('group', { name: 'Delete this comment? This cannot be undone.' })).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus();
      expect(mockedDeleteComment).not.toHaveBeenCalled();
      await user.click(screen.getByRole('button', { name: 'Yes, delete' }));

      expect(mockedDeleteComment).toHaveBeenCalledWith(5, 7);
      expect(onCommentDeleted).toHaveBeenCalledWith(7);
    });

    it('is kept with Cancel or Escape', async () => {
      const user = userEvent.setup();
      renderItem(alice, mine());

      await user.click(screen.getByRole('button', { name: 'Delete your comment' }));
      await user.click(screen.getByRole('button', { name: 'Cancel' }));
      expect(screen.getByRole('button', { name: 'Delete your comment' })).toHaveFocus();
      await user.keyboard('{Enter}{Escape}');

      expect(screen.queryByRole('group')).not.toBeInTheDocument();
      expect(mockedDeleteComment).not.toHaveBeenCalled();
    });

    it('was already deleted in another tab', async () => {
      const user = userEvent.setup();
      mockedDeleteComment.mockRejectedValueOnce(httpErrorWith(404, {}));
      const { onCommentDeleted } = renderItem(alice, mine());

      await user.click(screen.getByRole('button', { name: 'Delete your comment' }));
      await user.click(screen.getByRole('button', { name: 'Yes, delete' }));

      expect(onCommentDeleted).toHaveBeenCalledWith(7);
    });

    it.each([
      [httpErrorWith(401, {}), 'Log in again to delete your comment.'],
      [httpErrorWith(403, { message: 'You can only delete your own' }), 'You can only delete your own'],
    ])('explains why it could not be deleted (%#)', async (error, message) => {
      const user = userEvent.setup();
      mockedDeleteComment.mockRejectedValueOnce(error);
      const { onCommentDeleted } = renderItem(alice, mine());

      await user.click(screen.getByRole('button', { name: 'Delete your comment' }));
      await user.click(screen.getByRole('button', { name: 'Yes, delete' }));

      expect(await screen.findByRole('alert')).toHaveTextContent(message);
      expect(screen.getByRole('button', { name: 'Yes, delete' })).toBeEnabled();
      expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus();
      expect(onCommentDeleted).not.toHaveBeenCalled();
    });

    it('says that its replies stay', async () => {
      const user = userEvent.setup();
      renderItem(alice, mine({ replies: [bobComment({ id: 9 })] }));

      await user.click(screen.getByRole('button', { name: 'Delete your comment' }));

      expect(screen.getByRole('group', { name: /Its replies will stay/ })).toBeInTheDocument();
    });
  });

  it('marks an edited comment', () => {
    renderItem(null, bobComment({ edited: true }));

    expect(screen.getByText('(edited)')).toBeInTheDocument();
  });

  it('only shows the replies of a deleted comment', () => {
    renderItem(
      alice,
      bobComment({ author: '', text: '', deleted: true, replies: [bobComment({ id: 9, text: 'Still here' })] })
    );

    expect(screen.getByText('[deleted]')).toBeInTheDocument();
    const replies = within(screen.getByRole('list', { name: 'Replies to a deleted comment' }));
    expect(replies.getByText('Still here')).toBeInTheDocument();
    // Only the like button of the reply
    expect(screen.getAllByRole('button')).toHaveLength(1);
  });

  describe('in another language', () => {
    afterEach(() => localStorage.clear());

    it('shows the like and reply buttons in Spanish', () => {
      localStorage.setItem('protube.language', 'es');
      renderItem(alice, bobComment({ likeCount: 1 }));

      expect(screen.getByRole('button', { name: 'Me gusta el comentario de @bob, 1 me gusta' })).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Responder a @bob' })).toHaveTextContent('Responder');
    });

    it('shows the actions of your own comment in Spanish', async () => {
      const user = userEvent.setup();
      localStorage.setItem('protube.language', 'es');
      renderItem(alice, bobComment({ author: 'alice', username: 'alice', edited: true }));

      expect(screen.getByText('(editado)')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Editar tu comentario' })).toHaveTextContent('Editar');
      await user.click(screen.getByRole('button', { name: 'Borrar tu comentario' }));
      expect(screen.getByRole('button', { name: 'Sí, borrar' })).toBeInTheDocument();
    });

    it('shows the like error in Catalan', async () => {
      const user = userEvent.setup();
      localStorage.setItem('protube.language', 'ca');
      mockedSetCommentLike.mockRejectedValue(httpError(500));
      renderItem(alice);

      await user.click(screen.getByRole('button', { name: /M'agrada el comentari de @bob/ }));

      expect(await screen.findByRole('alert')).toHaveTextContent("No s'ha pogut actualitzar el m'agrada.");
    });
  });
});
