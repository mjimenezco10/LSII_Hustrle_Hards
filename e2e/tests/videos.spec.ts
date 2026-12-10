import { expect, test } from '@playwright/test';
import {
  expectVideoToPlay,
  findInVideoGrid,
  openVideoFromSearch,
  registerNewUser,
  SEED_VIDEOS,
  uploadVideoAs,
} from './support';

test.describe('Browse, search and play videos', () => {
  test('the home page lists the videos of the store', async ({ page }) => {
    await page.goto('/');
    await findInVideoGrid(page, SEED_VIDEOS.mountain);
    await findInVideoGrid(page, SEED_VIDEOS.city);
  });

  test('searching by title shows only the matching videos and keeps the search in the URL', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('combobox', { name: 'Search videos' }).fill('mountain');
    await page.getByRole('button', { name: 'Search', exact: true }).click();

    await expect(page).toHaveURL(/\?q=mountain$/);
    const results = page.getByRole('list', { name: 'Results for "mountain"' });
    await expect(results.getByRole('link', { name: SEED_VIDEOS.mountain })).toBeVisible();
    await expect(results.getByRole('link', { name: SEED_VIDEOS.city })).toBeHidden();

    // The back button returns to the full list
    await page.goBack();
    await findInVideoGrid(page, SEED_VIDEOS.city);
  });

  test('every word of a search is found, in any order and in different fields', async ({ page }) => {
    // "walk" and "city" are in the title, "night" in the title and the description, in another order
    await page.goto('/?q=walk%20night%20city');

    const results = page.getByRole('list', { name: 'Results for "walk night city"' });
    await expect(results.getByRole('link', { name: SEED_VIDEOS.city })).toBeVisible();
    await expect(results.getByRole('link', { name: SEED_VIDEOS.mountain })).toBeHidden();
  });

  test('a video is found by one of its tags', async ({ page, request }) => {
    const uploader = await registerNewUser(request);
    const tag = `e2etag${Date.now().toString(36)}`;
    const title = `Tagged video ${tag.slice(-6)}`;
    await uploadVideoAs(request, uploader, title, { tags: ['holidays', tag] });

    await page.goto('/');
    await page.getByRole('combobox', { name: 'Search videos' }).fill(tag);
    await page.getByRole('button', { name: 'Search', exact: true }).click();

    const results = page.getByRole('list', { name: `Results for "${tag}"` });
    await expect(results.getByRole('link', { name: title })).toBeVisible();
    await expect(results.getByRole('listitem')).toHaveCount(1);
  });

  // US-04: a list bigger than one page (12 videos) loads the next page without errors. The videos share a word unique
  // to this test, so searching it lists only them even while other tests upload videos in parallel.
  test('a list bigger than one page loads the second page with other videos', async ({ page, request }) => {
    const uploader = await registerNewUser(request);
    const word = `e2epage${Date.now().toString(36)}`;
    const titles = Array.from(
      { length: 13 },
      (_, index) => `Paged video ${word} ${String(index + 1).padStart(2, '0')}`
    );
    await Promise.all(titles.map((title) => uploadVideoAs(request, uploader, title)));

    await page.goto('/');
    await page.getByRole('combobox', { name: 'Search videos' }).fill(word);
    await page.getByRole('button', { name: 'Search', exact: true }).click();

    // First page: 12 of the 13 videos, and a button for the rest
    const videos = page.getByRole('list', { name: `Results for "${word}"` }).getByRole('link', { name: word });
    await expect(videos).toHaveCount(12);
    const firstPage = await videos.allInnerTexts();

    await page.getByRole('button', { name: 'Load more' }).click();

    // Second page: the missing video is added below the first page, without an error, and there is nothing more
    await expect(videos).toHaveCount(13);
    await expect(page.getByRole('alert')).toBeHidden();
    await expect(page.getByRole('button', { name: 'Load more' })).toBeHidden();
    const shown = (await videos.allInnerTexts()).map((text) => text.trim());
    const secondPage = shown.filter((title) => !firstPage.map((text) => text.trim()).includes(title));
    expect(secondPage).toHaveLength(1);
    expect([...shown].sort()).toEqual(titles);
  });

  test('an empty search shows the whole list without an error', async ({ page }) => {
    await page.goto('/?q=mountain');
    const search = page.getByRole('combobox', { name: 'Search videos' });
    await search.fill('   ');
    await page.getByRole('button', { name: 'Search', exact: true }).click();

    await findInVideoGrid(page, SEED_VIDEOS.city);
    await findInVideoGrid(page, SEED_VIDEOS.mountain);
    await expect(page.getByRole('alert')).toBeHidden();
  });

  test('typing suggests titles and choosing one searches it', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('combobox', { name: 'Search videos' }).fill('city');
    await page.getByRole('listbox', { name: 'Suggestions' }).getByRole('option', { name: SEED_VIDEOS.city }).click();

    await expect(page.getByRole('list', { name: `Results for "${SEED_VIDEOS.city}"` })).toBeVisible();
  });

  test('a search without matches says so', async ({ page }) => {
    await page.goto('/?q=zzzz-no-such-video');
    await expect(page.getByText('No videos match "zzzz-no-such-video".')).toBeVisible();
  });

  test('opening a video plays it and shows its details and comments', async ({ page }) => {
    await openVideoFromSearch(page, SEED_VIDEOS.mountain);

    await expectVideoToPlay(page.getByLabel(`Video player: ${SEED_VIDEOS.mountain}`));
    await expect(page.getByText('e2e-seed').first()).toBeVisible();
    await expect(page.getByText('sunrise over the mountains')).toBeVisible();
    await expect(page.getByRole('list', { name: 'Comments' }).getByText('Beautiful colours!')).toBeVisible();
  });

  test('an unknown video shows the not found page', async ({ page }) => {
    await page.goto('/videos/999999');
    await expect(page.getByRole('heading', { name: 'Video not found' })).toBeVisible();
  });
});
