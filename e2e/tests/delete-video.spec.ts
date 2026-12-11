import { expect, test } from '@playwright/test';
import { BACKEND_URL } from '../env';
import { loginAsNewUser, openVideoFromSearch, registerNewUser, uploadVideoAs } from './support';

test.describe('Delete a video', () => {
  test('the owner deletes a video and it is no longer listed', async ({ page, request }) => {
    const owner = await loginAsNewUser(page, request);
    const fan = await registerNewUser(request, 'fan');
    const title = `E2E delete ${Date.now()}`;
    const videoId = await uploadVideoAs(request, owner, title);
    const headers = { Authorization: `Bearer ${fan.token}` };
    const commented = await request.post(`${BACKEND_URL}/api/videos/${videoId}/comments`, {
      headers,
      data: { text: 'Please keep it' },
    });
    expect(commented.status(), await commented.text()).toBe(201);
    const saved = await request.put(`${BACKEND_URL}/api/favourites/${videoId}`, { headers });
    expect(saved.status(), await saved.text()).toBe(200);

    await openVideoFromSearch(page, title);
    // Cancelling keeps the video
    await page.getByRole('button', { name: 'Delete', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: 'Delete this video?' });
    await expect(dialog).toContainText(title);
    await dialog.getByRole('button', { name: 'Cancel' }).click();
    await expect(dialog).toBeHidden();
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible();

    await page.getByRole('button', { name: 'Delete', exact: true }).click();
    await dialog.getByRole('button', { name: 'Delete video' }).click();

    // Back to the list, without the video
    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByRole('list', { name: 'Videos' }).getByRole('listitem').first()).toBeVisible();
    await expect(page.getByRole('link', { name: title })).toHaveCount(0);
    await page.getByRole('combobox', { name: 'Search videos' }).fill(title);
    await page.getByRole('button', { name: 'Search', exact: true }).click();
    await expect(page.getByText(`No videos match "${title}".`)).toBeVisible();
    await page.goto(`/videos/${videoId}`);
    await expect(page.getByRole('heading', { name: 'Video not found' })).toBeVisible();
  });

  test('another user has no delete button and the API denies it', async ({ page, request }) => {
    const owner = await registerNewUser(request, 'owner');
    const title = `E2E keep ${Date.now()}`;
    const videoId = await uploadVideoAs(request, owner, title);
    const other = await loginAsNewUser(page, request);

    await page.goto(`/videos/${videoId}`);
    await expect(page.getByRole('button', { name: 'Share' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Delete', exact: true })).toBeHidden();

    const denied = await request.delete(`${BACKEND_URL}/api/videos/${videoId}`, {
      headers: { Authorization: `Bearer ${other.token}` },
    });
    expect(denied.status()).toBe(403);
    await page.reload();
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible();
  });
});
