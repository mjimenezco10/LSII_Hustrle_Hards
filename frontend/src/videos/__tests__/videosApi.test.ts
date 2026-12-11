import axios from 'axios';
import {
  deleteComment,
  deleteVideo,
  editComment,
  fetchVideo,
  fetchVideos,
  isNotFound,
  postComment,
  postReply,
  setCommentLike,
  toMediaUrl,
  updateVideo,
  uploadVideo,
  type UploadMetadata,
} from '../videosApi';

jest.mock('axios');
const mockedAxios = axios as jest.Mocked<typeof axios>;

describe('videosApi', () => {
  beforeEach(() => jest.resetAllMocks());

  it('fetches one page of videos', async () => {
    const page = { content: [], page: 1, size: 12, totalElements: 12, totalPages: 1 };
    mockedAxios.get.mockResolvedValueOnce({ data: page });

    await expect(fetchVideos(1, 12)).resolves.toEqual(page);
    expect(mockedAxios.get).toHaveBeenCalledWith('other/videos', { params: { page: 1, size: 12 } });
  });

  it('fetches the detail of one video', async () => {
    const video = { id: 5, title: 'Video 5' };
    mockedAxios.get.mockResolvedValueOnce({ data: video });

    await expect(fetchVideo(5)).resolves.toEqual(video);
    expect(mockedAxios.get).toHaveBeenCalledWith('other/videos/5');
  });

  it('uploads a video as a multipart form and reports the progress', async () => {
    const created = { id: 9, title: 'Trip' };
    mockedAxios.post.mockResolvedValueOnce({ data: created });
    const metadata: UploadMetadata = {
      title: 'Trip',
      description: '',
      tags: ['beach'],
      category: null,
      ageRestricted: false,
      durationSeconds: 10,
      width: null,
      height: null,
    };
    const video = new File(['v'], 'trip.mp4', { type: 'video/mp4' });
    const onProgress = jest.fn();

    await expect(uploadVideo(metadata, video, new Blob(['t'], { type: 'image/jpeg' }), onProgress)).resolves.toEqual(
      created
    );

    const [url, form, config] = mockedAxios.post.mock.calls[0] as [
      string,
      FormData,
      { onUploadProgress: (e: object) => void },
    ];
    expect(url).toBe('other/videos');
    expect(form.get('video')).toBe(video);
    expect((form.get('thumbnail') as File).name).toBe('thumbnail.jpg');
    const metadataPart = form.get('metadata') as Blob;
    expect(metadataPart.type).toBe('application/json');
    // jsdom's Blob has no text(), so it is read with a FileReader
    const json = await new Promise<string>((resolve) => {
      const reader = new FileReader();
      reader.onload = () => resolve(reader.result as string);
      reader.readAsText(metadataPart);
    });
    expect(JSON.parse(json)).toEqual(metadata);
    config.onUploadProgress({ loaded: 25, total: 100 });
    config.onUploadProgress({ loaded: 25 });
    expect(onProgress).toHaveBeenCalledTimes(1);
    expect(onProgress).toHaveBeenCalledWith(0.25);
  });

  it('saves the new metadata of a video', async () => {
    const updated = { id: 7, title: 'New' };
    mockedAxios.put.mockResolvedValueOnce({ data: updated });
    const changes = { title: 'New', description: '', tags: [], category: null, ageRestricted: false };

    await expect(updateVideo(7, changes)).resolves.toEqual(updated);
    expect(mockedAxios.put).toHaveBeenCalledWith('other/videos/7', changes);
  });

  it('deletes a video', async () => {
    mockedAxios.delete.mockResolvedValueOnce({});

    await deleteVideo(7);

    expect(mockedAxios.delete).toHaveBeenCalledWith('other/videos/7');
  });

  it('detects not found errors', () => {
    mockedAxios.isAxiosError.mockReturnValue(true);

    expect(isNotFound({ response: { status: 404 } })).toBe(true);
    expect(isNotFound({ response: { status: 500 } })).toBe(false);
    expect(isNotFound({})).toBe(false);
  });

  it('does not treat other errors as not found', () => {
    mockedAxios.isAxiosError.mockReturnValue(false);

    expect(isNotFound(new Error('Network Error'))).toBe(false);
  });

  it('sends the trimmed search text as q', async () => {
    mockedAxios.get.mockResolvedValueOnce({
      data: { content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 },
    });

    await fetchVideos(0, 12, '  cats ');

    expect(mockedAxios.get).toHaveBeenCalledWith('other/videos', { params: { q: 'cats', page: 0, size: 12 } });
  });

  it('does not send q for a blank search', async () => {
    mockedAxios.get.mockResolvedValueOnce({
      data: { content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 },
    });

    await fetchVideos(0, 12, '   ');

    expect(mockedAxios.get).toHaveBeenCalledWith('other/videos', { params: { page: 0, size: 12 } });
  });

  it('posts a comment on a video', async () => {
    const comment = { id: 7, author: 'alice', text: 'Hi', likeCount: 0, publishedAt: '2026-11-12T10:00:00Z' };
    mockedAxios.post.mockResolvedValueOnce({ data: comment });

    await expect(postComment(5, 'Hi')).resolves.toEqual(comment);
    expect(mockedAxios.post).toHaveBeenCalledWith('other/videos/5/comments', { text: 'Hi' });
  });

  it('posts a reply to a comment', async () => {
    const reply = {
      id: 8,
      author: 'alice',
      text: 'Agree',
      likeCount: 0,
      publishedAt: null,
      likedByMe: false,
      replies: [],
    };
    mockedAxios.post.mockResolvedValueOnce({ data: reply });

    await expect(postReply(5, 7, 'Agree')).resolves.toEqual(reply);
    expect(mockedAxios.post).toHaveBeenCalledWith('other/videos/5/comments/7/replies', { text: 'Agree' });
  });

  it('edits a comment', async () => {
    const edited = { id: 7, text: 'Better', edited: true };
    mockedAxios.put.mockResolvedValueOnce({ data: edited });

    await expect(editComment(5, 7, 'Better')).resolves.toEqual(edited);
    expect(mockedAxios.put).toHaveBeenCalledWith('other/videos/5/comments/7', { text: 'Better' });
  });

  it('deletes a comment', async () => {
    mockedAxios.delete.mockResolvedValueOnce({});

    await deleteComment(5, 7);

    expect(mockedAxios.delete).toHaveBeenCalledWith('other/videos/5/comments/7');
  });

  it('likes a comment with a PUT', async () => {
    mockedAxios.put.mockResolvedValueOnce({ data: { likeCount: 3, liked: true } });

    await expect(setCommentLike(5, 7, true)).resolves.toEqual({ likeCount: 3, liked: true });
    expect(mockedAxios.put).toHaveBeenCalledWith('other/videos/5/comments/7/like');
  });

  it('unlikes a comment with a DELETE', async () => {
    mockedAxios.delete.mockResolvedValueOnce({ data: { likeCount: 2, liked: false } });

    await expect(setCommentLike(5, 7, false)).resolves.toEqual({ likeCount: 2, liked: false });
    expect(mockedAxios.delete).toHaveBeenCalledWith('other/videos/5/comments/7/like');
  });

  it('builds media urls on the media server', () => {
    expect(toMediaUrl('/media/0.webp')).toBe('development/0.webp');
  });
});
