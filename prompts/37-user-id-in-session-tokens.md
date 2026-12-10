# Identify the user by id in the session tokens

**Approved on:** PENDING — proposed in the PR of branch `task/HH-107-user-id-in-tokens`
**Approved by:** PENDING team review
**Used for:** binding the JWT session (access and refresh tokens) to the user id, so a reused username never accepts
the tokens of another account

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It was the
first task of a follow-up prompt of the HH-99 review whose shared methodology part (develop up to date, one `task/`
branch per ticket, prompt file before coding, Conventional Commits citing the prompt, run what CI runs, the reviewer
agent of `.claude/agents`, show the diff before the push, PR into `develop` with a Copilot review and no merge) is
already the process of `AGENTS.md`. Summary in English: "The tokens identify the user by username, so after a rename
or a deletion, an account that takes that username accepts the old tokens of the same version. Put the user id in the
tokens (as the subject or as an extra claim, justified in the PR) and check it in `SessionService` and
`AuthService.refresh`. After a rename or a deletion the old tokens answer 401 even if another account has that
username. Unit and endpoint tests of the reused username case. Update the security paragraph of `DEVELOPMENT.md`."

```text
### 1. HH-107 – Identify the user by id in the session tokens
Los tokens de acceso y de refresco identifican al usuario por username. Si alguien cambia el username o borra la cuenta y otro registra ese username, los tokens antiguos con la misma tokenVersion se aceptan para la cuenta nueva.
- Los tokens llevan el id del usuario (como subject o como claim extra; justifica la elección en el PR) y SessionService / AuthService.refresh lo comprueban.
- Después de un rename o de un borrado, los tokens antiguos se rechazan (401) aunque otra cuenta tenga ese username.
- Tests unitarios y de endpoint del caso de username reutilizado.
- Actualiza el párrafo de seguridad de DEVELOPMENT.md.
```

## Notes

* The id is the subject (`sub`) and the username moves to a `username` claim: the subject of a JWT should be the
  stable identifier of the principal (RFC 7519), and the username can change. The request is still authenticated
  with the username, so controllers and services did not change.
* A token is accepted only if its id, username and version all match one row of `users`: the id rejects the tokens
  of a deleted account whose username was taken again, and the username rejects the tokens issued before a rename.
* Tokens issued before this change have the username as subject and no `username` claim, so they are rejected and
  those users log in again once.
