# ProTube

Video platform where registered users watch, upload and comment on videos (Software Lab II, Tecnocampus).
Monorepo: `backend/` (Spring Boot 3.3, Java 21, Maven) and `frontend/` (React 19 + TypeScript, Vite), plus
`e2e/` (Playwright end-to-end tests) and `tooling/videoGrabber/` (Python script that fills the video store).

Assignment rules: [README.md](./README.md). MVP user stories and NFRs: [REQUIREMENT.md](./REQUIREMENT.md) — read the
acceptance criteria of a story before implementing it. Setup details: [DEVELOPMENT.md](./DEVELOPMENT.md).
Each folder has its own `AGENTS.md` with the rules for that app: [backend](./backend/AGENTS.md),
[frontend](./frontend/AGENTS.md), [e2e](./e2e/AGENTS.md).

## Commands

The Maven wrapper is not committed: use `mvn` locally (CI generates `./mvnw`).

* Backend run: `cd backend && mvn spring-boot:run` (profile `dev`, port 8080). Needs `ENV_PROTUBE_STORE_DIR`.
* Backend tests: `cd backend && mvn clean verify` · one class: `mvn test -Dtest=ClassName`
* Backend coverage: `cd backend && mvn clean verify -Pcoverage` → `backend/target/site/jacoco/index.html`
* Frontend: `cd frontend && npm install && npm run dev` (port 5173)
* Frontend tests (with coverage): `cd frontend && npm run test` · one file: `npx jest path/to/File.test.tsx`
* Frontend checks: `npm run lint`, `npm run format`, `npm run build` · docs from the JSDoc: `npm run docs` →
  `frontend/docs/index.html`
* E2E (starts its own backend on 8081 and frontend on 5174): `cd e2e && npm ci && npx playwright install chromium`
  once, then `npm test` · one file: `npx playwright test tests/comments.spec.ts`
* SonarQube (after the backend and frontend tests): `docker compose --profile sonar up -d sonarqube`, then
  `SONAR_TOKEN=<token> docker compose --profile sonar run --rm sonar-scanner` → http://localhost:9000. In CI it runs
  on SonarCloud once the `SONAR_TOKEN` secret exists (see DEVELOPMENT.md).

Before opening a PR, run what CI runs (`.github/workflows/main.yml`): frontend `npm ci --ignore-scripts`,
`npm run build`, `npm run test`, `npm run lint`, `npm run format:check`; backend `mvn clean verify -Pcoverage`; e2e
`npm run typecheck`, `npm test`.

## Environment

