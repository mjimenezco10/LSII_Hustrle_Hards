# Fix flaky tests (Jest timeouts and an E2E race on localStorage)

**Approved on:** PENDING — proposed in the PR of branch `task/HH-111-flaky-tests`
**Approved by:** PENDING team review
**Used for:** finding the cause of a flaky test before changing it, and making it wait for the outcome instead of
depending on speed (Jira HH-111)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Close HH-111 following the project methodology. Two Jest tests (UploadPage 'publishes the video…' and
ProfilePage 'edits the description…') time out at 5 s when the machine is loaded, and the E2E test 'a session whose
access token expired is renewed…' reads localStorage before the frontend saved the new token. Explain the cause of
each one first; make the Jest tests wait for the outcome and run faster (a per-test timeout only if still needed, with
a comment); make the E2E test wait with expect.poll until the stored token changes. Do not change the app unless a
real bug causes it. Run each test 10 times in a row, and report other tests with the same pattern as follow-ups."

```text
Vamos a cerrar el ticket HH-111 de Jira en ProTube. Sigue estrictamente la metodología del proyecto.

## Antes de empezar
1. Lee AGENTS.md, CLAUDE.md, README.md, DEVELOPMENT.md, prompts/README.md, prompts/TEMPLATE.md, frontend/AGENTS.md, e2e/AGENTS.md y .claude/. Sus reglas mandan sobre este prompt.
2. Hazme un resumen corto de las convenciones que vas a seguir y espera mi OK.

## Metodología
- `git checkout develop && git pull`, y crea la rama `task/HH-111-flaky-tests`. Nunca hagas push a develop ni a main.
- Antes de programar, guarda este prompt en `prompts/41-flaky-tests.md` siguiendo TEMPLATE.md. Antes comprueba con `git fetch` y las ramas remotas que el 41 sigue libre; si no, usa el siguiente.
- Commits pequeños en Conventional Commits, en inglés y con el ticket, p. ej. `test(frontend): wait for the outcome in the upload and profile tests (HH-111)` y `test(e2e): wait for the renewed token before calling /me (HH-111)`, con la línea `AI-assisted: prompts/41-flaky-tests.md (HH-111)` en el cuerpo. NO añadas `Co-Authored-By: Claude` ni otra atribución a Claude en commits ni PR.
- Código, tests y documentación en inglés.
- Antes del push, ejecuta lo mismo que el CI y que todo pase:
  - frontend: `npm run build`, `npm run test` (umbral 90%), `npm run lint`, `npm run format:check`;
  - e2e: `npm run typecheck`, `npm test`;
  - backend: no debería cambiar; si lo tocas, `mvn clean verify -Pcoverage`.
  En Windows `npm run format` cambia ~90 ficheros solo por los finales de línea: formatea únicamente los ficheros que toques.
- Antes del push, enséñame un resumen del diff y espera mi OK.
- Descripción del PR CORTA: Ticket (clave + una línea), enlace al prompt, What changes (un párrafo), los criterios de aceptación de Jira como checklist `- [x]` y How to test. Sin tablas largas, sin listas completas de tests ni cifras de cobertura. `gh` no está instalado: dame el título y la descripción para crearlo desde la web. No hagas merge.

## Tarea: arreglar los tests inestables del frontend y del E2E
1. Frontend (Jest): en `frontend/src/pages/__tests__/UploadPage.test.tsx` ("publishes the video with all its details and opens its page") y `ProfilePage.test.tsx` ("edits the description, location and website and shows them at once") se supera el timeout de 5 s cuando la máquina va cargada. Ejecutados solos, pasan.
2. E2E: en `e2e/tests/auth.spec.ts`, "a session whose access token expired is renewed with the refresh token" lee localStorage justo después de la respuesta de `/api/auth/refresh`, a veces antes de que el frontend haya guardado el token nuevo, y `/api/auth/me` responde 401.

Criterios de aceptación (de Jira):
- Los tests de Jest esperan el resultado (findBy/waitFor) en lugar de depender de la velocidad, o tienen un timeout justificado.
- El test E2E espera con `expect.poll` a que cambie el token guardado antes de llamar a `/me`.
- Cada test pasa 10 ejecuciones seguidas en local.

Indicaciones:
- Antes de cambiar nada, explícame la causa de cada uno. Mira dónde se va el tiempo en los tests de Jest: muchos `userEvent.type` de textos largos (se puede usar `userEvent.setup({ delay: null })`, `user.paste` o textos más cortos), `getBy` justo después de una acción asíncrona, timers, o mocks que no resuelven. Comprueba si se puede reproducir cargando la máquina (p. ej. `npx jest --maxWorkers=1` frente a todos los workers, o ejecutando la suite completa varias veces).
- Prioriza esperar el resultado (`findBy*`, `waitFor`) y hacer los tests más rápidos. Solo si sigue haciendo falta, sube el timeout de ESE test (tercer argumento de `it`/`test`) con un comentario que lo justifique. Nada de timeouts globales ni `sleep` fijos.
- E2E: antes de llamar a `/me`, guarda el token anterior y espera con `expect.poll(() => <leer el token de localStorage["protube.session"]>).not.toBe(tokenAnterior)`. Sigue e2e/AGENTS.md (sin `waitForTimeout`).
- No cambies el código de la aplicación salvo que encuentres un bug real que cause la inestabilidad. Si es así, explícamelo antes y espera mi OK.
- Verificación (enséñame el resultado):
  - Jest: `npx jest src/pages/__tests__/UploadPage.test.tsx src/pages/__tests__/ProfilePage.test.tsx` 10 veces seguidas, y una vez la suite completa (`npm run test`).
  - E2E: `npx playwright test tests/auth.spec.ts -g "expired is renewed" --repeat-each=10`, y después la suite completa con 2 workers como en CI.
- Si encuentras otros tests con el mismo patrón inestable (p. ej. otro E2E que lee localStorage justo después de una respuesta), dímelo y lo dejamos como seguimiento, sin arreglarlo en este PR.

Empieza por "Antes de empezar".
```

Jira acceptance criteria of HH-111:

* The Jest tests wait for the outcome (findBy/waitFor) instead of depending on speed, or get a justified timeout
* The E2E test waits with expect.poll until the stored token changes before calling /me
* Each test passes 10 runs in a row locally

## Notes

* Causes found before changing anything (approved by the author with "OK, adelante"):
  * E2E: `waitForResponse` resolves when the HTTP response arrives, before `AuthProvider` sets the new session and
    its `useEffect` saves it in localStorage; the user menu is visible from the start (stored session), so it does not
    wait for anything. In dev mode `<StrictMode>` sends `/refresh` twice and the first result is discarded. Not an app
    bug: the backend accepts both refresh calls.
  * Jest: no missing wait; both tests already end with `findBy`. They are slow because of the keystrokes typed with
    `user.type` (about 66 and 50) and the `setTimeout(0)` between keys of the default `userEvent.setup()`: about
    0.7 s and 0.4 s alone, 2.1–2.3 s and 1.3–1.5 s in the full suite with coverage.
* Follow-ups with the same pattern, not fixed here: `auth.spec.ts` reads the session right after registering, and
  `settings.spec.ts` reads it right after "Password changed." is shown; both can run before the `useEffect` that saves
  the session.
