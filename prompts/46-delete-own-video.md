# Delete a video of your own

**Approved on:** PENDING — proposed in the PR of branch `task/delete-own-video`
**Approved by:** PENDING team review
**Used for:** adding the deletion of a resource by its owner, with everything that depends on it and its files

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It is the
fourth task of a prompt with five tasks; its shared methodology part (develop up to date, one `task/` branch per task,
prompt file before coding, Conventional Commits citing the prompt, run what CI runs once at the end, the reviewer
agent of `.claude/agents`, PR into `develop` without merging it) is already the process of `AGENTS.md`. These tasks
have no Jira ticket, so the branch, the commits and the PR carry no key. Summary in English: "Let the owner delete
their own video with `DELETE /api/videos/{id}` (403 for others, 404, 204), with everything that depends on it. Delete
its files after the commit with `MediaCleanupEvent` (ADR-0003) and evict the cached lists. Delete button for the owner
with its own confirmation dialog, then back to the list. Unit, integration and E2E tests."

```text
### 4. Let the owner delete their own video (Epic 4, upload & management)
No hay ningún endpoint para borrar un vídeo propio.
- DELETE /api/videos/{id}: solo el propietario (si no, el mismo VideoAccessDeniedException que en editar), 404 si no existe, 204 si va bien.
- Borra también todo lo que depende del vídeo (comentarios y respuestas, likes, valoraciones, favoritos, visualizaciones…). Si hace falta cambiar FKs (ON DELETE CASCADE), hazlo con una migración de Flyway.
- Los ficheros (vídeo y miniatura) se borran del MediaStorage DESPUÉS del commit, con MediaCleanupEvent y @TransactionalEventListener, como dice ADR-0003. Si la transacción falla, no se borra ningún fichero.
- Invalida la caché de Redis de los listados de vídeos (CacheConfig), como ya se hace al subir o editar.
- Frontend: botón "Delete" en la página del vídeo (solo el propietario), con un diálogo de confirmación propio (no window.confirm), y después vuelve al listado.
- Tests unitarios/integración (incluido el borrado de dependencias y que los ficheros solo se borran después del commit) y E2E: el propietario borra el vídeo y deja de verse; otro usuario no ve el botón y la API le da 403.
```

## Notes

* The dependent rows are deleted by the service, as when an account is deleted, so no migration was needed.
