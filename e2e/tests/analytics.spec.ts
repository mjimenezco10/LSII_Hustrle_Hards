import { expect, test } from '@playwright/test';
import { BACKEND_URL } from '../env';
import { loginAsNewUser, registerNewUser, uploadVideoAs } from './support';

test.describe('Analytics of my videos', () => {
  test('a user without videos sees the empty state', async ({ page, request }) => {
    await loginAsNewUser(page, request);

    await page.goto('/analytics');
    await expect(page.getByRole('heading', { level: 1, name: 'Analytics' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'No analytics yet' })).toBeVisible();
  });

  test('the owner sees the views of a video watched by a visitor', async ({ page, request, browser }) => {
    const owner = await loginAsNewUser(page, request);
    const title = `E2E analytics ${Date.now()}`;
    const videoId = await uploadVideoAs(request, owner, title);

    // An anonymous visitor in another browser opens the video, which counts a view
    const visitor = await browser.newPage();
    await visitor.goto(`/videos/${videoId}`);
    await expect(visitor.getByRole('heading', { level: 1, name: title })).toBeVisible();
    await visitor.close();

    await page.goto('/analytics');
    const totals = page.getByRole('list', { name: 'Totals' });
    await expect(totals.getByRole('listitem').filter({ hasText: 'Videos' })).toHaveText(/Videos\s*1$/);
    await expect(totals.getByRole('listitem').filter({ hasText: 'Total views' })).not.toHaveText(/Total views\s*0$/);

    const videos = page.getByRole('region', { name: 'Your videos' });
    await expect(videos.getByRole('row').filter({ hasText: title })).toBeVisible();
    await videos.getByRole('link', { name: title }).click();
    await expect(page).toHaveURL(new RegExp(`/videos/${videoId}$`));
  });

  test('the owner sees the ratings and favourites of a video', async ({ page, request, browser }) => {
    const owner = await loginAsNewUser(page, request);
    const title = `E2E analytics rated ${Date.now()}`;
    const videoId = await uploadVideoAs(request, owner, title);

    // Nobody has rated it yet: a dash, not a 0.0
    await page.goto('/analytics');
    const row = page.getByRole('region', { name: 'Your videos' }).getByRole('row').filter({ hasText: title });
    await expect(row.getByRole('cell', { name: 'No ratings yet' })).toContainText('—');
    await expect(row.getByRole('cell').last()).toHaveText('0');

    // A user rates it and saves it as favourite on its page
    const visitor = await browser.newPage();
    await loginAsNewUser(visitor, request);
    await visitor.goto(`/videos/${videoId}`);
    const rating = visitor.getByRole('region', { name: 'Rating' });
    await rating.getByRole('radio', { name: '4 stars' }).click();
    await expect(rating.getByRole('status')).toHaveText('Thanks! Your rating was saved.');
    await visitor.getByRole('button', { name: 'Save to favourites' }).click();
    await expect(visitor.getByRole('button', { name: 'Saved' })).toBeVisible();
    await visitor.close();

    // Another one only rates it
    const other = await registerNewUser(request, 'rater');
    const rated = await request.put(`${BACKEND_URL}/api/videos/${videoId}/rating`, {
      headers: { Authorization: `Bearer ${other.token}` },
      data: { score: 5 },
    });
    expect(rated.ok()).toBeTruthy();

    await page.reload();
    await expect(row.getByRole('cell', { name: '4.5/5 (2 ratings)' })).toBeVisible();
    await expect(row.getByRole('cell').last()).toHaveText('1');
  });

  test('visitors and other users cannot see the analytics of a video', async ({ page, request }) => {
    const owner = await registerNewUser(request, 'owner');
    const title = `E2E analytics private ${Date.now()}`;
    await uploadVideoAs(request, owner, title);

    const anonymous = await request.get(`${BACKEND_URL}/api/analytics`);
    expect(anonymous.status()).toBe(401);

    await loginAsNewUser(page, request);
    await page.goto('/analytics');
    await expect(page.getByRole('heading', { name: 'No analytics yet' })).toBeVisible();
    await expect(page.getByText(title)).toBeHidden();
  });
});
