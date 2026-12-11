# Upload: check the real content of the video (magic bytes)

**Approved on:** PENDING — proposed in the PR of branch `task/HH-103-upload-magic-bytes`
**Approved by:** PENDING team review
**Used for:** validating the content of an uploaded file by its magic bytes, not only by the declared Content-Type
(US-06, Jira HH-103)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Close HH-103 following the project methodology. Besides the Content-Type, check the magic bytes of the
uploaded video reading only its header (MP4: `ftyp` at bytes 4–8; WebM: EBML `1A 45 DF A3`), before anything is
saved to `MediaStorage`; a mismatch throws `InvalidUploadException` (field `video`) with a new key
`error.upload.video.content` in the three message files. Propose the same for the thumbnail and wait. Add unit and
controller tests, make the existing upload tests and E2E fixtures use valid content, and update the docs."

```text
Vamos a cerrar el ticket HH-103 de Jira en ProTube. Sigue estrictamente la metodología del proyecto.

## Antes de empezar
1. Lee AGENTS.md, CLAUDE.md, README.md, REQUIREMENT.md (US-06), DEVELOPMENT.md, prompts/README.md, prompts/TEMPLATE.md, backend/AGENTS.md, e2e/AGENTS.md y .claude/ (agents y skills). Sus reglas mandan sobre este prompt.
2. Hazme un resumen corto de las convenciones que vas a seguir y espera mi OK.

## Metodología
- La rama `task/HH-103-upload-magic-bytes` ya existe, creada desde develop actualizado: trabaja en ella (si no existe, créala desde `develop` después de `git pull`). Nunca hagas push a develop ni a main.
- Antes de programar, guarda este prompt en `prompts/NN-upload-magic-bytes.md` siguiendo TEMPLATE.md. NN = siguiente número libre teniendo en cuenta los PR abiertos (los de Joan usan 31–34, así que será 35 si no hay más). Compruébalo con `git fetch` y mirando las ramas remotas.
- Commits pequeños en Conventional Commits, en inglés y con el ticket, p. ej. `feat(upload): check the real content of the uploaded video (HH-103)`, con la línea `AI-assisted: prompts/NN-upload-magic-bytes.md (HH-103)` en el cuerpo. NO añadas `Co-Authored-By: Claude` ni otra atribución a Claude en commits ni PR.
- Código, tests y documentación en inglés.
- Antes del push ejecuta lo mismo que el CI y que todo pase:
  - backend: `mvn clean verify -Pcoverage` (umbral 90%, necesita Docker por Testcontainers; nada de H2);
  - frontend: `npm run build`, `npm run test`, `npm run lint`, `npm run format:check`;
  - e2e: `npm run typecheck`, `npm test`.
  En Windows `npm run format` cambia ~90 ficheros solo por los finales de línea: formatea únicamente los ficheros que toques.
- Antes del push, enséñame un resumen del diff y espera mi OK. Luego prepara un PR hacia develop con título en Conventional Commits y una descripción con ticket, prompt usado, qué cambia, tests y cómo probarlo (mismo formato que los PR #87–#90). Si `gh` no está instalado, dame el título y la descripción para crearlo desde la web. No hagas merge.

## Tarea: validar el contenido real del vídeo subido (US-06)
Ahora `VideoUploadService.extensionOf` valida el formato solo con el Content-Type que envía el cliente. Un fichero cualquiera enviado como video/mp4 se acepta y queda publicado un vídeo "corrupto".
- Además del Content-Type, comprueba los magic bytes leyendo solo la cabecera (sin cargar el fichero entero en memoria): MP4 = `ftyp` en los bytes 4–8; WebM = EBML `1A 45 DF A3` al principio. El contenido tiene que coincidir con el tipo declarado.
- Si no coincide, lanza la `InvalidUploadException` que ya existe (campo `video`), con una clave nueva `error.upload.video.content` en `messages.properties`, `messages_es.properties` y `messages_ca.properties`.
- Propónme si aplicamos lo mismo a la miniatura (PNG `89 50 4E 47`, JPEG `FF D8 FF`, WebP `RIFF....WEBP`) y espera mi respuesta antes de hacerlo.
- Valídalo antes de guardar nada en `MediaStorage`, para que si falla no quede ningún fichero.
- Tests: unitarios en `VideoUploadServiceTest` (texto renombrado a .mp4, MP4 mínimo, WebM mínimo, fichero más corto que la cabecera, WebM declarado como MP4) y de integración en `VideoUploadControllerTest` (400 con el error del campo `video`). Revisa que los tests y E2E que ya suben vídeos (p. ej. `e2e/fixtures/upload-sample.mp4` y los bytes falsos de los tests del backend) usen contenido válido, y arréglalos si no.
- Si cambia algo que haya que documentar (DEVELOPMENT.md, descripción OpenAPI del endpoint de subida), actualízalo.

Empieza por "Antes de empezar".
```

## Notes

* The header is read through `MultipartFile.getInputStream()` with `readNBytes`, so only the first bytes are read and
  the file is never loaded whole into memory.
* Follow-up in the same conversation: the AI proposed the same check for the thumbnail (PNG `89 50 4E 47`, JPEG
  `FF D8 FF`, WebP `RIFF....WEBP`) and the author answered "Sí a la miniatura, hazlo y luego push" ("Yes to the
  thumbnail, do it and then push"). It uses the key `error.upload.thumbnail.content` on the field `thumbnail`.
  Avatars (US-03) are uploaded through another service and are not checked here.
