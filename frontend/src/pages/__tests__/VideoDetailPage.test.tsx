import { act, fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import VideoDetailPage from '../VideoDetailPage';
import { AuthContext, type AuthContextValue } from '../../auth/authContext';
import { I18nProvider } from '../../i18n/I18nProvider';
import { fetchSubscription } from '../../subscriptions/subscriptionsApi';
import {
  deleteComment,
  deleteVideo,
  editComment,
  fetchVideo,
  isNotFound,
  postComment,
  postReply,
  recordView,
  setCommentLike,
  type VideoDetail,
} from '../../videos/videosApi';

jest.mock('../../videos/videosApi', () => ({
  ...jest.requireActual('../../videos/videosApi'),
  deleteComment: jest.fn(),
  deleteVideo: jest.fn(),
  editComment: jest.fn(),
  fetchVideo: jest.fn(),
  isNotFound: jest.fn(),
  postComment: jest.fn(),
  postReply: jest.fn(),
  recordView: jest.fn(),
  setCommentLike: jest.fn(),
}));
// The rating has its own tests (VideoRating.test.tsx): here it only needs to load without the backend
jest.mock('../../ratings/ratingsApi', () => ({
  ...jest.requireActual('../../ratings/ratingsApi'),
  fetchRating: jest.fn().mockResolvedValue({ average: 4.5, count: 2, myScore: null }),
  rateVideo: jest.fn(),
}));
const mockedRecordView = recordView as jest.MockedFunction<typeof recordView>;
const mockedPostComment = postComment as jest.MockedFunction<typeof postComment>;
const mockedPostReply = postReply as jest.MockedFunction<typeof postReply>;
const mockedSetCommentLike = setCommentLike as jest.MockedFunction<typeof setCommentLike>;

// US-12: the favourite button asks for the saved state of the video
jest.mock('../../favourites/favouritesApi', () => ({
  fetchFavouriteState: jest.fn().mockResolvedValue({ videoId: 5, favourite: false }),
  setFavourite: jest.fn(),
}));

// US-13: the subscribe button asks for the subscribers of the channel (the author) of the video
jest.mock('../../subscriptions/subscriptionsApi', () => ({
  ...jest.requireActual('../../subscriptions/subscriptionsApi'),
  fetchSubscription: jest.fn().mockResolvedValue({ channel: 'Mark Ronson', subscribed: false, subscribers: 3 }),
  setSubscription: jest.fn(),
}));
const mockedFetchSubscription = fetchSubscription as jest.MockedFunction<typeof fetchSubscription>;
const mockedDeleteVideo = deleteVideo as jest.MockedFunction<typeof deleteVideo>;
const mockedFetchVideo = fetchVideo as jest.MockedFunction<typeof fetchVideo>;
const mockedIsNotFound = isNotFound as jest.MockedFunction<typeof isNotFound>;

const video: VideoDetail = {
  id: 5,
  title: 'Uptown Funk',
  description: 'Official video',
  author: 'Mark Ronson',
  durationSeconds: 79,
  width: 1920,
  height: 1080,
  publishedAt: '2014-11-19T13:20:18Z',
  videoUrl: '/media/0.mp4',
  thumbnailUrl: '/media/0.webp',
  tags: [],
  category: null,
  ageRestricted: false,
  uploader: null,
  comments: [
    {
      id: 1,
      author: 'bob',
      text: 'Great song',
      likeCount: 2,
      publishedAt: null,
      likedByMe: false,
      username: null,
      edited: false,
      deleted: false,
      replies: [
        {
          id: 3,
          author: 'carol',
          text: 'So true',
          likeCount: 0,
          publishedAt: null,
          likedByMe: false,
          username: null,
          edited: false,
          deleted: false,
          replies: [],
        },
      ],
    },
  ],
};

const alice = { id: 1, username: 'alice', email: 'alice@example.com' };

const renderAt = (path: string, user: AuthContextValue['user'] = null) =>
  render(
    <I18nProvider>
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
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route path="/videos/:id" element={<VideoDetailPage />} />
            <Route path="/" element={<p>Video list</p>} />
            <Route path="/profile/:name" element={<p>Profile page</p>} />
            <Route path="/login" element={<p>Login page</p>} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </I18nProvider>
  );

describe('VideoDetailPage', () => {
  beforeEach(() => {
    mockedFetchVideo.mockReset();
    mockedDeleteVideo.mockReset();
    mockedIsNotFound.mockReset();
    mockedPostComment.mockReset();
    mockedPostReply.mockReset();
    mockedSetCommentLike.mockReset();
    mockedRecordView.mockReset();
    mockedRecordView.mockResolvedValue(undefined);
  });

  it('counts a view of the video for its analytics', async () => {
    mockedFetchVideo.mockResolvedValueOnce(video);

    renderAt('/videos/5');

    expect(await screen.findByRole('heading', { name: 'Uptown Funk' })).toBeInTheDocument();
    expect(mockedRecordView).toHaveBeenCalledTimes(1);
    expect(mockedRecordView).toHaveBeenCalledWith(5);
  });

  it('still shows the video when the view cannot be counted', async () => {
    mockedRecordView.mockRejectedValueOnce(new Error('Network Error'));
    mockedFetchVideo.mockResolvedValueOnce(video);

    renderAt('/videos/5');

    expect(await screen.findByRole('heading', { name: 'Uptown Funk' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('shows the average rating of the video', async () => {
    mockedFetchVideo.mockResolvedValueOnce(video);

    renderAt('/videos/5');

    const rating = await screen.findByRole('region', { name: 'Rating' });
    expect(await within(rating).findByText('4.5/5')).toBeInTheDocument();
    expect(within(rating).getByText('(2 ratings)')).toBeInTheDocument();
  });

  it('plays the video and shows its information and comments', async () => {
    mockedFetchVideo.mockResolvedValueOnce(video);

    renderAt('/videos/5');

    expect(screen.getByRole('status')).toHaveTextContent('Loading video...');
    const player = await screen.findByLabelText('Video player: Uptown Funk');
    expect(player).toHaveAttribute('src', 'development/0.mp4');
    expect(player).toHaveAttribute('poster', 'development/0.webp');
    expect(player).toHaveAttribute('controls');
    expect(mockedFetchVideo).toHaveBeenCalledWith(5);

    expect(screen.getByRole('heading', { level: 1, name: 'Uptown Funk' })).toBeInTheDocument();
    expect(screen.getByText(/Mark Ronson/)).toBeInTheDocument();
    expect(screen.getByText('19 November 2014')).toBeInTheDocument();
    expect(screen.getByText('1:19')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'About this video' })).toBeInTheDocument();
    expect(screen.getByText('Official video')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Comments 2' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Save to favourites' })).toBeInTheDocument();
    expect(screen.getByText('Great song')).toBeInTheDocument();
  });

  it('leaves out the author and description when they are unknown', async () => {
    mockedFetchVideo.mockResolvedValueOnce({ ...video, author: null, description: null });

    renderAt('/videos/5');

    expect(await screen.findByRole('heading', { level: 1, name: 'Uptown Funk' })).toBeInTheDocument();
    expect(screen.queryByText(/Mark Ronson/)).not.toBeInTheDocument();
    expect(screen.queryByText('Official video')).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'About this video' })).not.toBeInTheDocument();
  });

  it('shows a not-found state when the video does not exist', async () => {
    const error = new Error('404');
    mockedFetchVideo.mockRejectedValueOnce(error);
    mockedIsNotFound.mockReturnValueOnce(true);

    renderAt('/videos/999');

    expect(await screen.findByRole('heading', { name: 'Video not found' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to home' })).toHaveAttribute('href', '/');
    expect(screen.queryByLabelText(/Video player/)).not.toBeInTheDocument();
    expect(mockedIsNotFound).toHaveBeenCalledWith(error);
  });

  it('shows a not-found state without requesting an invalid id', () => {
    renderAt('/videos/abc');

    expect(screen.getByRole('heading', { name: 'Video not found' })).toBeInTheDocument();
    expect(mockedFetchVideo).not.toHaveBeenCalled();
  });

  it('shows an error and loads the video again on retry', async () => {
    const user = userEvent.setup();
    mockedFetchVideo.mockRejectedValueOnce(new Error('Network Error')).mockResolvedValueOnce(video);
    mockedIsNotFound.mockReturnValue(false);

    renderAt('/videos/5');

    expect(await screen.findByRole('alert')).toHaveTextContent('Could not load the video.');
    await user.click(screen.getByRole('button', { name: 'Retry' }));

    expect(await screen.findByRole('heading', { level: 1, name: 'Uptown Funk' })).toBeInTheDocument();
    expect(mockedFetchVideo).toHaveBeenCalledTimes(2);
  });

  it('links the hashtags and tags of the video to a search', async () => {
    mockedFetchVideo.mockResolvedValueOnce({
      ...video,
      description: 'Live in London #funk #live #music #2014',
      tags: ['Bruno Mars', 'pop'],
      category: 'MUSIC',
    });

    renderAt('/videos/5');

    const hashtags = await screen.findByLabelText('Hashtags');
    expect(
      within(hashtags)
        .getAllByRole('link')
        .map((link) => link.textContent)
    ).toEqual(['#funk', '#live', '#music']);
    expect(within(hashtags).getByRole('link', { name: '#funk' })).toHaveAttribute('href', '/?q=%23funk');
    // In the description every hashtag is a link, the 4th one too
    expect(screen.getAllByRole('link', { name: '#2014' })).toHaveLength(1);
    const tags = screen.getByRole('list', { name: 'Tags' });
    expect(within(tags).getByRole('link', { name: 'Bruno Mars' })).toHaveAttribute('href', '/?q=Bruno%20Mars');
    expect(screen.getByText('Music')).toBeInTheDocument();
  });

  it('starts at the second given in the link', async () => {
    mockedFetchVideo.mockResolvedValueOnce(video);

    renderAt('/videos/5?t=42');

    const player = (await screen.findByLabelText('Video player: Uptown Funk')) as HTMLVideoElement;
    fireEvent.loadedMetadata(player);
    expect(player.currentTime).toBe(42);
  });

  it('autoplays at normal speed by default', async () => {
    localStorage.clear();
    mockedFetchVideo.mockResolvedValueOnce(video);
    renderAt('/videos/5');

    const player = (await screen.findByLabelText('Video player: Uptown Funk')) as HTMLVideoElement;
    fireEvent.loadedMetadata(player);
    expect(player.autoplay).toBe(true);
    expect(player.playbackRate).toBe(1);
  });

  it('follows the playback preferences saved in the settings', async () => {
    localStorage.setItem('protube.preferences', JSON.stringify({ autoplay: false, playbackSpeed: 1.5 }));
    mockedFetchVideo.mockResolvedValueOnce(video);
    renderAt('/videos/5');

    const player = (await screen.findByLabelText('Video player: Uptown Funk')) as HTMLVideoElement;
    fireEvent.loadedMetadata(player);
    expect(player.autoplay).toBe(false);
    expect(player.playbackRate).toBe(1.5);
    expect(player.defaultPlaybackRate).toBe(1.5);
    localStorage.clear();
  });

  it('opens the share dialog with the link of the video', async () => {
    const user = userEvent.setup();
    const writeText = jest.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    mockedFetchVideo.mockResolvedValueOnce(video);
    renderAt('/videos/5');

    await user.click(await screen.findByRole('button', { name: 'Share' }));

    const dialog = screen.getByRole('dialog', { name: 'Share' });
    const link = `${window.location.origin}/videos/5`;
    expect(within(dialog).getByLabelText('Video link')).toHaveValue(link);
    expect(within(dialog).getByRole('link', { name: 'Share on WhatsApp' })).toHaveAttribute(
      'href',
      `https://wa.me/?text=Uptown%20Funk%20${encodeURIComponent(link)}`
    );
    await user.click(within(dialog).getByRole('button', { name: 'Copy' }));
    expect(writeText).toHaveBeenCalledWith(link);
    expect(within(dialog).getByRole('button', { name: 'Copied' })).toBeInTheDocument();

    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('asks anonymous visitors to log in before playing an age-restricted video', async () => {
    const user = userEvent.setup();
    mockedFetchVideo.mockResolvedValueOnce({ ...video, ageRestricted: true });
    renderAt('/videos/5');

    expect(await screen.findByRole('region', { name: 'Age-restricted video' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Video player: Uptown Funk')).not.toBeInTheDocument();
    expect(screen.getAllByText('18+').length).toBeGreaterThan(0);

    await user.click(screen.getByRole('link', { name: 'Log in' }));
    expect(screen.getByText('Login page')).toBeInTheDocument();
  });

  it('shows the Edit button only to the user who uploaded the video', async () => {
    mockedFetchVideo.mockResolvedValueOnce({ ...video, uploader: 'alice' });
    const { unmount } = renderAt('/videos/5', alice);

    expect(await screen.findByRole('link', { name: 'Edit video' })).toHaveAttribute('href', '/videos/5/edit');
    unmount();

    mockedFetchVideo.mockResolvedValueOnce({ ...video, uploader: 'someone-else' });
    renderAt('/videos/5', alice);
    expect(await screen.findByRole('button', { name: 'Share' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Edit video' })).not.toBeInTheDocument();
  });

  describe('deleting a video', () => {
    const openDialog = async () => {
      const user = userEvent.setup();
      mockedFetchVideo.mockResolvedValueOnce({ ...video, uploader: 'alice' });
      renderAt('/videos/5', alice);
      await user.click(await screen.findByRole('button', { name: 'Delete' }));
      return { user, dialog: screen.getByRole('dialog', { name: 'Delete this video?' }) };
    };

    it.each([
      ['another user', 'someone-else', alice],
      ['a visitor', 'alice', null],
      ['an imported video', null, alice],
    ])('has no button for %s', async (_, uploader, viewer) => {
      mockedFetchVideo.mockResolvedValueOnce({ ...video, uploader });
      renderAt('/videos/5', viewer);

      expect(await screen.findByRole('button', { name: 'Share' })).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Delete' })).not.toBeInTheDocument();
    });

    it('deletes it after confirming and goes back to the list', async () => {
      mockedDeleteVideo.mockResolvedValueOnce(undefined);
      const { user, dialog } = await openDialog();
      expect(dialog).toHaveAccessibleDescription(/"Uptown Funk" will be deleted with its comments/);
      expect(mockedDeleteVideo).not.toHaveBeenCalled();

      await user.click(within(dialog).getByRole('button', { name: 'Delete video' }));

      expect(await screen.findByText('Video list')).toBeInTheDocument();
      expect(mockedDeleteVideo).toHaveBeenCalledWith(5);
    });

    it('does not go back to the list when the owner already left the page', async () => {
      let finish = () => {};
      mockedDeleteVideo.mockReturnValueOnce(new Promise((resolve) => (finish = resolve)));
      const { user, dialog } = await openDialog();
      await user.click(within(dialog).getByRole('button', { name: 'Delete video' }));

      await user.click(screen.getByRole('link', { name: 'Mark Ronson' }));
      expect(screen.getByText('Profile page')).toBeInTheDocument();
      await act(async () => finish());

      expect(screen.getByText('Profile page')).toBeInTheDocument();
    });

    it('keeps it when the owner cancels', async () => {
      const { user, dialog } = await openDialog();

      await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));

      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      expect(mockedDeleteVideo).not.toHaveBeenCalled();
      expect(screen.getByRole('button', { name: 'Delete' })).toHaveFocus();
    });

    it('goes back to the list when it was already deleted', async () => {
      mockedDeleteVideo.mockRejectedValueOnce({ response: { status: 404 } });
      mockedIsNotFound.mockReturnValueOnce(true);
      const { user, dialog } = await openDialog();

      await user.click(within(dialog).getByRole('button', { name: 'Delete video' }));

      expect(await screen.findByText('Video list')).toBeInTheDocument();
    });

    it.each([
      [{ response: { status: 401 } }, 'Your session has expired. Log in again to delete this video.'],
      [{ response: { status: 403, data: { message: 'You can only delete your own videos' } } }, 'You can only delete'],
      [new Error('Network Error'), 'Could not connect to the server.'],
    ])('explains why it could not be deleted (%#)', async (error, message) => {
      mockedDeleteVideo.mockRejectedValueOnce(error);
      const { user, dialog } = await openDialog();

      await user.click(within(dialog).getByRole('button', { name: 'Delete video' }));

      expect(await within(dialog).findByRole('alert')).toHaveTextContent(message);
      expect(within(dialog).getByRole('button', { name: 'Delete video' })).toBeEnabled();
    });
  });

  it('plays an age-restricted video once a logged-in viewer confirms their age', async () => {
    const user = userEvent.setup();
    mockedFetchVideo.mockResolvedValueOnce({ ...video, ageRestricted: true });
    renderAt('/videos/5', alice);

    await user.click(await screen.findByRole('button', { name: 'I am over 18, play the video' }));

    expect(screen.getByLabelText('Video player: Uptown Funk')).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Age-restricted video' })).not.toBeInTheDocument();
  });

  it('shows a new comment first under the video', async () => {
    const user = userEvent.setup();
    mockedFetchVideo.mockResolvedValueOnce(video);
    mockedPostComment.mockResolvedValueOnce({
      id: 2,
      author: 'alice',
      text: 'Love it',
      likeCount: 0,
      publishedAt: new Date().toISOString(),
      likedByMe: false,
      username: null,
      edited: false,
      deleted: false,
      replies: [],
    });
    renderAt('/videos/5', alice);

    await user.type(await screen.findByLabelText('Add a comment'), 'Love it');
    await user.click(screen.getByRole('button', { name: 'Comment' }));

    expect(await screen.findByRole('heading', { name: 'Comments 3' })).toBeInTheDocument();
    expect(mockedPostComment).toHaveBeenCalledWith(5, 'Love it');
    const comments = screen.getByRole('list', { name: 'Comments' });
    const items = within(comments)
      .getAllByRole('listitem')
      .filter((item) => item.parentElement === comments);
    expect(within(items[0]).getByText('Love it')).toBeInTheDocument();
    expect(within(items[1]).getByText('Great song')).toBeInTheDocument();
  });

  it('shows a new reply at the end of the replies of its comment', async () => {
    const user = userEvent.setup();
    mockedFetchVideo.mockResolvedValueOnce(video);
    mockedPostReply.mockResolvedValueOnce({
      id: 4,
      author: 'alice',
      text: 'Me too',
      likeCount: 0,
      publishedAt: new Date().toISOString(),
      likedByMe: false,
      username: null,
      edited: false,
      deleted: false,
      replies: [],
    });
    renderAt('/videos/5', alice);

    await user.click(await screen.findByRole('button', { name: 'Reply to @bob' }));
    await user.type(screen.getByLabelText('Add a reply'), 'Me too');
    await user.click(screen.getByRole('button', { name: 'Reply' }));

    expect(await screen.findByRole('heading', { name: 'Comments 3' })).toBeInTheDocument();
    expect(mockedPostReply).toHaveBeenCalledWith(5, 1, 'Me too');
    const replies = within(screen.getByRole('list', { name: 'Replies to @bob' })).getAllByRole('listitem');
    expect(replies).toHaveLength(2);
    expect(within(replies[1]).getByText('Me too')).toBeInTheDocument();
  });

  it('updates the like count and state of a comment', async () => {
    const user = userEvent.setup();
    mockedFetchVideo.mockResolvedValueOnce(video);
    mockedSetCommentLike.mockResolvedValueOnce({ likeCount: 3, liked: true });
    renderAt('/videos/5', alice);

    await user.click(await screen.findByRole('button', { name: 'Like comment by @bob, 2 likes' }));

    const like = await screen.findByRole('button', { name: 'Like comment by @bob, 3 likes' });
    expect(like).toHaveAttribute('aria-pressed', 'true');
    expect(mockedSetCommentLike).toHaveBeenCalledWith(5, 1, true);
  });

  it('updates the like of a reply', async () => {
    const user = userEvent.setup();
    mockedFetchVideo.mockResolvedValueOnce(video);
    mockedSetCommentLike.mockResolvedValueOnce({ likeCount: 1, liked: true });
    renderAt('/videos/5', alice);

    await user.click(await screen.findByRole('button', { name: 'Like comment by @carol, 0 likes' }));

    expect(await screen.findByRole('button', { name: 'Like comment by @carol, 1 like' })).toHaveAttribute(
      'aria-pressed',
      'true'
    );
    expect(mockedSetCommentLike).toHaveBeenCalledWith(5, 3, true);
  });

  describe('your own comments', () => {
    const comment = video.comments[0];
    const mine = { ...comment, author: 'alice', username: 'alice' };
    const myReply = { ...comment.replies[0], author: 'alice', username: 'alice' };

    const remove = async (user: ReturnType<typeof userEvent.setup>) => {
      (deleteComment as jest.Mock).mockResolvedValueOnce(undefined);
      await user.click(await screen.findByRole('button', { name: 'Delete your comment' }));
      await user.click(screen.getByRole('button', { name: 'Yes, delete' }));
    };

    it('shows the new text of an edited reply', async () => {
      const user = userEvent.setup();
      mockedFetchVideo.mockResolvedValueOnce({ ...video, comments: [{ ...comment, replies: [myReply] }] });
      (editComment as jest.Mock).mockResolvedValueOnce({ ...myReply, text: 'So true!', edited: true });
      renderAt('/videos/5', alice);

      await user.click(await screen.findByRole('button', { name: 'Edit your comment' }));
      await user.type(screen.getByRole('textbox', { name: 'Edit your comment' }), '!');
      await user.click(screen.getByRole('button', { name: 'Save' }));

      expect(await screen.findByText('So true!')).toBeInTheDocument();
      expect(screen.getByText('(edited)')).toBeInTheDocument();
      expect(screen.getByText('Great song')).toBeInTheDocument();
    });

    it('removes a comment without replies', async () => {
      const user = userEvent.setup();
      mockedFetchVideo.mockResolvedValueOnce({ ...video, comments: [{ ...mine, replies: [] }] });
      renderAt('/videos/5', alice);

      await remove(user);

      expect(await screen.findByRole('heading', { name: 'Comments 0' })).toHaveFocus();
      expect(screen.getByText('No comments yet.')).toBeInTheDocument();
    });

    it('keeps a comment with replies as deleted until its last reply is deleted', async () => {
      const user = userEvent.setup();
      mockedFetchVideo.mockResolvedValueOnce({
        ...video,
        comments: [{ ...mine, replies: [{ ...myReply, username: 'alice' }] }],
      });
      renderAt('/videos/5', alice);

      await user.click((await screen.findAllByRole('button', { name: 'Delete your comment' }))[0]);
      (deleteComment as jest.Mock).mockResolvedValueOnce(undefined);
      await user.click(screen.getByRole('button', { name: 'Yes, delete' }));

      expect(await screen.findByText('[deleted]')).toBeInTheDocument();
      expect(screen.queryByText('Great song')).not.toBeInTheDocument();
      expect(screen.getByText('So true')).toBeInTheDocument();
      expect(screen.getByRole('heading', { name: 'Comments 1' })).toBeInTheDocument();

      await remove(user);

      expect(await screen.findByText('No comments yet.')).toBeInTheDocument();
      expect(screen.queryByText('[deleted]')).not.toBeInTheDocument();
    });
  });

  it('asks anonymous visitors to log in to comment', async () => {
    const user = userEvent.setup();
    mockedFetchVideo.mockResolvedValueOnce(video);
    renderAt('/videos/5');

    await user.click(await screen.findByRole('link', { name: 'Log in to comment' }));

    expect(screen.getByText('Login page')).toBeInTheDocument();
  });

  it('offers to subscribe to the channel of the video, also for imported videos', async () => {
    mockedFetchVideo.mockResolvedValueOnce(video);
    renderAt('/videos/5', alice);

    expect(await screen.findByText('3 subscribers')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Subscribe' })).toBeInTheDocument();
    expect(mockedFetchSubscription).toHaveBeenCalledWith('Mark Ronson');
  });

  it('has no subscribe button for videos without author', async () => {
    mockedFetchVideo.mockResolvedValueOnce({ ...video, author: null });
    renderAt('/videos/5', alice);

    expect(await screen.findByRole('button', { name: 'Share' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Subscribe' })).not.toBeInTheDocument();
  });

  describe('in another language', () => {
    afterEach(() => localStorage.clear());

    it('shows the information of the video in Spanish', async () => {
      localStorage.setItem('protube.language', 'es');
      mockedFetchVideo.mockResolvedValueOnce({ ...video, category: 'MUSIC', tags: ['funk'] });

      renderAt('/videos/5');

      expect(await screen.findByLabelText('Reproductor de vídeo: Uptown Funk')).toBeInTheDocument();
      expect(screen.getByText('19 de noviembre de 2014')).toBeInTheDocument();
      expect(screen.getByRole('heading', { name: 'Sobre este vídeo' })).toBeInTheDocument();
      expect(screen.getByText('Música')).toBeInTheDocument();
      expect(screen.getByRole('list', { name: 'Etiquetas' })).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Compartir' })).toBeInTheDocument();
      expect(await screen.findByRole('button', { name: 'Guardar en favoritos' })).toBeInTheDocument();
    });

    it('shows the not-found state in Catalan', () => {
      localStorage.setItem('protube.language', 'ca');

      renderAt('/videos/abc');

      expect(screen.getByRole('heading', { name: "No s'ha trobat el vídeo" })).toBeInTheDocument();
      expect(screen.getByRole('link', { name: "Torna a l'inici" })).toBeInTheDocument();
    });

    it('asks to confirm the age in Catalan', async () => {
      localStorage.setItem('protube.language', 'ca');
      mockedFetchVideo.mockResolvedValueOnce({ ...video, ageRestricted: true });

      renderAt('/videos/5', alice);

      expect(await screen.findByRole('region', { name: "Vídeo amb restricció d'edat" })).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Tinc més de 18 anys, reprodueix el vídeo' })).toBeInTheDocument();
    });
  });
});
