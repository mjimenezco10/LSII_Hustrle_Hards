# ADRs for the Chain of Responsibility and Proxy patterns

**Approved on:** PENDING — proposed in the PR of branch `task/HH-117-adr-chain-proxy`
**Approved by:** PENDING team review
**Used for:** writing an ADR for a design pattern that is already in the code, checked against the real classes and
tests, plus the test that proves a behaviour the ADR describes when it is missing (Jira HH-117)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Close HH-117 following the project methodology: two new ADRs in the style of the existing ones. ADR 0004:
Chain of Responsibility, the JwtAuthenticationFilter in the Spring Security filter chain. ADR 0005: Proxy, Spring Cache
(@Cacheable / @CacheEvict) on the video pages, with Redis or no cache. Both must describe the current code of develop
(real classes and tests); list them in docs/adr/README.md and update the docs that count the ADRs. Documentation only;
propose a test before adding it if a described behaviour is not tested."

```text
Vamos a cerrar el ticket HH-117 de Jira en ProTube: dos ADR nuevos. Sigue estrictamente la metodología del proyecto.

## Antes de empezar
1. Lee AGENTS.md, CLAUDE.md, README.md, DEVELOPMENT.md, prompts/README.md, prompts/TEMPLATE.md, backend/AGENTS.md, docs/adr/README.md y los tres ADR existentes (0001, 0002, 0003) para copiar su estilo, y .claude/. Sus reglas mandan sobre este prompt.
2. Hazme un resumen corto de las convenciones que vas a seguir y espera mi OK.

## Metodología
- `git checkout develop && git pull`, y crea la rama `task/HH-117-adr-chain-proxy`. Nunca hagas push a develop ni a main.
- Antes de escribir los ADR, guarda este prompt en `prompts/NN-adr-chain-proxy.md` siguiendo TEMPLATE.md. NN = siguiente número libre: mira develop actualizado y las ramas remotas (`git fetch`). El 42 está reservado para HH-116; si nadie más lo ha cogido, será el 43. No repitas número.
- Commits pequeños en Conventional Commits, en inglés y con el ticket, p. ej. `docs(adr): chain of responsibility in the JWT filter (HH-117)` y `docs(adr): proxy in the cache of the video pages (HH-117)`, con la línea `AI-assisted: prompts/NN-adr-chain-proxy.md (HH-117)` en el cuerpo. NO añadas `Co-Authored-By: Claude` ni otra atribución a Claude en commits ni PR.
- Todo en inglés.
- Es un cambio solo de documentación: no cambies código de producción. Si al escribir un ADR ves que hace falta un test que demuestre el comportamiento descrito y no existe, propónmelo antes de añadirlo. Si tocas código o tests, ejecuta lo mismo que el CI (`mvn clean verify -Pcoverage`, etc.). Si no, basta con comprobar que los enlaces de los Markdown funcionan.
- Antes del push, enséñame un resumen del diff y espera mi OK.
- Descripción del PR CORTA: Ticket (clave + una línea), enlace al prompt, What changes (un párrafo), los criterios de aceptación de Jira como checklist `- [x]` y How to test (cómo revisarlo). Sin tablas largas. `gh` no está instalado: dame el título y la descripción para crearlo desde la web. No hagas merge.

## Tarea: dos ADR nuevos para los patrones que ya usamos
La auditoría final dice que AGENTS.md pide un ADR por patrón y que solo hay 3 (Strategy, static factory, Observer). Faltan dos patrones que ya están en el código y que pueden salir en el examen.

Criterios de aceptación (de Jira):
- ADR 0004: Chain of Responsibility, JwtAuthenticationFilter en la cadena de filtros de Spring Security (contexto, decisión, alternativas, consecuencias, tests).
- ADR 0005: Proxy, Spring Cache (@Cacheable / @CacheEvict) en las páginas de vídeos, con Redis o sin caché.
- Los dos describen el código actual de develop (clases y tests reales) y siguen la plantilla de los ADR.
- docs/adr/README.md los lista, y DELIVERY.md / DEVELOPMENT.md se actualizan si cuentan los ADR.

### ADR 0004 — Chain of Responsibility: el filtro JWT en la cadena de Spring Security
- Dónde: `configuration/JwtAuthenticationFilter` (extiende `OncePerRequestFilter`), registrado en `configuration/SecurityConfig` con `addFilterBefore(new JwtAuthenticationFilter(sessionService), UsernamePasswordAuthenticationFilter.class)`; `services/SessionService` valida la versión del token (HH-99, HH-107, HH-108).
- Explica cómo encaja con el patrón: cada filtro de la `SecurityFilterChain` hace su parte y llama a `filterChain.doFilter` para pasar la petición al siguiente. El nuestro lee el `Authorization: Bearer`, valida el token y su `tokenVersion`, y si es válido rellena el `SecurityContext`. Si no hay token o es inválido NO corta la cadena: la petición sigue como visitante, y la autorización de las rutas (`authorizeHttpRequests`) decide después si responde 401. Compruébalo leyendo el código y describe exactamente lo que hace.
- Context: API stateless con JWT (sesión de servidor y form login desactivados; el logout de Spring también, `SecurityConfig`).
- Alternativas: validar el token en cada controller o con un interceptor de Spring MVC; un `AuthenticationProvider` con `BearerTokenAuthenticationFilter` de Spring OAuth2 Resource Server. Explica por qué se descartaron.
- Consecuencias: una sola validación para todas las rutas, rutas públicas que funcionan con o sin token, el orden del filtro importa, una consulta por petición para la versión del token.
- Tests: cita los que ya lo cubren (`JwtAuthenticationFilterTest`, `AuthControllerTest`...). Verifica los nombres reales.

### ADR 0005 — Proxy: la caché de las páginas de vídeos con Spring Cache
- Dónde: `configuration/CacheConfig`, `@Cacheable(cacheNames = VIDEO_PAGES_CACHE, ...)` en `VideoService` y los `@CacheEvict(..., allEntries = true)` en `VideoService`, `VideoUploadService`, `AccountService` y `AccountDeletionService` (verifica la lista real con grep). Redis con `ENV_PROTUBE_CACHE=redis`, sin caché con `none` (HH-77).
- Explica cómo encaja con el patrón: Spring envuelve el bean `VideoService` en un proxy (AOP) que intercepta la llamada, devuelve la página cacheada si la clave existe (`page:size:q`) y solo llama al método real si no existe. El servicio no sabe que hay caché. Menciona la consecuencia típica del proxy: una llamada interna (`this.metodo()`) dentro de la misma clase no pasa por el proxy y no se cachea.
- Context: el listado y la búsqueda son las peticiones más frecuentes; NFR de rendimiento si existe en REQUIREMENT.md.
- Alternativas: caché manual dentro del servicio (código de caché mezclado con la lógica), caché HTTP (`Cache-Control`/ETag) o caché en el frontend. Explica por qué se descartaron.
- Consecuencias: invalidación con `allEntries` en cada cambio que afecte a lo que muestra una página (regla de AGENTS.md), TTL configurable, datos potencialmente viejos hasta la invalidación, y que la caché se puede desactivar sin tocar el código (patrón Strategy de Spring con `CacheManager`, si aplica).
- Tests: cita los que lo cubren (`CacheConfigTest`, `VideoPagesCacheTest`...). Verifica los nombres reales.

### Además
- Añade las dos filas a la tabla de `docs/adr/README.md` (ADR, patrón, dónde).
- Si DELIVERY.md o DEVELOPMENT.md enumeran los patrones o los ADR, actualízalos (p. ej. "3 ADR" → "5 ADR").
- Cada ADR debe ser breve (como los existentes) y todo lo que diga debe coincidir con el código actual de develop: cita clases y métodos reales, no inventes nada.

Empieza por "Antes de empezar".
```

Jira acceptance criteria of HH-117:

* ADR 0004: Chain of Responsibility, JwtAuthenticationFilter in the Spring Security filter chain (context, decision,
  alternatives, consequences, tests)
* ADR 0005: Proxy, Spring Cache (@Cacheable / @CacheEvict) on the video pages, with Redis or no cache
* Both describe the current code of develop (real classes and tests) and follow the ADR template
* docs/adr/README.md lists them, and DELIVERY.md / DEVELOPMENT.md are updated if they count the ADRs

## Notes

* Decisions of the author during the task ("OK, añade el test y actualiza AGENTS.md"): add an integration test that a
  public route still answers with an invalid token (the ADR says so and only the unit test covered it), and update the
  list of patterns in AGENTS.md as well as DELIVERY.md. REQUIREMENT.md has no performance NFR, so ADR 0005 does not
  cite one.
