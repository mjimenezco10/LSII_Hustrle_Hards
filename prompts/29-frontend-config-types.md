# Type errors of the frontend config files

**Approved on:** 2026-12-02 (review of [PR #82](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/82), squash-merged into `develop`)
**Approved by:** @mjimenezco10 in [PR #82](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/82)
**Used for:** fixing the type-check of `tsconfig.configs.json` (`*.config.ts`, `*.setup.ts`) and making the build cover
those files (follow-up of `28-frontend-test-types.md`)

## Prompt

The prompt was written in Catalan and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Also fix the errors of tsconfig.configs".

```text
arregla també els errors del tsconfig.configs
```

## Notes

* The 16 errors were not in our files: `tsconfig.configs.json` had no compiler options, so TypeScript used its
  defaults (ES5 target, `node10` resolution, no `esModuleInterop`) and failed on the types of Jest and Vite and on
  `@vitejs/plugin-react`. It now has the same options as `tsconfig.node.json` plus `esModuleInterop`.
* `npm run build` runs `tsc -b`, which builds the root `tsconfig.json`; its `files` only had `vite.config.ts`. It now
  also lists `jest.config.ts` and `jest.setup.ts`, so a type error there fails the build (checked by adding one).
