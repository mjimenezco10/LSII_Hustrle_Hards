# E2E: upload rejected by the backend and pagination of the video list

**Approved on:** PENDING — proposed in the PR of branch `task/HH-105-upload-error-pagination-e2e`
**Approved by:** PENDING team review
**Used for:** adding E2E tests of a server-side error shown in a form and of a paginated list (US-06 and US-04, Jira
HH-105), fixing the UI when the error is not shown where the user needs it

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Close HH-105 following the project methodology, after checking that HH-103 is merged. (1) Add an E2E test
where the video passes the frontend validation (.mp4, video/mp4) but the backend rejects it by its magic bytes: the UI
shows the server error next to the video field, nothing is published and the user stays on the form; fix the UI with
unit tests if needed. (2) Propose how to get a second page in the E2E store (2 videos, page size 12), wait for the
OK, then check that the second page loads without errors and shows different videos. Follow e2e/AGENTS.md."

```text
Vamos a cerrar el ticket HH-105 de Jira en ProTube. Sigue estrictamente la metodología del proyecto.

## Antes de empezar
1. Lee AGENTS.md, CLAUDE.md, README.md, REQUIREMENT.md (US-04 y US-06), DEVELOPMENT.md, prompts/README.md, prompts/TEMPLATE.md, e2e/AGENTS.md, frontend/AGENTS.md y .claude/. Sus reglas mandan sobre este prompt.
2. Comprueba que el PR de HH-103 (magic bytes) está mergeado en develop. Si no lo está, para y avísame.
3. Hazme un resumen corto de las convenciones y espera mi OK.

## Metodología
- `git checkout develop && git pull`, y crea la rama `task/HH-105-upload-error-pagination-e2e`. Nunca hagas push a develop ni a main.
- Antes de programar, guarda este prompt en `prompts/NN-upload-error-pagination-e2e.md` siguiendo TEMPLATE.md, con el siguiente número libre.
- Commits en Conventional Commits, en inglés (p. ej. `test(e2e): ... (HH-105)`), con la línea `AI-assisted: prompts/NN-upload-error-pagination-e2e.md (HH-105)`. Sin atribución a Claude.
- Antes del push, ejecuta lo mismo que el CI: e2e `npm run typecheck` y `npm test` (toda la suite, con 2 workers como en CI); si tocas frontend o backend, también sus checks (`npm run build`, `npm run test`, `npm run lint`, `npm run format:check`; `mvn clean verify -Pcoverage`). Formatea solo los ficheros tocados.
- Enséñame el resumen del diff y espera mi OK antes del push. Luego prepara el PR hacia develop. Si no hay `gh`, dame el texto para la web. No hagas merge.

## Tarea: E2E del error del servidor en la subida (US-06) y de la paginación (US-04)
1. **Subida rechazada por el backend.** El E2E actual solo prueba el rechazo en el frontend. Añade un E2E en el que el fichero pase la validación del frontend (extensión .mp4 y Content-Type video/mp4) pero el BACKEND lo rechace por los magic bytes. Comprueba que la UI muestra el error del servidor junto al campo del vídeo, que no se publica ningún vídeo y que el usuario sigue en el formulario. Si la UI no muestra bien ese error, arréglalo con sus tests unitarios.
2. **Paginación (2º criterio de US-04).** El store de E2E (`e2e/fixtures/store`) solo tiene 2 vídeos y `PAGE_SIZE = 12` (`frontend/src/videos/useVideoList.ts`), así que no hay segunda página. Propónme cómo conseguirla antes de implementarla (p. ej. subir los vídeos necesarios en el setup del test con `uploadVideoAs` de `e2e/tests/support.ts`) y espera mi OK. Después comprueba que se puede pasar a la segunda página, que carga sin errores y que muestra vídeos distintos de los de la primera.
- Sigue e2e/AGENTS.md (selectores accesibles, datos únicos por test, sin esperas fijas).

Empieza por "Antes de empezar".
```

Jira acceptance criteria of HH-105 (final audit 05/12 action item):

* E2E: backend rejects an upload and the UI shows the error
* E2E: small page size produces a second page that loads without errors

## Notes

* Decisions taken with the AI during the task (answer of the author: "OK, adelante con la A"):
  * A fake `.mp4` never reaches the backend from the UI: the browser cannot read it and the page shows "We could not
    read…". The test uses a **real WebM declared as MP4** (`fixtures/upload-sample.webm`, remuxed from
    `upload-sample.mp4` with `ffmpeg -c copy`): Chromium plays it, the backend rejects it by its magic bytes.
  * The upload page did not show the `video` field error from the server next to the file; it now does.
  * Pagination (option A): the test uploads 13 videos through the API whose titles share a word unique to the test,
    and searches that word, so the list is isolated from the other tests running in parallel. The page size of
    production (12) is kept; making it configurable (option B) was discarded because it changes every list of the
    suite.
