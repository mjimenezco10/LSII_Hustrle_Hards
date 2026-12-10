# Search by several words, tags and category

**Approved on:** PENDING — proposed in the PR of branch `task/HH-100-multi-word-search`
**Approved by:** PENDING team review
**Used for:** changing the video search of US-08 (matching and ranking of `GET /api/videos?q=`)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It was the
second task of a longer audit prompt whose shared methodology part (develop up to date, one `task/` branch per ticket,
prompt file before coding, small Conventional Commits citing the prompt, tests with Testcontainers PostgreSQL and
Playwright, run what CI runs, show the diff before the push, PR into `develop` with a Copilot review and no merge) is
already the process of `AGENTS.md`. Summary in English: "Today `VideoRepository.search` treats the query as one
substring and ignores tags and category ('gat divertit' does not find 'divertit vídeo de gat'). Split the query into
words: each word must appear in some field (title, description, author, tags, category). Keep the ranking (exact title
> prefix > contains > author > description, adding tags and category sensibly) and the escaping of `%` and `_`.
Consider PostgreSQL full text search and justify the decision in the PR. An empty query still returns the whole list.
Unit/integration tests and E2E: several words, by tag, empty query without error. Update the search docs."

```text
### 2. HH-100 – Búsqueda por etiquetas, categoría y varias palabras (US-08)
Hoy `VideoRepository.search` trata la consulta como una sola subcadena y no mira etiquetas ni categoría ("gat divertit" no encuentra "divertit vídeo de gat").
- Separa la consulta en palabras: cada palabra tiene que aparecer en algún campo (título, descripción, autor, etiquetas, categoría).
- Mantén la ordenación (título exacto > prefijo > contiene > autor > descripción, y añade etiquetas y categoría con sentido) y el escape de `%` y `_`. Si lo ves más limpio, valora el full-text de PostgreSQL (`to_tsvector`/`ts_rank`) y justifica la decisión en el PR.
- Consulta vacía = listado completo (no se puede romper).
- Tests unitarios/integración y E2E: búsqueda con varias palabras, por etiqueta y consulta vacía sin error.
- Actualiza la documentación de la búsqueda.
```

## Notes

* Kept `ILIKE` per word instead of PostgreSQL full text search: full text matches whole words after stemming with one
  language configuration, while the content is in Catalan, Spanish and English and users type parts of words ("gat"
  must find "gats", as the substring search already did). Full text would also need a generated `tsvector` column and
  index outside `ddl-auto`.
* The category is matched by its stored name (`PETS_AND_ANIMALS`), so English words find it; the translated labels
  live only in the frontend.
