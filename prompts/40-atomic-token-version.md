# Increment the token version atomically

**Approved on:** PENDING — proposed in the PR of branch `task/HH-108-atomic-token-version`
**Approved by:** PENDING team review
**Used for:** revoking the sessions of a user with an atomic database update instead of a read-modify-write on the
entity, so concurrent revocations never lose an increment

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It was the
second task of the follow-up prompt of the HH-99 review that also produced
[`37-user-id-in-session-tokens.md`](37-user-id-in-session-tokens.md); its shared methodology part (develop up to
date, one `task/` branch per ticket, prompt file before coding, Conventional Commits citing the prompt, run what CI
runs, the reviewer agent of `.claude/agents`, show the diff before the push, PR into `develop` with a Copilot review
and no merge, HH-108 only after the PR of HH-107 is merged) is already the process of `AGENTS.md`. Summary in English:
"`User.revokeTokens()` does `tokenVersion++` on the entity (read-modify-write, no `@Version`). A logout and a password
change at the same time on two devices can both write v+1, and the logout does not revoke the session the password
change just issued. Increment it atomically with an `UPDATE` (`tokenVersion = tokenVersion + 1`) in the repository,
or with optimistic locking; justify the choice in the PR. The password change still returns a session of the new
version (read the version again after the `UPDATE`). If the user is in the Redis cache, evict it. Tests of the
service and of the repository query."

```text
### 2. HH-108 – Increment tokenVersion atomically
User.revokeTokens() hace tokenVersion++ sobre la entidad (read-modify-write, sin @Version). Un logout y un cambio de contraseña simultáneos en dos dispositivos pueden escribir los dos v+1, y el logout no revoca la sesión que acaba de emitir el cambio de contraseña.
- Incremento atómico con un UPDATE (`tokenVersion = tokenVersion + 1`) en el repositorio, o bloqueo optimista. Justifica la elección en el PR.
- El cambio de contraseña sigue devolviendo una sesión con la versión nueva (relee la versión después del UPDATE).
- Si el usuario está en la caché de Redis, invalídala.
- Tests del servicio y de la query del repositorio.
```

## Notes

* An atomic `UPDATE` was chosen over optimistic locking: two revocations never conflict (both must apply, in any
  order), so a `@Version` would only turn one of them into an error to retry. The `UPDATE` locks the row until the
  commit, so the second one waits and increments the value written by the first.
* `tokenVersion` is mapped with `updatable = false`: only that `UPDATE` changes it, so saving the entity (a password,
  email or username change) can never write back an old version over a concurrent increment.
* Users are not cached (Redis only keeps the pages of `GET /api/videos`), so there was no cache to evict.
