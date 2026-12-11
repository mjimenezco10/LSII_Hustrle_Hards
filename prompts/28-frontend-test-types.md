# Type errors in the frontend tests

**Approved on:** 2026-12-02 (review of [PR #81](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/81), squash-merged into `develop`)
**Approved by:** @mjimenezco10 in [PR #81](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/81)
**Used for:** fixing the type errors of the frontend tests and making the build catch them

## Prompt

The prompt was written in Catalan and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It came after
TypeDoc (`27-frontend-jsdoc.md`) showed 7 type errors in the tests that the build did not report. Summary in English:
"Yes, fix the type errors of the tests".

```text
si, arregla els errors de tipus dels tests
```

## Notes

* Fixtures behind the types: `VideoSummary` without `ageRestricted`, an `AuthContextValue` without `updateSession`, a
  `User` without `id`, and a subscription mock with `subscriberCount` instead of `subscribers`.
* Jest (babel) strips the types without checking them, and `tsc -b` only checked `vite.config.ts` (the root
  `tsconfig.json` has `files` and no references). `build` and `build:prod` now also run `tsc -p tsconfig.app.json`,
  which covers all of `src/`, tests included.
* Not covered: `tsconfig.configs.json` (`*.config.ts`, `*.setup.ts`) still has type errors of its own.
