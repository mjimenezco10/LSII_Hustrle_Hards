# Remove the template views (Thymeleaf) of IndexController

**Approved on:** PENDING — proposed in the PR of branch `task/HH-110-remove-template-views`
**Approved by:** PENDING team review
**Used for:** removing leftover code of the project template after checking what still uses it, and checking that
the production jar and the Docker app keep working (Jira HH-110, follow-up of HH-102)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Close HH-110 following the project methodology. `templates/logout.html` and `templates/index.html` are
leftovers of the template; `IndexController` still has a `POST /logout` that returns the "logout" view, and
`spring.thymeleaf.prefix=classpath:/static/` makes the "index" view the built frontend of the prod jar. First explain
how the frontend reaches `static/`, whether anything else uses Thymeleaf and whether anyone calls `POST /logout`. If
Thymeleaf is not needed, propose removing it (`home()` returns `forward:/index.html`) and wait for the OK. Check the
routes of `home()` against `App.tsx`, replace `IndexControllerTest` with a MockMvc test, and check the prod jar and
`docker compose up --build` by hand."

```text
Vamos a cerrar el ticket HH-110 de Jira en ProTube. Sigue estrictamente la metodología del proyecto.

## Antes de empezar
1. Lee AGENTS.md, CLAUDE.md, README.md, REQUIREMENT.md, DEVELOPMENT.md, DELIVERY.md, prompts/README.md, prompts/TEMPLATE.md, backend/AGENTS.md, e2e/AGENTS.md y .claude/. Sus reglas mandan sobre este prompt.
2. Hazme un resumen corto de las convenciones que vas a seguir y espera mi OK.

## Metodología
- `git checkout develop && git pull`, y crea la rama `task/HH-110-remove-template-views`. Nunca hagas push a develop ni a main.
- Antes de programar, guarda este prompt en `prompts/40-remove-template-views.md` siguiendo TEMPLATE.md. Antes comprueba con `git fetch` y las ramas remotas que el 40 sigue libre; si no, usa el siguiente.
- Commits pequeños en Conventional Commits, en inglés y con el ticket, p. ej. `chore(backend): remove the template views and the old logout view (HH-110)`, con la línea `AI-assisted: prompts/40-remove-template-views.md (HH-110)` en el cuerpo. NO añadas `Co-Authored-By: Claude` ni otra atribución a Claude en commits ni PR.
- Código, tests y documentación en inglés.
- Antes del push, ejecuta lo mismo que el CI y que todo pase:
  - backend: `mvn clean verify -Pcoverage` (umbral 90%; Docker arrancado por Testcontainers);
  - frontend: `npm run build`, `npm run test`, `npm run lint`, `npm run format:check`;
  - e2e: `npm run typecheck`, `npm test`.
  En Windows `npm run format` cambia ~90 ficheros solo por los finales de línea: formatea únicamente los ficheros que toques.
- Antes del push, enséñame un resumen del diff y espera mi OK.
- Descripción del PR CORTA: Ticket (clave + una línea), enlace al prompt, What changes (un párrafo), los criterios de aceptación de Jira como checklist `- [x]` y How to test. Sin tablas largas, sin listas completas de tests ni cifras de cobertura. `gh` no está instalado: dame el título y la descripción para crearlo desde la web. No hagas merge.

## Tarea: quitar las vistas de la plantilla que todavía usa IndexController
Seguimiento de HH-102. `backend/src/main/resources/templates/logout.html` ("hello workd") y `templates/index.html` ("Hello world") son restos de la plantilla. `IndexController` todavía tiene un `POST /logout` que devuelve la vista "logout", y `spring.thymeleaf.prefix=classpath:/static/` (application.properties) hace que la vista "index" sea el `index.html` del frontend compilado que va dentro del jar de producción.

Criterios de aceptación (de Jira):
- Comprobar qué tiene que mantener IndexController para servir el frontend en el jar de producción.
- Quitar las vistas que no se usan, el mapping `POST /logout` (el logout real es `POST /api/auth/logout`, HH-99) y Thymeleaf si ya no hace falta.
- El jar de producción y la app de Docker siguen sirviendo el frontend; tests actualizados.

Indicaciones:
- Primero investiga y explícame, antes de cambiar nada:
  - cómo llega el frontend compilado a `static/` del jar (pom.xml, Dockerfile, scripts);
  - si algo más usa Thymeleaf (`grep` de `ModelAndView`, `th:`, `templates/`, `spring.thymeleaf`);
  - si alguien llama a `POST /logout` (frontend, e2e, SecurityConfig).
- Si Thymeleaf no se usa para nada más: quita `spring-boot-starter-thymeleaf` del pom.xml, `spring.thymeleaf.prefix` y la carpeta `templates/`, y haz que `home()` devuelva `"forward:/index.html"` (sin Thymeleaf no hay view resolver para "index"). Propónmelo antes de hacerlo y espera mi OK.
- Comprueba que la lista de rutas de `home()` coincide con las rutas de `frontend/src/App.tsx` (perfil, búsqueda, etc.). Si falta alguna, añádela y menciónalo en el PR.
- Comprueba también que con la configuración de seguridad un `POST /logout` ya no devuelve una página (que dé 404 o 405).
- Tests: sustituye `IndexControllerTest` por un test con MockMvc (`@WebMvcTest` o el estilo de los otros tests de controller) que compruebe que las rutas de la SPA hacen forward a `/index.html` y que `POST /logout` ya no existe.
- Verificación manual de producción: compila el jar como diga DEVELOPMENT.md, arráncalo y comprueba que `/`, `/login` y `/videos/1` (recargando la página) cargan el frontend. Comprueba también que con `docker compose up --build` la app sigue funcionando en http://localhost:8080. Dime qué has probado y con qué resultado.
- Si DEVELOPMENT.md o DELIVERY.md mencionan Thymeleaf o las vistas, actualízalos.

Empieza por "Antes de empezar".
```

Jira acceptance criteria of HH-110:

* Check what IndexController must keep to serve the frontend in the prod jar
* Remove the unused views, the POST /logout mapping (the real logout is POST /api/auth/logout, HH-99) and Thymeleaf if
  it is no longer needed
* The prod jar and the Docker app still serve the frontend; tests updated

## Notes

* Findings before changing anything (approved by the author with "OK, adelante"): only the Maven `prod` profile copies
  `frontend/dist` into `static/` of the jar; the Docker backend image is built without it and nginx serves the SPA, so
  `IndexController` is not used in Docker. Nothing else uses Thymeleaf and nobody calls `POST /logout` (Spring's
  logout is disabled in `SecurityConfig`). The route `/profile/{name}` of `App.tsx` was missing in `home()`.
* Without Thymeleaf, `forward:/index.html` is resolved by Spring MVC's default `InternalResourceViewResolver`, also
  with the `@EnableWebMvc` of `MvcConfig`.
