import { expect, test, type Page } from "@playwright/test";
import { BACKEND_URL } from "../env";
import { newUser, registerNewUser, userMenu } from "./support";

/** An unsigned JWT for `sub` that expires `seconds` from now (the frontend only reads its "exp" before renewing). */
function fakeToken(sub: string, seconds: number): string {
  const payload = { sub, exp: Math.floor(Date.now() / 1000) + seconds };
  return `e30.${Buffer.from(JSON.stringify(payload)).toString("base64url")}.signature`;
}

/** Opens the app with this session stored (same key and format as src/auth/session.ts in the frontend). */
async function storeSession(page: Page, session: object): Promise<void> {
  await page.addInitScript(
    (value) => localStorage.setItem("protube.session", value),
    JSON.stringify(session),
  );
}

test.describe("Authentication", () => {
  test("a visitor registers, logs out and logs in again", async ({ page }) => {
    const user = newUser();

    await page.goto("/");
    await page.getByRole("button", { name: "Log in", exact: true }).click();
    await expect(page).toHaveURL(/\/login$/);

    // Register
    await page.getByRole("button", { name: "Register", exact: true }).click();
    await expect(
      page.getByRole("heading", { name: "Create account" }),
    ).toBeVisible();
    await page.getByLabel("Username").fill(user.username);
    await page.getByLabel("Email").fill(user.email);
    await page.getByLabel("Password", { exact: true }).fill(user.password);
    await page.getByRole("button", { name: "Register", exact: true }).click();

    await expect(page).toHaveURL(/\/$/);
    await expect(userMenu(page, user.username)).toBeVisible();

    // The session survives a reload
    await page.reload();
    await expect(userMenu(page, user.username)).toBeVisible();

    // Logout
    await userMenu(page, user.username).click();
    await page.getByRole("button", { name: "Logout" }).click();
    await expect(
      page.getByRole("button", { name: "Log in", exact: true }),
    ).toBeVisible();
    await expect(userMenu(page, user.username)).toBeHidden();

    // Login
    await page.getByRole("button", { name: "Log in", exact: true }).click();
    await page.getByLabel("Username or email").fill(user.username);
    await page.getByLabel("Password", { exact: true }).fill(user.password);
    await page.getByRole("button", { name: "Login", exact: true }).click();

    await expect(page).toHaveURL(/\/$/);
    await expect(userMenu(page, user.username)).toBeVisible();
  });

  test("logging out revokes the access and refresh tokens on the server", async ({
    page,
    request,
  }) => {
    const user = newUser();
    await page.goto("/login");
    await page.getByRole("button", { name: "Register", exact: true }).click();
    await page.getByLabel("Username").fill(user.username);
    await page.getByLabel("Email").fill(user.email);
    await page.getByLabel("Password", { exact: true }).fill(user.password);
    await page.getByRole("button", { name: "Register", exact: true }).click();
    await expect(userMenu(page, user.username)).toBeVisible();

    // Copy of the session as a thief or another tab could have kept it
    const session = await page.evaluate(() =>
      JSON.parse(localStorage.getItem("protube.session") ?? "null"),
    );
    const me = () =>
      request.get(`${BACKEND_URL}/api/auth/me`, {
        headers: { Authorization: `Bearer ${session.token}` },
      });
    expect((await me()).status()).toBe(200);

    const logout = page.waitForResponse((response) =>
      response.url().endsWith("/api/auth/logout"),
    );
    await userMenu(page, user.username).click();
    await page.getByRole("button", { name: "Logout" }).click();
    expect((await logout).status()).toBe(204);
    await expect(
      page.getByRole("button", { name: "Log in", exact: true }),
    ).toBeVisible();

    // The old tokens no longer work
    expect((await me()).status()).toBe(401);
    const refresh = await request.post(`${BACKEND_URL}/api/auth/refresh`, {
      data: { refreshToken: session.refreshToken },
    });
    expect(refresh.status()).toBe(401);
  });

  test("the session of a deleted account does not open a new account with the same username", async ({
    page,
    request,
  }) => {
    const user = newUser();
    const created = await request.post(`${BACKEND_URL}/api/auth/register`, {
      data: user,
    });
    expect(created.status()).toBe(201);
    const oldSession = await created.json();

    const deleted = await request.delete(`${BACKEND_URL}/api/account`, {
      headers: { Authorization: `Bearer ${oldSession.token}` },
      data: { password: user.password },
    });
    expect(deleted.ok()).toBeTruthy();
    // Another person registers the same username: same token version as the old tokens, but another account
    const reused = await request.post(`${BACKEND_URL}/api/auth/register`, {
      data: { ...user, email: `new-${user.email}` },
    });
    expect(reused.status()).toBe(201);

    const me = await request.get(`${BACKEND_URL}/api/auth/me`, {
      headers: { Authorization: `Bearer ${oldSession.token}` },
    });
    expect(me.status()).toBe(401);
    const refresh = await request.post(`${BACKEND_URL}/api/auth/refresh`, {
      data: { refreshToken: oldSession.refreshToken },
    });
    expect(refresh.status()).toBe(401);

    // A browser that kept the old session is logged out instead of entering the new account
    await storeSession(page, oldSession);
    await page.goto("/");
    await expect(
      page.getByRole("button", { name: "Log in", exact: true }),
    ).toBeVisible();
    await expect(userMenu(page, user.username)).toBeHidden();
  });

  test("an invalid email and a short password show errors and create no account", async ({
    page,
    request,
  }) => {
    const user = newUser();
    const registerRequests: string[] = [];
    page.on("request", (sent) => {
      if (sent.url().endsWith("/api/auth/register")) registerRequests.push(sent.url());
    });

    await page.goto("/login");
    await page.getByRole("button", { name: "Register", exact: true }).click();
    await page.getByLabel("Username").fill(user.username);
    await page.getByLabel("Email").fill("not-an-email");
    await page.getByLabel("Password", { exact: true }).fill("short");
    await page.getByRole("button", { name: "Register", exact: true }).click();

    await expect(page.getByText("Email is not valid")).toBeVisible();
    await expect(
      page.getByText("Password must be between 8 and 72 characters"),
    ).toBeVisible();
    // Still on the registration form, logged out
    await expect(page).toHaveURL(/\/login$/);
    await expect(
      page.getByRole("heading", { name: "Create account" }),
    ).toBeVisible();
    await expect(userMenu(page, user.username)).toBeHidden();
    expect(registerRequests).toEqual([]);

    // No account was created: those details cannot log in
    const login = await request.post(`${BACKEND_URL}/api/auth/login`, {
      data: { username: user.username, password: "short" },
    });
    expect(login.status()).toBe(401);
  });

  test("the backend also rejects an invalid email and a short password", async ({
    request,
  }) => {
    const user = newUser();

    const registered = await request.post(`${BACKEND_URL}/api/auth/register`, {
      data: { username: user.username, email: "not-an-email", password: "short" },
    });

    expect(registered.status()).toBe(400);
    const body = await registered.json();
    expect(body.fieldErrors).toMatchObject({
      email: "Email is not valid",
      password: "Password must be between 8 and 72 characters",
    });
    const login = await request.post(`${BACKEND_URL}/api/auth/login`, {
      data: { username: user.username, password: "short" },
    });
    expect(login.status()).toBe(401);
  });

  test("a wrong password is rejected", async ({ page }) => {
    await page.goto("/login");
    await page.getByLabel("Username or email").fill("nobody_e2e");
    await page.getByLabel("Password", { exact: true }).fill("wrong-password");
    await page.getByRole("button", { name: "Login", exact: true }).click();

    await expect(page.getByRole("alert")).toHaveText(
      "Invalid username, email or password",
    );
    await expect(page).toHaveURL(/\/login$/);
  });

  for (const [description, typed] of [
    ["the email", (email: string) => email],
    ["the email in upper case", (email: string) => email.toUpperCase()],
  ] as const) {
    test(`a registered user logs in with ${description}`, async ({
      page,
      request,
    }) => {
      const user = await registerNewUser(request);

      await page.goto("/login");
      await page.getByLabel("Username or email").fill(typed(user.email));
      await page.getByLabel("Password", { exact: true }).fill(user.password);
      await page.getByRole("button", { name: "Login", exact: true }).click();

      await expect(page).toHaveURL(/\/$/);
      await expect(userMenu(page, user.username)).toBeVisible();
    });
  }

  test("an email without an account is rejected with the same error", async ({
    page,
  }) => {
    const nobody = newUser("nobody");

    await page.goto("/login");
    await page.getByLabel("Username or email").fill(nobody.email);
    await page.getByLabel("Password", { exact: true }).fill(nobody.password);
    await page.getByRole("button", { name: "Login", exact: true }).click();

    await expect(page.getByRole("alert")).toHaveText(
      "Invalid username, email or password",
    );
    await expect(page).toHaveURL(/\/login$/);
    await expect(
      page.getByRole("heading", { name: "Log in", exact: true }),
    ).toBeVisible();
  });

  test("registering an existing username shows the error of the backend", async ({
    page,
    request,
  }) => {
    const user = await registerNewUser(request);

    await page.goto("/login");
    await page.getByRole("button", { name: "Register", exact: true }).click();
    await page.getByLabel("Username").fill(user.username);
    await page.getByLabel("Email").fill(`other-${user.email}`);
    await page.getByLabel("Password", { exact: true }).fill(user.password);
    await page.getByRole("button", { name: "Register", exact: true }).click();

    await expect(page.getByRole("alert")).toBeVisible();
    await expect(page).toHaveURL(/\/login$/);
  });

  test("registering an email that already has an account is rejected", async ({
    page,
    request,
  }) => {
    const user = await registerNewUser(request);

    await page.goto("/login");
    await page.getByRole("button", { name: "Register", exact: true }).click();
    await page.getByLabel("Username").fill(`${user.username}_2`);
    // Same email with other capital letters: still the same account
    await page.getByLabel("Email").fill(user.email.toUpperCase());
    await page.getByLabel("Password", { exact: true }).fill(user.password);
    await page.getByRole("button", { name: "Register", exact: true }).click();

    await expect(page.getByRole("alert")).toHaveText(
      "Email is already registered",
    );
    await expect(page).toHaveURL(/\/login$/);
  });

  test("an anonymous visitor who wants to upload is sent to the login page", async ({
    page,
  }) => {
    await page.goto("/");
    await page.getByRole("button", { name: "Create" }).click();
    await expect(page).toHaveURL(/\/login$/);
    await expect(page.getByRole("heading", { name: "Log in" })).toBeVisible();
  });

  test("a session whose access token expired is renewed with the refresh token", async ({
    page,
    request,
  }) => {
    const user = newUser();
    const created = await request.post(`${BACKEND_URL}/api/auth/register`, {
      data: user,
    });
    expect(created.status()).toBe(201);
    const session = await created.json();
    // Same session, but its access token expired a minute ago
    const expiredToken = fakeToken(user.username, -60);
    await storeSession(page, { ...session, token: expiredToken });

    const renewal = page.waitForResponse((response) =>
      response.url().endsWith("/api/auth/refresh"),
    );
    await page.goto("/");

    expect((await renewal).status()).toBe(200);
    await expect(userMenu(page, user.username)).toBeVisible();
    // The response arrives before the app saves the new session (a React effect), so wait until the stored token is
    // no longer the expired one (HH-111)
    const storedToken = () =>
      page.evaluate(
        () =>
          JSON.parse(localStorage.getItem("protube.session") ?? "null")
            ?.token as string | undefined,
      );
    await expect
      .poll(storedToken, {
        message: "the renewed token should be stored",
      })
      .not.toBe(expiredToken);
    // The stored session now has a new access token that the backend accepts
    const me = await request.get(`${BACKEND_URL}/api/auth/me`, {
      headers: { Authorization: `Bearer ${await storedToken()}` },
    });
    expect(me.status()).toBe(200);
  });

  test("a session whose refresh token is rejected ends", async ({ page }) => {
    await storeSession(page, {
      token: fakeToken("ghost_e2e", -60),
      refreshToken: fakeToken("ghost_e2e", 3600),
      user: { id: 0, username: "ghost_e2e", email: "ghost@e2e.test" },
    });

    await page.goto("/");

    await expect(
      page.getByRole("button", { name: "Log in", exact: true }),
    ).toBeVisible();
    await expect(userMenu(page, "ghost_e2e")).toBeHidden();
  });
});