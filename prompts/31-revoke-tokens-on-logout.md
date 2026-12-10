# Revoke the session tokens on logout and on a password change

**Approved on:** PENDING — proposed in the PR of branch `task/HH-99-revoke-tokens-on-logout`
**Approved by:** PENDING team review
**Used for:** server-side revocation of the JWT session (access and refresh tokens) of US-02

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It was the
first task of a longer audit prompt whose shared methodology part (develop up to date, one `task/` branch per ticket,
prompt file before coding, small Conventional Commits citing the prompt, tests with Testcontainers PostgreSQL and
Playwright, run what CI runs, show the diff before the push, PR into `develop` with a Copilot review and no merge) is
already the process of `AGENTS.md`. Summary in English: "Add a `tokenVersion` to the user, put it as a claim in the
JWTs and reject old versions (401) in the JWT filter and the refresh endpoint. `POST /api/auth/logout` increments it,
and so does a password change. The frontend calls the endpoint before discarding the token. Evict the user cache if
there is one. Unit tests of the service and the filter, and an E2E test where the old token and the refresh token
answer 401 after the logout. Document it in English."

```text
### 1. HH-99 – Revocar tokens en logout y en cambio de contraseña (US-02)
Ahora el logout es solo en el cliente (SecurityConfig lo desactiva) y los tokens de acceso y de refresco siguen valiendo hasta que caducan. Implementa revocación en el servidor:
- Añade un `tokenVersion` al usuario e inclúyelo como claim en los JWT. El filtro JWT y el endpoint de refresh tienen que rechazar tokens con una versión antigua (401).
- Endpoint `POST /api/auth/logout` que incremente `tokenVersion`. Cambiar la contraseña también lo incrementa.
- El frontend tiene que llamar al endpoint antes de descartar el token.
- Si se cachea el usuario con Redis (CacheConfig), invalida la caché correctamente.
- Tests: unitarios del servicio y del filtro, y E2E donde, después del logout, el token antiguo y el refresh dan 401.
- Documéntalo en inglés, en la sección de seguridad que toque.
```

## Notes

* Users are not cached (Redis only keeps the pages of `GET /api/videos`), so there was no cache to evict. The filter
  reads the current version from the database on every request that carries a token, so a revocation applies at once.
* Logging out ends the sessions of the user on every device, because there is one version per user, not per device.
