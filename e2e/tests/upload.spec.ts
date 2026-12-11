import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { expect, test } from '@playwright/test';
import { BACKEND_URL } from '../env';
import {
  expectVideoToPlay,
  loginAsNewUser,
  openVideoFromSearch,
  publishVideoTheServerRejects,
  registerNewUser,
  VIDEO_CONTENT_ERROR,
} from './support';

const SAMPLE_VIDEO = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'fixtures', 'upload-sample.mp4');

test.describe('Upload a video', () => {
  // The file passes every check of the page (.mp4, video/mp4, the browser can play it) and only the backend rejects it
  test('a video that the server rejects shows its error next to the file and is not published', async ({
    page,
    request,
  }) => {
    await loginAsNewUser(page, request);
    const title = `E2E rejected upload ${Date.now()}`;

    await publishVideoTheServerRejects(page, title);

    await expect(page.getByLabel('Preview of your video')).toHaveAccessibleDescription(VIDEO_CONTENT_ERROR);
    await expect(page.getByRole('button', { name: 'Choose another file' })).toHaveAccessibleDescription(
      VIDEO_CONTENT_ERROR
    );
    // The user stays on the form with their details, and nothing was published
    await expect(page).toHaveURL(/\/upload$/);
    await expect(page.getByLabel('Title (required)')).toHaveValue(title);
    await expect(page.getByRole('button', { name: 'Publish' })).toBeEnabled();
    const search = await request.get(`${BACKEND_URL}/api/videos`, { params: { q: title } });
    const titles = ((await search.json()).content as { title: string }[]).map((video) => video.title);
    expect(titles).not.toContain(title);
  });

  test('a logged-in user uploads a video that others can find and play', async ({ page, request }) => {
    const user = await loginAsNewUser(page, request);
    const title = `E2E upload ${Date.now()}`;

    await page.goto('/');
    await page.getByRole('button', { name: 'Create' }).click();
    await expect(page).toHaveURL(/\/upload$/);
    await expect(page.getByRole('heading', { name: 'Upload video' })).toBeVisible();

    await page.getByLabel('Select video file').setInputFiles(SAMPLE_VIDEO);

    // The title is suggested from the file name; the browser reads the video to offer frames as thumbnails
    const titleInput = page.getByLabel('Title (required)');
    await expect(titleInput).toHaveValue('upload sample');
    await expect(page.getByRole('button', { name: 'Use frame 1 as thumbnail' })).toBeVisible();

    await titleInput.fill(title);
    await page.getByLabel('Description').fill('Uploaded by the E2E suite #playwright');
    await page.getByLabel('Category').selectOption({ index: 1 });
    await page.getByRole('button', { name: 'Use frame 2 as thumbnail' }).click();
    await page.getByRole('button', { name: 'Publish' }).click();

    // After publishing, the video page opens and plays the uploaded file
    await expect(page).toHaveURL(/\/videos\/\d+$/);
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible();
    await expect(page.getByText(user.username).first()).toBeVisible();
    await expectVideoToPlay(page.getByLabel(`Video player: ${title}`));

    // The new video is in the catalog: search finds it and it plays again
    await openVideoFromSearch(page, title);
    await expectVideoToPlay(page.getByLabel(`Video player: ${title}`));
  });

  test('a file that is not a video is rejected before uploading', async ({ page, request }) => {
    await loginAsNewUser(page, request);
    await page.goto('/upload');

    await page.getByLabel('Select video file').setInputFiles({
      name: 'notes.txt',
      mimeType: 'text/plain',
      buffer: Buffer.from('not a video'),
    });

    await expect(page.getByRole('alert')).toHaveText('Choose an MP4 or WebM video.');
    await expect(page.getByRole('button', { name: 'Publish' })).toBeHidden();
  });

  test('a thumbnail whose content is not an image is rejected and nothing is published', async ({ page, request }) => {
    await loginAsNewUser(page, request);
    const title = `E2E fake thumbnail ${Date.now()}`;
    await page.goto('/upload');

    await page.getByLabel('Select video file').setInputFiles(SAMPLE_VIDEO);
    await page.getByLabel('Title (required)').fill(title);
    // The page only checks the type of the image; the backend checks its real content
    await page.getByLabel('Upload thumbnail image').setInputFiles({
      name: 'frame.png',
      mimeType: 'image/png',
      buffer: Buffer.from('not an image'),
    });
    await page.getByRole('button', { name: 'Publish' }).click();

    await expect(page.getByRole('alert')).toHaveText(
      'The content of the thumbnail does not match its format (JPG, PNG or WebP)'
    );
    await expect(page).toHaveURL(/\/upload$/);
    const search = await request.get(`${BACKEND_URL}/api/videos`, { params: { q: title } });
    const titles = ((await search.json()).content as { title: string }[]).map((video) => video.title);
    expect(titles).not.toContain(title);
  });

  // The browser cannot read a fake video, so only a client that calls the API directly can send one: the backend
  // checks the real content (magic bytes) and publishes nothing
  test('the API rejects a file sent as MP4 whose content is not a video', async ({ request }) => {
    const user = await registerNewUser(request);
    const title = `E2E fake video ${Date.now()}`;

    const response = await request.post(`${BACKEND_URL}/api/videos`, {
      headers: { Authorization: `Bearer ${user.token}` },
      multipart: {
        metadata: {
          name: 'metadata.json',
          mimeType: 'application/json',
          buffer: Buffer.from(JSON.stringify({ title, durationSeconds: 1 })),
        },
        video: { name: 'notes.mp4', mimeType: 'video/mp4', buffer: Buffer.from('this is only some text') },
        thumbnail: { name: 'frame.png', mimeType: 'image/png', buffer: Buffer.from([0x89, 0x50, 0x4e, 0x47]) },
      },
    });

    expect(response.status()).toBe(400);
    expect((await response.json()).fieldErrors.video).toBe(
      'The content of the video does not match its format (MP4 or WebM)'
    );
    const search = await request.get(`${BACKEND_URL}/api/videos`, { params: { q: title } });
    const titles = ((await search.json()).content as { title: string }[]).map((video) => video.title);
    expect(titles).not.toContain(title);
  });
});