* `ENV_PROTUBE_STORE_DIR`: absolute path of the video store, **ending with a separator** (`/` or `\`). Always needed.
* Every profile uses PostgreSQL (NFR-01): `ENV_PROTUBE_DB_HOST`, `ENV_PROTUBE_DB_PORT`, `ENV_PROTUBE_DB`,
  `ENV_PROTUBE_DB_USER`, `ENV_PROTUBE_DB_PASS`, with defaults (`localhost`, `5432`, `protube`...) matching the `db`
  service of `compose.yaml` (`docker compose up -d db`).
* `ENV_PROTUBE_LOAD_INITIAL_DATA` (`prod`, default `false`; `true` in `compose.yaml`): import the video store on
  startup. `dev` always imports it.
* `ENV_PROTUBE_STORAGE` (`local` by default, `s3` in `compose.yaml`) and `ENV_PROTUBE_S3_*`: static storage of the
  media files (see DEVELOPMENT.md "Static storage (S3)").
* `ENV_PROTUBE_CACHE` (`none` by default, `redis` in `compose.yaml`), `ENV_PROTUBE_REDIS_*` and
  `ENV_PROTUBE_CACHE_TTL_MINUTES`: cache of the video list and search pages (see DEVELOPMENT.md "Cache (Redis)").
* No H2 or in-memory database anywhere (NFR-01): backend tests use a Testcontainers PostgreSQL and the E2E suite a
  throwaway PostgreSQL container, so both need Docker running.
* Session: `ENV_PROTUBE_JWT_SECRET` signs the access and refresh tokens; `ENV_PROTUBE_GOOGLE_CLIENT_ID` is only set in
  the backend (the frontend reads it from `GET /api/auth/google/config`).
* Ports: Docker app on http://localhost:8080 (nginx + routes to the backend, which is on 8082), prod jar on 8080,
  dev backend 8080 + Vite 5173, E2E 8081 / 5174 / PostgreSQL 5433.
* Personal values live outside the repo: root `.env` (Docker, from `.env.example`), user env var
  `ENV_PROTUBE_STORE_DIR` (IntelliJ) and `tooling/videoGrabber/vars_local.py` (videoGrabber paths).
* Never commit secrets, personal paths or local files: `.mcp.json`, `.env`, `vars_local.py`, `tooling/videoGrabber/vars.py` changes,
  `.idea/`, personal values in the shared `.run/` configurations.

## Architecture

* Backend layering: `controller/` (REST under `/api/**`, DTOs in `controller/dto/`) → `services/` (business logic)
  → `repository/` (Spring Data JPA) with entities in `domain/`. Config in `configuration/`.
* Media files (videos, thumbnails, avatars) go through `storage/MediaStorage`: `LocalMediaStorage` (the store folder,
  served under `/media/**` by `MvcConfig`) or `S3MediaStorage` (`ENV_PROTUBE_STORAGE=s3`, `/media/**` redirects to the
  bucket). Services never write files directly; read the store path through `pro_tube.store.dir`, never hardcode it.
* Database schema: only changed by the Flyway migrations of `backend/src/main/resources/db/migration`; Hibernate just
  validates it (`ddl-auto=validate`). An entity change that changes the schema adds a new `V<n>__description.sql` in the
  same PR; never edit a merged one (see DEVELOPMENT.md "Database migrations").
* Cache: `CacheConfig` + `@Cacheable`/`@CacheEvict` on the services (cache `VideoService.VIDEO_PAGES_CACHE`). A service
  that changes what a cached page shows must evict it.
* Frontend calls the API through `src/utils/Env.ts` (`API_BASE_URL`, `MEDIA_BASE_URL`), never with hardcoded URLs.
* Design patterns and other architecture decisions are recorded as ADRs in [docs/adr/](./docs/adr/README.md):
  Strategy (`MediaStorage`), static factories (`*Response.from`), Observer (`MediaCleanupEvent`), Chain of
  Responsibility (`JwtAuthenticationFilter`), Proxy (Spring Cache, `@Cacheable`). A new pattern or a change to one of
  them gets a new ADR in the same PR.
* Files that become unused in a transaction are not deleted directly: publish a `MediaCleanupEvent` and
  `MediaCleanupListener` deletes them after the commit (or the new ones after a rollback).

## Conventions

* **English only**: code, comments, docs, commits, PRs and issues.
* Git flow: `main` (releases only) and `develop` (integration) are protected. Never push to them.
  * Branch from an up-to-date `develop`: `task/<issue>-short-name` (one ticket) or `feature/<short-name>`.
  * PR into `develop`, linked to its issue. 1 approval, all Copilot comments resolved, CI green, **squash merge**,
    delete the branch. Only release/hotfix PRs go into `main`.
* Commits: [Conventional Commits](https://www.conventionalcommits.org/) with the issue,
  e.g. `feat(videos): list videos from the store (#4)`.
* Every member does backend, frontend and tests of their own user stories, **including the E2E tests**.

## AI usage (NFR-06, NFR-07)

* Changes to this file, nested `AGENTS.md`/`CLAUDE.md`, `.claude/` or `prompts/` go through a PR like code.
* A prompt used to generate code or architecture must be saved in `prompts/` (see `prompts/README.md`), reviewed by
  the team, and committed with the PR that used it. Reuse an existing prompt for the same kind of task.
* AI-assisted commits say so and cite the prompt and the task, e.g. a body line
  `AI-assisted: prompts/02-ai-configuration.md (#17)`.
* The author must understand and be able to explain every generated line (it is asked in the exam).

## Definition of Done

* Acceptance criteria of the story in `REQUIREMENT.md` are met.
* Backend and frontend tests added for the change; coverage stays at 90% or more on both apps
  (NFR-05 asks for 50%; the 90% thresholds of `backend/pom.xml` and `frontend/jest.config.ts` fail the build).
* **E2E tests (NFR-02)**: every new or changed user-facing feature adds or updates its golden path in `e2e/tests/`
  (and its main error case), following [e2e/AGENTS.md](./e2e/AGENTS.md). If a UI change breaks an existing E2E
  test, fix the test in the same PR. The whole suite passes locally and in CI.
* Lint and build pass locally and CI is green on the PR.
* PR approved by a teammate, Copilot comments resolved, squash-merged into `develop`.
* Docs (`DEVELOPMENT.md`, this file) updated if commands, env vars or conventions changed.
