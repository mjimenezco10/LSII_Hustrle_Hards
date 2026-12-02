import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import App, { AppRoutes } from '../App';
import { AuthProvider } from '../auth/AuthProvider';
import { ThemeProvider } from '../theme/ThemeProvider';
import { fetchVideo, fetchVideos } from '../videos/videosApi';

jest.mock('../videos/videosApi', () => ({
  ...jest.requireActual('../videos/videosApi'),
  fetchVideos: jest.fn(),
  fetchVideo: jest.fn(),
  recordView: jest.fn().mockResolvedValue(undefined),
}));
jest.mock('../ratings/ratingsApi', () => ({
  ...jest.requireActual('../ratings/ratingsApi'),
  fetchRating: jest.fn().mockResolvedValue({ average: null, count: 0, myScore: null }),
}));
const mockedFetchVideos = fetchVideos as jest.MockedFunction<typeof fetchVideos>;
const mockedFetchVideo = fetchVideo as jest.MockedFunction<typeof fetchVideo>;

const renderAt = (path: string) =>
  render(
    <ThemeProvider>
      <AuthProvider>
        <MemoryRouter initialEntries={[path]}>
          <AppRoutes />
        </MemoryRouter>
      </AuthProvider>
    </ThemeProvider>
  );

describe('App', () => {
  beforeEach(() => {
    localStorage.clear();
    mockedFetchVideos.mockReset();
    mockedFetchVideo.mockReset();
    mockedFetchVideos.mockResolvedValue({
      content: [
        {
          id: 1,
          title: 'Video 1',
          author: 'Author',
          durationSeconds: 60,
          publishedAt: '2024-01-01T00:00:00Z',
          thumbnailUrl: '/media/1.webp',
          videoUrl: '/media/1.mp4',
          ageRestricted: false,
        },
      ],
      page: 0,
      size: 12,
      totalElements: 1,
      totalPages: 1,
    });
    mockedFetchVideo.mockResolvedValue({
      id: 1,
      title: 'Video 1',
      description: 'Description',
      author: 'Author',
      durationSeconds: 60,
      width: 1280,
      height: 720,
      publishedAt: '2024-01-01T00:00:00Z',
      videoUrl: '/media/1.mp4',
      thumbnailUrl: '/media/1.webp',
      tags: [],
      category: null,
      ageRestricted: false,
      uploader: null,
      comments: [],
    });
  });

  it('shows the video list on the home page', async () => {
    render(<App />);

    expect(await screen.findByRole('img', { name: 'Video 1' })).toBeInTheDocument();
  });

  it('opens the page of a video from the list', async () => {
    const user = userEvent.setup();
    renderAt('/');

    await user.click(await screen.findByRole('link', { name: 'Video 1' }));

    expect(await screen.findByLabelText('Video player: Video 1')).toBeInTheDocument();
    expect(mockedFetchVideo).toHaveBeenCalledWith(1);
  });

  it('goes to the login page and back home from the navbar', async () => {
    const user = userEvent.setup();
    renderAt('/');

    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(screen.getByRole('heading', { name: 'Log in' })).toBeInTheDocument();
    expect(screen.queryByRole('list', { name: 'Videos' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'ProTube' }));
    expect(await screen.findByRole('list', { name: 'Videos' })).toBeInTheDocument();
  });

  it('opens the settings page from the navbar', async () => {
    const user = userEvent.setup();
    renderAt('/');

    await user.click(screen.getByRole('button', { name: 'Settings' }));

    expect(screen.getByRole('heading', { name: 'Appearance' })).toBeInTheDocument();
  });

  it('keeps the dark theme chosen in the navbar on every page and after a reload', async () => {
    const user = userEvent.setup();
    const { unmount } = renderAt('/');

    await user.click(screen.getByRole('button', { name: 'Theme: System' }));
    await user.click(screen.getByRole('button', { name: 'Dark' }));
    expect(document.documentElement).toHaveAttribute('data-bs-theme', 'dark');

    // Navigating keeps it
    await user.click(screen.getByRole('button', { name: 'Settings' }));
    expect(screen.getByRole('radio', { name: 'Dark' })).toBeChecked();
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(document.documentElement).toHaveAttribute('data-bs-theme', 'dark');

    // Reloading keeps it
    unmount();
    document.documentElement.removeAttribute('data-bs-theme');
    renderAt('/');
    expect(document.documentElement).toHaveAttribute('data-bs-theme', 'dark');
    expect(screen.getByRole('button', { name: 'Theme: Dark' })).toBeInTheDocument();
  });

  it('switches to the light theme from the settings page', async () => {
    const user = userEvent.setup();
    renderAt('/settings');

    await user.click(screen.getByRole('radio', { name: 'Light' }));

    expect(document.documentElement).toHaveAttribute('data-bs-theme', 'light');
    expect(screen.getByRole('button', { name: 'Theme: Light' })).toBeInTheDocument();
  });

  it('sends anonymous visitors of the analytics page to the login page', () => {
    renderAt('/analytics');

    expect(screen.getByRole('heading', { name: 'Log in' })).toBeInTheDocument();
  });

  it('shows a not-found page for unknown routes', () => {
    renderAt('/does-not-exist');

    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
  });

  describe('search', () => {
    it('searches videos from the home page', async () => {
      const user = userEvent.setup();
      renderAt('/');
      await screen.findByRole('list', { name: 'Videos' });

      await user.type(screen.getByRole('combobox', { name: 'Search videos' }), 'video{Enter}');

      expect(await screen.findByRole('list', { name: 'Results for "video"' })).toBeInTheDocument();
      expect(mockedFetchVideos).toHaveBeenCalledWith(0, 12, 'video');
    });

    it('opens the search written in the URL', async () => {
      renderAt('/?q=cats');

      expect(await screen.findByRole('list', { name: 'Results for "cats"' })).toBeInTheDocument();
      expect(screen.getByRole('combobox', { name: 'Search videos' })).toHaveValue('cats');
      expect(mockedFetchVideos).toHaveBeenCalledWith(0, 12, 'cats');
    });

    it('clears the search when going home from the navbar', async () => {
      const user = userEvent.setup();
      renderAt('/?q=cats');
      await screen.findByRole('list', { name: 'Results for "cats"' });

      await user.click(screen.getByRole('button', { name: 'ProTube' }));

      expect(await screen.findByRole('list', { name: 'Videos' })).toBeInTheDocument();
      expect(screen.getByRole('combobox', { name: 'Search videos' })).toHaveValue('');
    });
  });
});
