# Edit and delete comments

**Approved on:** PENDING — proposed in the PR of branch `task/edit-delete-comments`
**Approved by:** PENDING team review
**Used for:** letting the author of a comment edit or delete it without losing the replies of other users

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It is the
last task of a prompt with five tasks; its shared methodology part (develop up to date, one `task/` branch per task,
prompt file before coding, Conventional Commits citing the prompt, run what CI runs once at the end, the reviewer
agent of `.claude/agents`, PR into `develop` without merging it) is already the process of `AGENTS.md`. These tasks
have no Jira ticket, so the branch, the commits and the PR carry no key. Summary in English: "Let the author of a
comment edit it (same validation as when creating it, with an `edited` mark) and delete it. Propose first what happens
to a comment with replies and wait for my OK. PUT/DELETE on the comment, 403 for others, 404. Edit and Delete actions
only on your own comments, inline editing, own confirmation. Unit, integration and E2E tests."

```text
### 5. Edit and delete comments (Epic 6)
Hoy no se pueden editar ni borrar comentarios.
- Editar: solo el autor, con la misma validación que al crear. Muestra una marca "edited" (si necesitas una columna nueva, p. ej. edited_at, va en una migración).
- Borrar: solo el autor. Antes de implementarlo, propónme qué pasa con un comentario que tiene respuestas (borrado suave que muestra "[deleted]" y conserva las respuestas, o borrado en cascada) y espera mi OK.
- Respeta la estructura de endpoints actual de comentarios (PUT/DELETE sobre el recurso del comentario), 403 si no eres el autor y 404 si no existe.
- Frontend: acciones "Edit" y "Delete" solo en los comentarios propios, edición en línea y confirmación propia para borrar.
- Tests unitarios/integración y E2E: el autor edita y borra; otro usuario no ve las acciones y la API le da 403.
```

The proposal was accepted with "OK a la opción A, con esas reglas" ("OK to option A, with those rules"):

* Only a comment **with replies** becomes "[deleted]"; a comment without replies, or a reply, is really deleted.
* A "[deleted]" comment keeps neither its text nor its author in the database, and its likes are removed.
* When its last reply is deleted, the "[deleted]" comment disappears too.
* It cannot be edited, liked or replied to, and it does not count as a comment in the analytics.
* Deleting an account works as before: its comments go with their replies.

## Notes

* Every change of a comment locks its conversation first, so a reply added at the same time is never lost.
