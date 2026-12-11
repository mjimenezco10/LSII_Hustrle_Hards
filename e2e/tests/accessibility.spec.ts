import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Locator, type Page } from '@playwright/test';
import {
  commentAs,
  findInVideoGrid,
  loginAsNewUser,
  publishVideoTheServerRejects,
  rateVideoAsNewUser,
  registerNewUser,
  SEED_VIDEOS,
  uploadVideoAs,
  userMenu,
  VIDEO_CONTENT_ERROR,
} from './support';

// WCAG 2.1 level A and AA, the level the design system asks for (docs/DESIGN_SYSTEM.md)
const WCAG_TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];
const THEMES = ['light', 'dark'] as const;

/**
 * Runs axe on the current page once `ready` is visible. A failure lists every violation with its rule, the elements
 * and why they fail (e.g. the contrast ratio found). Soft, so one run reports the problems of every page.
 */
async function expectNoViolations(page: Page, ready: Locator): Promise<void> {
  await expect(ready).toBeVisible();
  const { violations } = await new AxeBuilder({ page }).withTags(WCAG_TAGS).analyze();
  const report = violations.map((violation) => {
    const nodes = violation.nodes.map((node) => {
      const why = node.failureSummary?.replace(/\s+/g, ' ') ?? '';
      return `    ${node.target.join(' ')}: ${why}`;
    });
    return [`${violation.id} (${violation.impact}): ${violation.help}`, ...nodes].join('\n');
  });
  expect.soft(report, `accessibility violations on ${page.url()}`).toEqual([]);
}

