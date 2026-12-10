# Frontend JSDoc and TypeDoc

**Approved on:** 2026-12-02 (review of [PR #80](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/80), squash-merged into `develop`)
**Approved by:** @mjimenezco10 in [PR #80](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/80)
**Used for:** documenting the exported code of the frontend with JSDoc and generating HTML docs with TypeDoc (README
improvement "Documentation (Swagger, JSDocs etc.)"; the backend side is `19-swagger-openapi.md` and
`26-openapi-operations.md`)

## Prompt

The prompt was written in Catalan and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It came right
after documenting every endpoint with `@Operation`. Summary in English: "OK, also do the JSDoc of the frontend".

```text
ok, fes també el JSDoc del frontend
```

## Notes

* TypeDoc 0.28 (`npm run docs`, `typedoc.json`) documents every module of `src/` except tests, mocks and the course
  demo components `TestLink`/`TestLinkPro`. Output in `frontend/docs/` (git-ignored). `tsconfig.typedoc.json` leaves
  the tests out: they have type errors that `npm run build` does not catch (it only type-checks `vite.config.ts`).
* `validation.notDocumented` lists exports without JSDoc. It started with 147: `//` comments above exports and type
  properties were turned into `/** */`, and the rest got a new JSDoc written from the code.
* 21 warnings remain: the functions inside the objects returned by the hooks (`retry`, `loadMore`...), whose types are
  inferred; documenting them needs an explicit return type per hook.
* `frontend/AGENTS.md` asks for JSDoc on new exports.
