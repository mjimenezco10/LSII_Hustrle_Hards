# Clean machine: a non-empty catalog with Docker only

**Approved on:** PENDING — proposed in the PR of branch `task/HH-106-clean-machine-catalog`
**Approved by:** PENDING team review
**Used for:** making the Docker delivery usable on a clean machine without manual setup (NFR-03, Jira HH-106):
versioned sample content, defaults in `compose.yaml` and the startup docs

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Close HH-106 following the project methodology. With `git clone` + `docker compose up` on a new machine the
home page is empty: `compose.yaml` mounts `./videos`, which is ignored by git, and the videoGrabber does not run in
Docker. Propose an option and wait for the OK (preferred: a few small, versioned, license-free sample videos generated
with ffmpeg in the store format, imported when no store of your own is configured; alternative: a `videograbber`
service). No duplicates, no breaking of `ENV_PROTUBE_STORE_DIR`, no mandatory `.env`. Test a clean clone in a temporary
folder and check the home page has videos that play. Update DELIVERY.md and DEVELOPMENT.md."

```text
Vamos a cerrar el ticket HH-106 de Jira en ProTube. Sigue estrictamente la metodología del proyecto.

## Antes de empezar
1. Lee AGENTS.md, CLAUDE.md, README.md, REQUIREMENT.md (NFR-03), DEVELOPMENT.md, DELIVERY.md, compose.yaml, los Dockerfile, prompts/README.md, prompts/TEMPLATE.md, tooling/videoGrabber/README.md y .claude/. Sus reglas mandan sobre este prompt.
2. Hazme un resumen corto de las convenciones y espera mi OK.

## Metodología
- `git checkout develop && git pull`, y crea la rama `task/HH-106-clean-machine-catalog`. Nunca hagas push a develop ni a main.
- Antes de programar, guarda este prompt en `prompts/NN-clean-machine-catalog.md` siguiendo TEMPLATE.md, con el siguiente número libre.
- Commits en Conventional Commits, en inglés, con `(HH-106)` y la línea `AI-assisted: prompts/NN-clean-machine-catalog.md (HH-106)`. Sin atribución a Claude.
- Antes del push, ejecuta lo mismo que el CI: backend `mvn clean verify -Pcoverage`; frontend `npm run build`, `npm run test`, `npm run lint`, `npm run format:check`; e2e `npm run typecheck`, `npm test`. Formatea solo los ficheros tocados.
- Enséñame el resumen del diff y espera mi OK antes del push. Luego prepara el PR hacia develop. Si no hay `gh`, dame el texto para la web. No hagas merge.

## Tarea: catálogo no vacío en una máquina limpia (NFR-03)
Con `git clone` + `docker compose up` en una máquina nueva, la portada sale vacía: `compose.yaml` monta `./videos`, que está en .gitignore, y el videoGrabber no se ejecuta en Docker. NFR-03 pide que sea "usable without manual setup steps".
- Antes de implementar, propónme la opción y espera mi OK:
  - **Preferida:** unos pocos vídeos de muestra pequeños, versionados y sin problemas de licencia (p. ej. generados con ffmpeg, como los de `e2e/fixtures/store`, en el mismo formato .mp4/.webp/.json), que se importen al arrancar cuando no hay un store propio configurado.
  - **Alternativa:** un servicio `videograbber` en compose.yaml (necesita Python e internet al arrancar; más lento y frágil).
- Sin duplicar vídeos si ya existen, y sin romper el caso de quien sí tiene su store en `ENV_PROTUBE_STORE_DIR`.
- Sin .env obligatorio: valores por defecto razonables.
- Prueba un clon limpio en un directorio temporal (`git clone`, `docker compose down -v`, `docker compose up --build`) y comprueba que la portada tiene vídeos y que se reproducen.
- Actualiza DELIVERY.md y DEVELOPMENT.md (en inglés) con el arranque. Si la solución final no usa el videograbber, avísame para cambiar el título del ticket en Jira.

Empieza por "Antes de empezar".
```

Jira acceptance criteria of HH-106 (final audit 05/12 action item):

* git clone + docker compose up without .env shows videos on the home page
* Videos are not duplicated on restart
* DELIVERY.md explains the startup

## Notes

* Option chosen by the author ("OK, adelante"): the preferred one. `samples/videos/` holds six synthetic clips made by
  `tooling/samples/generate_samples.sh` with ffmpeg test sources (no third-party content), VP9 in MP4 like the E2E
  fixtures, and `compose.yaml` mounts it when neither `ENV_PROTUBE_STORE_DIR` nor `PROTUBE_STORE_DIR` is set. The
  videoGrabber service was discarded: Python, yt-dlp and internet on every clean start, and copyrighted videos in the
  delivery.
* No new code for duplicates: `VideoStoreImporter` already skips videos whose store id is in the database and only
  copies missing files to the bucket.
* `.env.example` had `ENV_PROTUBE_STORE_DIR` set to a placeholder path, so copying it unchanged mounted an empty folder;
  it is commented out now.
* The ticket title in Jira mentions the videoGrabber; the solution does not use it, so the title should be updated.