for (const theme of THEMES) {
  test.describe(`Accessibility (${theme} theme)`, () => {
    // No transitions or hover previews running while axe reads the colours
    test.use({ reducedMotion: 'reduce' });

    test.beforeEach(async ({ page }) => {
      // Same key as src/theme/themePreference.ts in the frontend
      await page.addInitScript((value) => localStorage.setItem('protube.theme', value), theme);
    });

    test('the pages a visitor sees have no WCAG 2.1 AA violations', async ({ page }) => {
      await page.goto('/');
      await expectNoViolations(page, await findInVideoGrid(page, SEED_VIDEOS.mountain));

      await page.goto(`/?q=${encodeURIComponent(SEED_VIDEOS.city)}`);
      await expectNoViolations(page, page.getByRole('list', { name: `Results for "${SEED_VIDEOS.city}"` }));

      await page.getByRole('link', { name: SEED_VIDEOS.city }).first().click();
      await expectNoViolations(page, page.getByRole('heading', { level: 1, name: SEED_VIDEOS.city }));

      await page.goto('/login');
      await expectNoViolations(page, page.getByRole('heading', { name: 'Log in' }).first());

      await page.getByRole('button', { name: 'Register', exact: true }).click();
      await expectNoViolations(page, page.getByRole('heading', { name: 'Create account' }));

      // HH-109: the register form with an error on every field, each one linked to its input
      await page.getByRole('button', { name: 'Register', exact: true }).click();
      for (const [label, error] of [
        ['Username', 'Username is required'],
        ['Email', 'Email is required'],
        ['Password', 'Password is required'],
      ]) {
        const input = page.getByLabel(label, { exact: true });
        await expect(input).toHaveAttribute('aria-invalid', 'true');
        await expect(input).toHaveAccessibleDescription(error);
      }
      await expectNoViolations(page, page.getByText('Password is required'));
    });

    test('the pages of a logged-in user have no WCAG 2.1 AA violations', async ({ page, request }) => {
      const user = await loginAsNewUser(page, request);
      const author = await registerNewUser(request, 'a11y');
      const title = `A11y video ${Date.now()}`;
      const id = await uploadVideoAs(request, author, title);

      await page.goto(`/videos/${id}`);
      await expectNoViolations(page, page.getByRole('heading', { level: 1, name: title }));

      await page.goto('/upload');
      await expectNoViolations(page, page.getByRole('heading', { level: 1 }));

      // US-06: the upload form with an error of the server next to the video file
      await publishVideoTheServerRejects(page, `A11y rejected ${Date.now()}`);
      await expectNoViolations(page, page.getByText(VIDEO_CONTENT_ERROR).first());

      await page.goto('/settings');
      await expectNoViolations(page, page.getByRole('heading', { level: 1 }));

      await page.goto('/favourites');
      await expectNoViolations(page, page.getByRole('heading', { level: 1 }));

      await page.goto('/subscriptions');
      await expectNoViolations(page, page.getByRole('heading', { level: 1 }));

      await page.goto('/analytics');
      await expectNoViolations(page, page.getByRole('heading', { level: 1 }));

      // US-03: public profile of another user, then your own with the edit form open
      await page.goto(`/profile/${author.username}`);
      await expectNoViolations(page, page.getByRole('heading', { level: 1, name: author.username }));

      await page.goto(`/profile/${user.username}`);
      await page.getByRole('button', { name: 'Edit profile' }).click();
      await expectNoViolations(page, page.getByRole('heading', { name: 'Edit your profile' }));
    });

    test('editing and deleting a comment has no WCAG 2.1 AA violations', async ({ page, request }) => {
      const user = await loginAsNewUser(page, request);
      const other = await registerNewUser(request, 'a11y');
      const id = await uploadVideoAs(request, user, `A11y comments ${Date.now()}`);
      const commentId = await commentAs(request, user, id, 'Comment with a reply');
      await commentAs(request, other, id, 'The reply', commentId);
      await page.goto(`/videos/${id}`);

      await page.getByRole('button', { name: 'Edit your comment' }).click();
      await page.route(`**/comments/${commentId}`, (route) => route.abort());
      await page.getByRole('textbox', { name: 'Edit your comment' }).fill('Edited');
      await page.getByRole('button', { name: 'Save', exact: true }).click();
      await expectNoViolations(page, page.getByRole('alert'));
      await page.unroute(`**/comments/${commentId}`);
      await page.getByRole('button', { name: 'Save', exact: true }).click();
      await expect(page.getByText('(edited)')).toBeVisible();

      await page.getByRole('button', { name: 'Delete your comment' }).click();
      await expectNoViolations(page, page.getByRole('button', { name: 'Yes, delete' }));
      await page.getByRole('button', { name: 'Yes, delete' }).click();
      await expectNoViolations(page, page.getByText('[deleted]'));
    });

    test('the dialog to delete a video has no WCAG 2.1 AA violations', async ({ page, request }) => {
      const user = await loginAsNewUser(page, request);
      // The owner of a video, asked to confirm before deleting it
      const ownId = await uploadVideoAs(request, user, `A11y own video ${Date.now()}`);
      await page.goto(`/videos/${ownId}`);
      await page.getByRole('button', { name: 'Delete', exact: true }).click();
      const dialog = page.getByRole('dialog', { name: 'Delete this video?' });
      await expectNoViolations(page, dialog);
      // ...and told why it could not be deleted
      await page.route(`**/api/videos/${ownId}`, (route) =>
        route.request().method() === 'DELETE' ? route.abort() : route.fallback()
      );
      await dialog.getByRole('button', { name: 'Delete video' }).click();
      await expectNoViolations(page, dialog.getByRole('alert'));
    });

    test('the phone layout has no WCAG 2.1 AA violations', async ({ page, request }) => {
      // HH-91: logo-only navbar, wrapped settings sections and the analytics table shown as blocks
      await page.setViewportSize({ width: 360, height: 740 });
      const user = await loginAsNewUser(page, request);
      const title = `A11y phone video ${Date.now()}`;
      const id = await uploadVideoAs(request, user, title);
      await rateVideoAsNewUser(request, id, 4);

      await page.goto('/');
      await userMenu(page, user.username).click();
      await expectNoViolations(page, page.getByRole('button', { name: 'Logout' }));

      await page.goto(`/videos/${id}`);
      await expectNoViolations(page, page.getByRole('heading', { level: 1, name: title }));

      await page.goto('/settings');
      await expectNoViolations(page, page.getByRole('heading', { level: 1 }));

      await page.goto('/analytics');
      await expectNoViolations(page, page.getByRole('link', { name: title }));
    });
  });
}
