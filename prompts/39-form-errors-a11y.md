# Form errors linked to their fields (a11y)

**Approved on:** PENDING — proposed in the PR of branch `task/HH-109-form-errors-a11y`
**Approved by:** PENDING team review
**Used for:** making the validation errors of a form accessible (`aria-invalid` and `aria-describedby` to the error
and hint texts), with unit tests of the accessible description and an axe E2E check of the form with errors (Jira
HH-109, login and register forms of US-01 / US-02)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Close HH-109 following the project methodology. The inputs of `LoginPage.tsx` show their error text but do
not set `aria-invalid` or `aria-describedby`, so screen readers do not announce which field is wrong. Follow the
pattern of `AccountSettings.tsx` and `VideoMetadataFields.tsx`: a stable id per message, referenced only while there
is an error, plus the hint text when there is one; cover browser and backend errors in login and register mode. Unit
tests with `toBeInvalid()` and `toHaveAccessibleDescription()`, and an E2E axe check of the register form with errors
in both themes. Do not change texts or looks."

```text
Vamos a cerrar el ticket HH-109 de Jira en ProTube. Sigue estrictamente la metodología del proyecto.

## Antes de empezar
1. Lee AGENTS.md, CLAUDE.md, README.md, REQUIREMENT.md (US-01, US-02 y el NFR de accesibilidad), DEVELOPMENT.md, prompts/README.md, prompts/TEMPLATE.md, frontend/AGENTS.md, e2e/AGENTS.md y .claude/. Sus reglas mandan sobre este prompt.
2. Hazme un resumen corto de las convenciones que vas a seguir y espera mi OK.

## Metodología
- `git checkout develop && git pull`, y crea la rama `task/HH-109-form-errors-a11y`. Nunca hagas push a develop ni a main.
- Antes de programar, guarda este prompt en `prompts/39-form-errors-a11y.md` siguiendo TEMPLATE.md. Antes comprueba con `git fetch` y las ramas remotas que el 39 sigue libre; si no, usa el siguiente.
- Commits pequeños en Conventional Commits, en inglés y con el ticket, p. ej. `fix(a11y): link the login and register errors to their fields (HH-109)`, con la línea `AI-assisted: prompts/39-form-errors-a11y.md (HH-109)` en el cuerpo. NO añadas `Co-Authored-By: Claude` ni otra atribución a Claude en commits ni PR.
- Código, tests y documentación en inglés.
- Antes del push, ejecuta lo mismo que el CI y que todo pase:
  - frontend: `npm run build`, `npm run test` (umbral 90%), `npm run lint`, `npm run format:check`;
  - e2e: `npm run typecheck`, `npm test`;
  - backend: no debería cambiar; si lo tocas, `mvn clean verify -Pcoverage`.
  En Windows `npm run format` cambia ~90 ficheros solo por los finales de línea: formatea únicamente los ficheros que toques.
- Antes del push, enséñame un resumen del diff y espera mi OK.
- Descripción del PR CORTA: Ticket (clave + una línea), enlace al prompt, What changes (un párrafo), los criterios de aceptación de Jira como checklist `- [x]` y How to test. Sin tablas largas, sin listas completas de tests ni cifras de cobertura. `gh` no está instalado: dame el título y la descripción para crearlo desde la web. No hagas merge.

## Tarea: enlazar los errores de validación del login/registro con sus campos (a11y)
Lo encontró Joan haciendo HH-101. Los inputs de `frontend/src/components/LoginPage.tsx` muestran el texto de error debajo, pero no ponen `aria-invalid` ni `aria-describedby`, así que un lector de pantalla no anuncia qué campo está mal.

Criterios de aceptación (de Jira):
- Los inputs con error tienen `aria-invalid="true"` y `aria-describedby` apuntando a su mensaje (username, email, password).
- Los tests del frontend comprueban la descripción accesible; el spec E2E de accesibilidad cubre el formulario con errores (temas claro y oscuro).

Indicaciones:
- Sigue el patrón que ya usa el proyecto en `AccountSettings.tsx` y `VideoMetadataFields.tsx` para que sea coherente.
- Cada mensaje de error tiene un `id` único y estable (`useId` o derivado del campo) y el input solo lo referencia mientras hay error. Sin error: sin `aria-invalid` (o `false`) y sin `aria-describedby` colgando.
- Cubre los errores del navegador y los que devuelve el backend (p. ej. usuario o email ya existentes en el registro), en el modo login y en el modo registro.
- Si cerca de los campos hay texto de ayuda (p. ej. la política de la contraseña), que `aria-describedby` incluya ese id también.
- Tests unitarios en `LoginPage.test.tsx` con Testing Library: `toBeInvalid()` y `toHaveAccessibleDescription(...)` para cada campo con error, y que al corregirlo desaparecen.
- E2E en `e2e/tests/accessibility.spec.ts`: envía el formulario de registro con errores y pasa axe en tema claro y oscuro, igual que los demás casos del spec. Puedes comprobar también el `aria-invalid` con `toHaveAttribute`.
- No cambies los textos ni el aspecto visual del formulario.

Empieza por "Antes de empezar".
```

Jira acceptance criteria of HH-109 (found while doing HH-101):

* Inputs with an error have `aria-invalid=true` and `aria-describedby` pointing to their message (username, email,
  password)
* Frontend tests check the accessible description; the E2E accessibility spec covers the form with errors (light and
  dark themes)

## Notes

* The password hint of the register form is only shown while the password has no error, so `aria-describedby` points
  to the hint without an error and to the error message with one: it never references an id that is not rendered.
