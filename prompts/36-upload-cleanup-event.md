# Upload: clean up the files with MediaCleanupEvent (ADR-0003)

**Approved on:** PENDING — proposed in the PR of branch `task/HH-104-upload-cleanup-event`
**Approved by:** PENDING team review
**Used for:** moving a service that writes media files to the `MediaCleanupEvent` Observer of ADR-0003, so its files
are deleted when the transaction rolls back (US-06, Jira HH-104)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Close HH-104 following the project methodology, after checking that HH-103 is merged. `VideoUploadService`
deletes its files directly in `catch` blocks, so a failed commit after `saveAndFlush` leaves orphan files. Reuse
`MediaCleanupEvent` / `MediaCleanupListener` (no new event or listener): publish the video and thumbnail keys in
`deleteOnRollback` inside the transaction before saving the files, remove the direct deletions, check that every
exception rolls back, test the rollback and commit cases in the style of the avatar tests, and make ADR-0003 and the
Javadoc match the code."

```text
Vamos a cerrar el ticket HH-104 de Jira en ProTube. Sigue estrictamente la metodología del proyecto.

## Antes de empezar
1. Lee AGENTS.md, CLAUDE.md, README.md, REQUIREMENT.md (US-06), DEVELOPMENT.md, prompts/README.md, prompts/TEMPLATE.md, backend/AGENTS.md, docs/adr/ (sobre todo 0003-observer-media-cleanup.md) y .claude/. Sus reglas mandan sobre este prompt.
2. Comprueba que el PR de HH-103 está mergeado en develop. Si no lo está, para y avísame (las dos tareas tocan VideoUploadService).
3. Hazme un resumen corto de las convenciones y espera mi OK.

## Metodología
- `git checkout develop && git pull`, y crea la rama `task/HH-104-upload-cleanup-event`. Nunca hagas push a develop ni a main.
- Antes de programar, guarda este prompt en `prompts/NN-upload-cleanup-event.md` siguiendo TEMPLATE.md, con el siguiente número libre (compruébalo con `git fetch` y las ramas y PR abiertos).
- Commits en Conventional Commits, en inglés, con `(HH-104)` y la línea `AI-assisted: prompts/NN-upload-cleanup-event.md (HH-104)`. Sin `Co-Authored-By: Claude` ni otra atribución a Claude.
- Código, tests y docs en inglés.
- Antes del push, ejecuta lo mismo que el CI: backend `mvn clean verify -Pcoverage` (Docker arrancado); frontend `npm run build`, `npm run test`, `npm run lint`, `npm run format:check`; e2e `npm run typecheck`, `npm test`. Formatea solo los ficheros tocados.
- Enséñame el resumen del diff y espera mi OK antes del push. Luego prepara el PR hacia develop (título Conventional Commits; descripción con ticket, prompt, qué cambia, tests y cómo probarlo). Si no hay `gh`, dame el texto para la web. No hagas merge.

## Tarea: limpieza de la subida con MediaCleanupEvent (ADR-0003)
Ahora `VideoUploadService.upload` borra los ficheros directamente con `deleteQuietly` en los `catch`. Si el commit fallara después del `saveAndFlush`, quedarían ficheros huérfanos, y además no sigue la regla de AGENTS.md.
- El patrón ya existe: `storage/MediaCleanupEvent` (listas `deleteOnCommit` y `deleteOnRollback`) y `storage/MediaCleanupListener` (`@TransactionalEventListener` AFTER_COMMIT y AFTER_ROLLBACK). `ProfileService` ya lo usa para el avatar. REUTILÍZALO: no crees un evento ni un listener nuevos.
- Dentro de la transacción y antes de guardar los ficheros, publica un `MediaCleanupEvent` con la clave del vídeo y la de la miniatura en `deleteOnRollback`. Así cualquier fallo posterior, también en el commit, los borra. Quita los borrados directos y el `deleteQuietly` privado si deja de usarse.
- Comprueba que el método es `@Transactional` y que todas las excepciones que pueden saltar (incluida `VideoStorageException`) provocan el rollback.
- Tests: si la transacción hace rollback (falla el guardado en la base de datos, o falla el guardado de la miniatura después del vídeo), los ficheros se borran; si va bien, no se toca ninguno. Usa el estilo de los tests que ya hay para el avatar.
- Revisa el ADR-0003 y el Javadoc de la clase: añade la subida como caso de uso si hace falta, para que el ADR coincida con el código.

Empieza por "Antes de empezar".
```

Jira acceptance criteria of HH-104 (final audit 05/12 action item):

* `MediaCleanupEvent` is published and handled with `@TransactionalEventListener`
* Files are removed on rollback and untouched on commit
* Tests cover both cases
* ADR-0003 matches the implementation

## Notes

* The event is published **before** the files are written, so a failure while writing the thumbnail (after the
  video) also deletes the video. Deleting a key that was never written is harmless (`MediaStorage.deleteQuietly`).
* Every exception the method can throw is a `RuntimeException`, so `@Transactional` rolls back without
  `rollbackFor`.
