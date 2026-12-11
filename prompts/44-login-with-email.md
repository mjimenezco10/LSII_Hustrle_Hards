# Log in with the email or the username

**Approved on:** PENDING — proposed in the PR of branch `task/login-with-email`
**Approved by:** PENDING team review
**Used for:** accepting the email as well as the username in the login form and endpoint (US-02)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It is the
second task of a prompt with five tasks; its shared methodology part (develop up to date, one `task/` branch per task,
prompt file before coding, Conventional Commits citing the prompt, run what CI runs once at the end, the reviewer
agent of `.claude/agents`, PR into `develop` without merging it) is already the process of `AGENTS.md`. These tasks
have no Jira ticket, so the branch, the commits and the PR carry no key. Summary in English: "The login only accepts
the username, but US-01 talks about an account with an email and password. Accept the username or the email in the same
field, ignoring the case of the email. Keep the API compatible with the current frontend and with the Google login. The
label becomes 'Username or email' (en/es/ca). Same error message for wrong credentials in both cases. Unit, endpoint
and E2E tests: login with the email (also in upper case), unknown email rejected."

```text
### 2. Allow login with email as well as username (US-02)
Hoy el login solo acepta el username, pero US-01 habla de "an account with an email and password".
- El login acepta username O email en el mismo campo. El email no distingue mayúsculas (igual que en el registro).
- Mantén la API compatible con el frontend actual y con el login de Google. Si cambias el nombre del campo de la petición, justifícalo en el PR.
- Frontend: la etiqueta pasa a "Username or email" (en/es/ca).
- Mismo mensaje de error para credenciales incorrectas, sea username o email (no revelar qué cuentas existen).
- Tests unitarios y de endpoint, y E2E: login con email (también en mayúsculas) y email desconocido rechazado.
```

## Notes

* The field of the request is still called `username`, so no client has to change.
* A text with an `@` is looked up as an email and any other as a username: usernames cannot contain `@`
  (`RegisterRequest`), so one text never matches two accounts.
