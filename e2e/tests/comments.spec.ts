import { expect, test } from '@playwright/test';
import { BACKEND_URL } from '../env';
import {
  commentAs,
  loginAsNewUser,
  newUser,
  openVideoFromSearch,
  registerNewUser,
  SEED_VIDEOS,
  uploadVideoAs,
  userMenu,
} from './support';

test.describe('Comment on a video', () => {
  test('a logged-in user comments and the comment is shown first and saved', async ({ page, request }) => {
    const user = await loginAsNewUser(page, request);
    const text = `Great video! (${Date.now()})`;

    await openVideoFromSearch(page, SEED_VIDEOS.city);
    const comments = page.getByRole('list', { name: 'Comments' });

    const commentButton = page.getByRole('button', { name: 'Comment', exact: true });
    await expect(commentButton).toBeDisabled();
    await page.getByLabel('Add a comment').fill(`  ${text}  `);
    await commentButton.click();

    const first = comments.getByRole('listitem').first();
    await expect(first).toContainText(`@${user.username}`);
    await expect(first).toContainText(text);
    await expect(page.getByLabel('Add a comment')).toHaveValue('');

    // It was stored by the backend, not only added to the page. Other tests comment on the same video in parallel,
    // so after the reload it is looked up by its text instead of expected first.
    await page.reload();
    await expect(comments.getByRole('listitem').filter({ hasText: text })).toHaveCount(1);
  });

  test('an anonymous visitor logs in from the video and comes back to comment', async ({ page, request }) => {
    const user = newUser();
    const created = await request.post(`${BACKEND_URL}/api/auth/register`, { data: user });
    expect(created.status()).toBe(201);

    await openVideoFromSearch(page, SEED_VIDEOS.mountain);
    const videoUrl = page.url();
    await expect(page.getByLabel('Add a comment')).toBeHidden();
    await page.getByRole('link', { name: 'Log in to comment' }).click();

    await expect(page).toHaveURL(/\/login$/);
    await page.getByLabel('Username or email').fill(user.username);
    await page.getByLabel('Password', { exact: true }).fill(user.password);
    await page.getByRole('button', { name: 'Login', exact: true }).click();

    await expect(page).toHaveURL(videoUrl);
    await expect(userMenu(page, user.username)).toBeVisible();
    await page.getByLabel('Add a comment').fill('Logged in just to say hi');
    await page.getByRole('button', { name: 'Comment', exact: true }).click();
    await expect(page.getByRole('list', { name: 'Comments' }).getByRole('listitem').first()).toContainText(
      'Logged in just to say hi'
    );
  });
});

test.describe('Reply to and like comments', () => {
  test('a user replies to a comment and the reply is nested under it and saved', async ({ page, request }) => {
    const user = await loginAsNewUser(page, request);
    const text = `Comment to reply (${Date.now()})`;
    const reply = `A reply (${Date.now()})`;

    await openVideoFromSearch(page, SEED_VIDEOS.city);
    await page.getByLabel('Add a comment').fill(text);
    await page.getByRole('button', { name: 'Comment', exact: true }).click();
    await expect(page.getByRole('list', { name: 'Comments' }).getByRole('listitem').first()).toContainText(text);

    await page.getByRole('button', { name: `Reply to @${user.username}` }).click();
    await page.getByLabel('Add a reply').fill(reply);
    await page.getByRole('button', { name: 'Reply', exact: true }).click();

    const replies = page.getByRole('list', { name: `Replies to @${user.username}` });
    await expect(replies.getByRole('listitem')).toHaveCount(1);
    await expect(replies.getByRole('listitem')).toContainText(reply);

    await page.reload();
    await expect(replies.getByRole('listitem')).toContainText(reply);
  });

  test('a user likes a comment and unlikes it, and the count follows', async ({ page, request }) => {
    const user = await loginAsNewUser(page, request);
    const text = `Comment to like (${Date.now()})`;

    await openVideoFromSearch(page, SEED_VIDEOS.mountain);
    await page.getByLabel('Add a comment').fill(text);
    await page.getByRole('button', { name: 'Comment', exact: true }).click();

    const like = (count: string) => page.getByRole('button', { name: `Like comment by @${user.username}, ${count}` });
    await like('0 likes').click();
    await expect(like('1 like')).toHaveAttribute('aria-pressed', 'true');

    // The like is stored by the backend
    await page.reload();
    await expect(like('1 like')).toHaveAttribute('aria-pressed', 'true');

    await like('1 like').click();
    await expect(like('0 likes')).toHaveAttribute('aria-pressed', 'false');
  });

  test('an anonymous visitor is sent to the login page to like a comment', async ({ page, request, browser }) => {
    const author = await loginAsNewUser(page, request);
    const text = `Comment for visitors (${Date.now()})`;
    await openVideoFromSearch(page, SEED_VIDEOS.city);
    await page.getByLabel('Add a comment').fill(text);
    await page.getByRole('button', { name: 'Comment', exact: true }).click();
    await expect(page.getByRole('list', { name: 'Comments' }).getByRole('listitem').first()).toContainText(text);

    const visitor = await browser.newPage();
    await openVideoFromSearch(visitor, SEED_VIDEOS.city);
    await visitor.getByRole('button', { name: `Like comment by @${author.username}, 0 likes` }).click();
    await expect(visitor).toHaveURL(/\/login$/);
    await visitor.close();
  });
});

