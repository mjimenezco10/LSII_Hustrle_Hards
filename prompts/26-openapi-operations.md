# OpenAPI operations and responses

**Approved on:** 2026-12-02 (review of [PR #79](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/79), squash-merged into `develop`)
**Approved by:** @mjimenezco10 in [PR #79](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/79)
**Used for:** documenting every REST endpoint in Swagger UI with `@Operation` and its `@ApiResponse`s (follow-up of
`19-swagger-openapi.md`)

## Prompt

The prompt was written in Catalan and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It came after
checking what the API documentation covered: every controller had a `@Tag`, but no endpoint had `@Operation`.
Summary in English: "Add the @Operation to every endpoint".

```text
afegeix els @Operation a tots els endpoints
```

## Notes

* The 37 endpoints under `/api/**` get an `@Operation` (summary and description) and one `@ApiResponse` per status
  they answer, taken from the existing Javadoc, the services and `ApiExceptionHandler`.
* `springdoc.override-with-generic-response=false`: otherwise springdoc adds every handler of `ApiExceptionHandler`
  (409, 413, 500...) to every operation.
* `OpenApiConfig.errorBodies()` gives the 4xx/5xx responses the `ErrorResponse` body (springdoc would copy the success
  type). 401 has no body (the security filter answers it), except login, Google login and refresh, which declare it.
* `TestController` (`/api/hello`, template smoke test) is `@Hidden`.
* `OpenApiDocumentationTest` checks that no operation lacks a summary, the error bodies and that generic responses are
  not added.
