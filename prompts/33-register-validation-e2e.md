# E2E test of the registration validation

**Approved on:** PENDING — proposed in the PR of branch `task/HH-101-register-validation-e2e`
**Approved by:** PENDING team review
**Used for:** adding the E2E test of an acceptance criterion that only had unit tests

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It was the
third task of a longer audit prompt whose shared methodology part (develop up to date, one `task/` branch per ticket,
prompt file before coding, small Conventional Commits citing the prompt, tests with Testcontainers PostgreSQL and
Playwright, run what CI runs, show the diff before the push, PR into `develop` with a Copilot review and no merge) is
already the process of `AGENTS.md`. Summary in English: "Add the E2E test of the 3rd acceptance criterion of US-01: an
invalid email and a short password (< 8) show validation errors and NO account is created (check that those details
cannot log in afterwards)."

```text
### 3. HH-101 – E2E de validación del registro (US-01)
Añade el E2E del 3r criterio: email inválido y contraseña corta (<8) muestran errores de validación y NO se crea la cuenta (comprueba que después no se puede hacer login con esos datos).
```

## Notes

* The form validates in the browser and never sends invalid data, so the UI test also checks that no request reached
  `POST /api/auth/register`. A second test sends the same data straight to the API, because the backend must reject it
  too (400 with an error per field) for anyone who skips the form.