test.describe('Edit and delete your own comments', () => {
  test('the author edits a comment and deletes it', async ({ page, request }) => {
    const user = await loginAsNewUser(page, request);
    const videoId = await uploadVideoAs(request, user, `E2E own comments ${Date.now()}`);
    await commentAs(request, user, videoId, 'Frist!');
    await page.goto(`/videos/${videoId}`);
    const comments = page.getByRole('list', { name: 'Comments' });

    await comments.getByRole('button', { name: 'Edit your comment' }).click();
    await comments.getByRole('textbox', { name: 'Edit your comment' }).fill('First!');
    await comments.getByRole('button', { name: 'Save' }).click();
    await expect(comments.getByText('First!')).toBeVisible();
    await expect(comments.getByText('(edited)')).toBeVisible();
    // Stored by the backend, not only shown after saving
    await page.reload();
    await expect(comments.getByText('First!')).toBeVisible();
    await expect(comments.getByText('(edited)')).toBeVisible();

    // Cancelling keeps it
    await comments.getByRole('button', { name: 'Delete your comment' }).click();
    await comments.getByRole('button', { name: 'Cancel' }).click();
    await expect(comments.getByText('First!')).toBeVisible();
    await comments.getByRole('button', { name: 'Delete your comment' }).click();
    await comments.getByRole('button', { name: 'Yes, delete' }).click();
    await expect(page.getByText('No comments yet.')).toBeVisible();
    await page.reload();
    await expect(page.getByText('No comments yet.')).toBeVisible();
  });

  test('a deleted comment keeps the replies of others and goes away with the last one', async ({ page, request }) => {
    const user = await loginAsNewUser(page, request);
    const other = await registerNewUser(request, 'other');
    const videoId = await uploadVideoAs(request, user, `E2E deleted comment ${Date.now()}`);
    const commentId = await commentAs(request, user, videoId, 'Is anyone there?');
    const replyId = await commentAs(request, other, videoId, 'Yes, me', commentId);
    await page.goto(`/videos/${videoId}`);

    await page.getByRole('button', { name: 'Delete your comment' }).click();
    await page.getByRole('button', { name: 'Yes, delete' }).click();

    const replies = page.getByRole('list', { name: 'Replies to a deleted comment' });
    const expectDeleted = async () => {
      await expect(page.getByText('[deleted]')).toBeVisible();
      await expect(replies.getByText('Yes, me')).toBeVisible();
      await expect(page.getByText('Is anyone there?')).toBeHidden();
    };
    await expectDeleted();
    await page.reload();
    await expectDeleted();

    const deleted = await request.delete(`${BACKEND_URL}/api/videos/${videoId}/comments/${replyId}`, {
      headers: { Authorization: `Bearer ${other.token}` },
    });
    expect(deleted.status()).toBe(204);
    await page.reload();
    await expect(page.getByText('No comments yet.')).toBeVisible();
  });

  test('another user has no actions on the comment and the API denies them', async ({ page, request }) => {
    const author = await registerNewUser(request, 'author');
    const videoId = await uploadVideoAs(request, author, `E2E other comments ${Date.now()}`);
    const commentId = await commentAs(request, author, videoId, 'Hands off');
    const other = await loginAsNewUser(page, request);

    await page.goto(`/videos/${videoId}`);
    await expect(page.getByRole('button', { name: `Reply to @${author.username}` })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Edit your comment' })).toBeHidden();
    await expect(page.getByRole('button', { name: 'Delete your comment' })).toBeHidden();

    const url = `${BACKEND_URL}/api/videos/${videoId}/comments/${commentId}`;
    const headers = { Authorization: `Bearer ${other.token}` };
    expect((await request.put(url, { headers, data: { text: 'Hacked' } })).status()).toBe(403);
    expect((await request.delete(url, { headers })).status()).toBe(403);
    await page.reload();
    await expect(page.getByText('Hands off')).toBeVisible();
  });
});
