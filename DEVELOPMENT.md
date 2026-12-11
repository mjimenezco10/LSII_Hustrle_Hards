# Development guide

How to set up, run, test and build ProTube locally. For the assignment rules see [README.md](./README.md), and for
the MVP spec see [REQUIREMENT.md](./REQUIREMENT.md).

## Repository layout

| Folder                   | What it is                                                                 |
|--------------------------|----------------------------------------------------------------------------|
| `backend/`               | Spring Boot 3.3 REST API (Java 21, Maven). Serves `/api/**` and `/media/**` |
| `frontend/`              | React 19 + TypeScript SPA (Vite)                                           |
| `e2e/`                   | Playwright end-to-end tests of the golden paths (NFR-02)                   |
| `tooling/videoGrabber/`  | Python script that downloads sample videos into the video store folder     |
| `resources/`             | Images for the docs and `video_list.txt` (input for the video grabber)     |
| `.run/`                  | Shared IntelliJ IDEA run configurations                                    |
| `prompts/`               | Approved AI prompts (see the "Usage of AI" section of the README)          |

## Prerequisites

* **Java 21** (JDK; CI uses Amazon Corretto 21).
* **Maven 3.9+**. The Maven wrapper (`mvnw`) is **not** committed; either use your local `mvn`, or generate the
  wrapper once inside `backend/` with `mvn -N wrapper:wrapper` (CI does the equivalent). The commands below use
  `mvn`; swap in `./mvnw` if you generated it.
* **Node.js 22** and npm (CI uses Node 22; the production Maven build downloads Node v22.12.0 on its own).
* **Python 3, `yt-dlp` and `ffmpeg`** — only if you need to generate the sample videos.

## 1. Generate the video store

The backend reads videos from a *store* folder: one `.mp4` / `.webp` / `.json` triple per video, produced by the
video grabber. Do this once before running the backend. To start quickly without Python, point
`ENV_PROTUBE_STORE_DIR` to the versioned sample videos instead (`<repo>/samples/videos/`); Docker uses them by default.

```bash
cd tooling/videoGrabber
pip install -r dependencies.txt
python3 main.py --store=/absolute/path/to/videos --id=10 --videos=../../resources/video_list.txt
```

* `--id` is your group id (used to pick the set of videos).
* `--recreate` wipes and regenerates an existing store folder (without it, the script exits if the folder exists).
* Use `python` instead of `python3` on Windows if that's how Python is installed.
* `vars.py` uses `yt-dlp`, `ffmpeg` and `ffprobe` from your PATH. If yours live elsewhere, create
  `tooling/videoGrabber/vars_local.py` (gitignored) with your paths, e.g. `FFMPEG_BIN = "C:/tools/ffmpeg.exe"`.
  Never edit `vars.py` with personal paths.

## 2. Environment variables

| Variable                           | Needed for              | Description                                                                                      |
|------------------------------------|-------------------------|--------------------------------------------------------------------------------------------------|
| `ENV_PROTUBE_STORE_DIR`            | always                  | Absolute path of the video store folder. **End it with a path separator** (`/` or `\`) — it is used as a `file:` prefix to serve `/media/**`. |
| `ENV_PROTUBE_GOOGLE_CLIENT_ID`     | "Sign in with Google", optional | OAuth client id (`...apps.googleusercontent.com`). Empty disables Google login. The frontend needs the same value in `VITE_GOOGLE_CLIENT_ID` (see [Google login](#google-login)). |
| `ENV_PROTUBE_DB_HOST`              | `prod` profile          | PostgreSQL host (e.g. `localhost`, or the service name inside Docker Compose)                    |
| `ENV_PROTUBE_DB`                   | `prod` profile          | PostgreSQL database name (see [Using PostgreSQL](#using-postgresql))                              |
| `ENV_PROTUBE_DB_USER`              | `prod` profile          | Database user                                                                                    |
| `ENV_PROTUBE_DB_PASS`              | `prod` profile          | Database password                                                                                |
| `ENV_PROTUBE_LOAD_INITIAL_DATA`    | `prod` profile, optional | `true` imports the video store into the database on startup (default `false`; `dev` always imports) |
| `ENV_PROTUBE_STORAGE`              | optional                | Where uploaded videos, thumbnails and avatars are kept: `local` (default, the store folder) or `s3` (a bucket, see [Static storage (S3)](#static-storage-s3)) |
| `ENV_PROTUBE_S3_*`                 | `ENV_PROTUBE_STORAGE=s3` | `ENDPOINT` (empty for AWS), `BUCKET` (`protube-media`), `REGION` (`us-east-1`), `ACCESS_KEY` / `SECRET_KEY` (empty: default AWS credentials), `PUBLIC_URL` (`/storage`) |
| `ENV_PROTUBE_CACHE`                | optional                | Cache of the video list and search pages: `none` (default) or `redis` (see [Cache (Redis)](#cache-redis)) |
| `ENV_PROTUBE_REDIS_*`              | `ENV_PROTUBE_CACHE=redis` | `HOST` (`localhost`), `PORT` (`6379`), `PASSWORD` (empty: no password) |
| `ENV_PROTUBE_CACHE_TTL_MINUTES`    | optional                | Minutes a cached page lasts (default `10`) |
| `ENV_PROTUBE_CORS_ALLOWED_ORIGINS` | optional                | Comma-separated exact browser origins allowed to call the API; defaults to `http://localhost:5173,http://localhost:5174` for development |

Never commit real secrets or personal paths. The shared run configurations in `.run/` do **not** set
`ENV_PROTUBE_STORE_DIR`: set it once as a user environment variable on your machine and restart IntelliJ.

The API requires authentication by default. Only documented public browsing, authentication, and view-count routes
are explicitly public in `SecurityConfig`; new API endpoints therefore stay protected unless deliberately opened.
CORS uses exact origins from `ENV_PROTUBE_CORS_ALLOWED_ORIGINS`. The Docker Compose frontend is same-origin with the
API and does not need an additional public CORS origin: nginx forwards the browser's `Host` (with its port) and
`X-Forwarded-Proto`/`X-Forwarded-Port` (the `https` of a Cloudflare tunnel is kept), and the backend applies them
(`server.forward-headers-strategy=native`). Without them Spring sees another origin and answers `403 Invalid CORS
request`, so the login fails with "Unexpected error".

Sessions use a short-lived access token and a long-lived refresh token (JWTs signed with `ENV_PROTUBE_JWT_SECRET`).
Logging out is done on the server (US-02): every user has a `tokenVersion`, copied into both tokens as the `ver` claim,
and a token is only accepted while its version is the current one of its user. `POST /api/auth/logout` (204) and a
password change increment it, so every access and refresh token issued before stops working at once, on every device (a
password change answers with a new session for the device that made it, with the version read after the increment). The
increment is one atomic `UPDATE ... SET tokenVersion = tokenVersion + 1` (`UserRepository.incrementTokenVersion`), and
saving a user never writes the column, so concurrent revocations on several devices never lose one. Tokens identify the
user by its id (the `sub` claim) and also carry its username (`username` claim): a token is only accepted while the user
with that id still has that username and that version. So renaming or deleting an account also rejects its old tokens,
even when another account takes the same username later (a rename does not change the version, so renaming the account
back to its old username accepts the tokens of that username again). The JWT filter (`SessionService`) reads the version
from the database on each request with a token, and `POST /api/auth/refresh` checks it too: a revoked token gets 401 on
private routes and is treated as a visitor on public ones. Users are not cached, so there is no cache to evict; a future
cache of users must be evicted whenever the version changes. The frontend calls the logout endpoint before discarding
the session, and discards it even if the backend cannot be reached.

The frontend Nginx configuration limits requests to login, registration, Google login, and refresh endpoints to
10 requests per minute with a burst of 5 per client IP; excess requests receive HTTP 429. When traffic arrives
through Cloudflare Tunnel, Nginx keys this limit using Cloudflare's `CF-Connecting-IP` header. The frontend should
only be reachable through the trusted proxy in deployments that rely on this header. The backend runtime image runs
as UID/GID 10001 rather than root. Kubernetes deployments using a writable `hostPath` for local media must grant that
UID/GID write access to the mounted directory.

```powershell
# Windows (permanent, for your user)
[Environment]::SetEnvironmentVariable("ENV_PROTUBE_STORE_DIR", "C:\path\to\protube-videos\", "User")
```

```bash
# Linux / macOS (add it to ~/.bashrc or ~/.zshrc)
export ENV_PROTUBE_STORE_DIR=/home/me/protube/videos/
```

### Google login

"Sign in with Google" is optional: without a client id the app works as before and the Google button is hidden.
Step-by-step setup for teammates, with troubleshooting: [docs/GOOGLE_LOGIN.md](./docs/GOOGLE_LOGIN.md).
The frontend gets an ID token from Google and sends it to `POST /api/auth/google`; the backend checks it was signed
by Google for our client id, then logs in the account with the same email (or creates it) and returns the usual
ProTube JWT. Only the **client id** is needed (it is public, there is no client secret).

1. In [Google Cloud Console](https://console.cloud.google.com/) create an OAuth client of type *Web application*
   with these *Authorized JavaScript origins*: `http://localhost:5173` (dev), `http://localhost` (Docker) and
   `http://localhost:8080` (jar).
2. Backend: set `ENV_PROTUBE_GOOGLE_CLIENT_ID` like `ENV_PROTUBE_STORE_DIR` above.
3. Frontend (dev): create `frontend/.env.development.local` (gitignored) with
   `VITE_GOOGLE_CLIENT_ID=<client id>`, then restart `npm run dev`. For the jar use `.env.production.local`.
4. Docker: add `ENV_PROTUBE_GOOGLE_CLIENT_ID=<client id>` to the root `.env`; compose passes it to both images
   (rebuild with `docker compose up --build`).

## 3. Development mode

In development the backend and frontend run as two separate processes:

```
Browser ──► Vite dev server (http://localhost:5173) ──fetch──► Spring Boot (http://localhost:8080/api, /media)
```

### Backend

```bash
cd backend
mvn spring-boot:run
```

* Starts on **http://localhost:8080** with the `dev` profile (active by default through the Maven `dev` profile).
* `dev` uses the PostgreSQL of the `db` service of `compose.yaml` (`docker compose up -d db`; NFR-01, no H2 or
  in-memory database) and loads initial data (`pro_tube.load_initial_data=true`). The data is kept between restarts.
* From IntelliJ you can instead use the shared **ProtubeBackApplication** run configuration (`.run/`); it reads
  `ENV_PROTUBE_STORE_DIR` from your environment (section 2). Do not commit personal values in `.run/`.
* CORS allows the Vite dev server origins (`ENV_PROTUBE_CORS_ALLOWED_ORIGINS`), so it can call the API directly.
* API documentation: **Swagger UI** at http://localhost:8080/swagger-ui.html and the OpenAPI description at
  http://localhost:8080/v3/api-docs (springdoc, only the `/api/**` endpoints). To try the endpoints that need a user,
  log in with `POST /api/auth/login`, click **Authorize** and paste the token. Both are public, also in `prod`.
  In Docker the same paths go through nginx (http://localhost:8080/swagger-ui.html, also behind a Cloudflare tunnel):
  the server URL and the redirects are relative, so "Try it out" calls the host the page was opened from.
  Every endpoint has an `@Operation` (summary and description) and one `@ApiResponse` per status it answers; a new
  endpoint adds them too (`OpenApiDocumentationTest` fails for an operation without a summary).

### Frontend

```bash
cd frontend
npm install
npm run dev
```

* Starts on **http://localhost:5173** with hot reload (or use the **frontend [DEV]** IntelliJ run configuration).
* API and media URLs come from `frontend/.env.development`:
  ```
  VITE_API_DOMAIN=http://localhost:8080
  VITE_MEDIA_DOMAIN=http://localhost:8080
  ```
  and are read through `src/utils/Env.ts` (`API_BASE_URL = ${VITE_API_DOMAIN}/api`,
  `MEDIA_BASE_URL = ${VITE_MEDIA_DOMAIN}/media`). To override locally without touching the committed file, create
  `frontend/.env.development.local`.

## 4. Tests, lint and formatting

### Backend

```bash
cd backend
mvn clean verify                          # build + all tests
mvn test -Dtest=ClassName                 # one test class
mvn test -Dtest=ClassName#methodName      # one test method
mvn clean verify -Pcoverage               # tests + JaCoCo report → target/site/jacoco/index.html
```

### Frontend

```bash
cd frontend
npm run test                              # Jest + Testing Library, coverage → coverage/
npx jest path/to/File.test.tsx            # a single test file
npm run lint                              # ESLint
npm run lint-fix                          # ESLint with autofix
npm run format                            # Prettier
npm run docs                              # TypeDoc: HTML docs from the JSDoc → docs/index.html
```

The MVP requires **more than 50% coverage** on both apps (NFR-05); the team enforces **at least 90%**, so the build
fails below it. Backend: JaCoCo in `backend/pom.xml` checks 90% of instructions, lines, branches and methods of the
whole backend, and 50% of the lines of every class. Frontend: `coverageThreshold` in `frontend/jest.config.ts`
checks 90% of statements, branches, functions and lines.

### End-to-end (Playwright)

The E2E suite in `e2e/` drives Chromium through the golden paths of the MVP and the improvements: authentication,
upload and playback, search, comments (reply, like, edit, delete), editing a video, analytics, favourites, ratings,
subscriptions and the theme. It needs Java 21, Maven and Node 22, and `npm ci` already run in `frontend/`.

```bash
cd e2e
npm ci
npx playwright install --with-deps chromium   # once
npm test                                      # whole suite
npx playwright test tests/comments.spec.ts    # one file
npm run test:ui                               # interactive mode, to debug
npm run report                                # HTML report of the last run (traces of failed tests)
```

Playwright starts its own servers, so nothing else has to be running: the backend on **8081** (`dev` profile, a new and
empty PostgreSQL container on **5433**, removed when the run ends, so Docker has to be running; video store recreated
in `e2e/.store/` from `e2e/fixtures/store/`) and the frontend on **5174**,
pointing to it. Every run therefore starts from the same fresh data. Outside CI, servers already listening on those
ports are reused; stop them for a clean database. Change ports or the Maven command with `E2E_BACKEND_PORT`,
`E2E_FRONTEND_PORT` and `E2E_MAVEN` (e.g. `E2E_MAVEN=./mvnw`). Rules for writing tests: [e2e/AGENTS.md](./e2e/AGENTS.md).

### CI

`.github/workflows/main.yml` runs on every PR and push to `main` and `develop`. A new push to the same PR cancels the
run still in progress, and npm and Maven downloads are cached between runs.

1. Frontend: `npm ci` → `npm run build` → `npm run test` → `npm run lint` → `npx prettier --check .`
2. Backend: `./mvnw clean verify -Pcoverage`
3. Uploads both coverage reports as build artifacts.
4. SonarCloud analysis (code smells, bugs, coverage) with those reports. Skipped while the `SONAR_TOKEN` secret is
   not configured; see "Code quality (SonarQube)" below.
5. E2E job: `npm ci` (frontend and `e2e/`), installs Chromium, `npm run typecheck` and `npm test` in `e2e/`, and
   uploads the Playwright report.

Before opening a PR, run the same steps locally so the pipeline stays green.

### Code quality (SonarQube)

`sonar-project.properties` analyses the backend and the frontend as a single project and imports their coverage
(`backend/target/site/jacoco/jacoco.xml` and `frontend/coverage/lcov.info`), so **run the tests first**.

**Locally**, with the SonarQube Community server of `compose.yaml` (profile `sonar`, not started by a plain
`docker compose up`):

```bash
docker compose --profile sonar up -d sonarqube             # http://localhost:9000, wait until it is up
(cd backend && mvn clean verify -Pcoverage)                # classes + JaCoCo report
(cd frontend && npm run test)                              # lcov report
SONAR_TOKEN=<your token> docker compose --profile sonar run --rm sonar-scanner
docker compose --profile sonar stop sonarqube              # when you are done
```

The first time, log in at http://localhost:9000 with `admin` / `admin`, change the password and create a token in
**My Account → Security**. Keep the token in your root `.env` (`SONAR_TOKEN=...`), never in the repo. Results:
http://localhost:9000/dashboard?id=VegaAlbert_LSII_Hustrle_Hards. The data is kept in Docker volumes between runs.

* Coverage must be imported for both apps: Jest writes `frontend/coverage/lcov.info` with paths relative to the repo
  root (`frontend/src/...`, `projectRoot` in `jest.config.ts`), the same base as `sonar-project.properties`. With
  paths like `src/...` SonarQube cannot match them and shows the frontend at 0% coverage.
* Run the scanner from a normal clone: in a `git worktree` it fails with "Unable to open Git repository" (the
  scanner cannot follow the worktree's `.git` file); add `-Dsonar.scm.disabled=true` there.
* On Apple Silicon the scanner image runs emulated (amd64): it works, only slower.
* Accessibility: the built-in profiles do not activate every rule tagged `accessibility`. Create a quality profile
  for TypeScript and JavaScript (**Quality Profiles → Sonar way comprehensive → Copy**, or activate the missing rules
  with **Activate More → Tag: accessibility → Bulk Change**), set it as default and re-run the scanner. Issues:
  **Issues → Tag: accessibility**. Use a *User Token* for this; a *Global Analysis Token* can only run the scanner.

**In CI**, through [SonarCloud](https://sonarcloud.io) (free for public repositories). A repository admin sets it up
once:

1. Log in to SonarCloud with GitHub, import the organization and the repository (project key
   `VegaAlbert_LSII_Hustrle_Hards`).
2. In the SonarCloud project, **Administration → Analysis Method**: turn off *Automatic Analysis* (CI-based
   analysis is needed to import the coverage).
3. In GitHub, **Settings → Secrets and variables → Actions**: add the secret `SONAR_TOKEN` (a SonarCloud token) and
   the variable `SONAR_ORGANIZATION` (the SonarCloud organization key).

From then on the `build-and-test` job sends every PR and push to SonarCloud, and the result shows up on the PR.

## 5. Production mode

In production the frontend is bundled **inside** the backend jar and everything is served by Spring Boot from a
single origin (http://localhost:8080). The Maven `prod` profile:

1. Downloads Node/npm into `backend/target/`, runs `npm install` and `npm run build:prod` in `frontend/`.
2. Copies `frontend/dist/` into the jar's `static/` folder.
3. Activates the Spring `prod` profile (the video store is only imported when
   `ENV_PROTUBE_LOAD_INITIAL_DATA=true`).

`frontend/.env.production` leaves `VITE_API_DOMAIN`/`VITE_MEDIA_DOMAIN` empty, so the built SPA calls the API with
relative URLs (`/api`, `/media`) on the same host.

### Run directly with Maven

```bash
cd backend
mvn -Pprod spring-boot:run
```

(IntelliJ: the shared **Production** run configuration does the same.)

### Build and run the jar

```bash
cd backend
mvn -Pprod clean package
java -jar target/protube-back-0.0.1-SNAPSHOT.jar
```

(IntelliJ: the **Create jar** run configuration runs `package` with the `prod` profile.) Remember that
`ENV_PROTUBE_STORE_DIR` and the four `ENV_PROTUBE_DB_*` variables must be set in the environment where the jar runs.

To only preview the production frontend bundle, without the backend: `cd frontend && npm run build:prod && npm run preview`.

### Run with Docker Compose (delivery, NFR-03)

The delivered application runs as five containers defined in [`compose.yaml`](./compose.yaml): `db`
(PostgreSQL 16), `s3` (SeaweedFS, S3-compatible static storage for the media files), `redis` (cache of the video
list and search pages), `backend` (Spring Boot, Spring
`prod` profile) and `frontend` (nginx serving the built SPA, proxying `/api` and `/media` to the backend and
`/storage` to the bucket). Only Docker is needed:

```bash
docker compose up --build
```

Then open http://localhost:8080. Every variable has a default, so no `.env` is needed: a fresh clone shows the six
sample videos of [`samples/videos`](./samples/videos) (NFR-03). To use your own video store (or override anything
else), copy [`.env.example`](./.env.example) to `.env` in the repo root (it is gitignored) and set
`ENV_PROTUBE_STORE_DIR`; if it is already a user environment variable (section 2), Docker uses it too:

| Variable | Default | Purpose |
|---|---|---|
| `ENV_PROTUBE_DB` / `ENV_PROTUBE_DB_USER` / `ENV_PROTUBE_DB_PASS` | `protube` | PostgreSQL database and credentials |
| `ENV_PROTUBE_STORE_DIR` (or the older `PROTUBE_STORE_DIR`) | `./samples/videos` | Host folder with the video store, mounted into the backend |
| `ENV_PROTUBE_LOAD_INITIAL_DATA` | `true` | Import the video store into PostgreSQL on startup (already imported videos are skipped) |
| `PROTUBE_FRONTEND_PORT` / `PROTUBE_BACKEND_PORT` / `PROTUBE_DB_PORT` | `8080` / `8082` / `5432` | Host ports |
| `ENV_PROTUBE_GOOGLE_CLIENT_ID` | empty | OAuth client id of "Sign in with Google" (backend only) |

Database data lives in the `postgres_data` volume and survives `docker compose down`; use `docker compose down -v`
to wipe it. Restarts never duplicate videos: the import skips the store ids already in the database and only copies
the files missing in the bucket.

**Sample videos.** [`samples/videos`](./samples/videos) holds six 10-second synthetic clips (about 1 MB in total) made
from ffmpeg test sources, so they carry no third-party content. They are VP9 in MP4 like the E2E fixtures, which
every browser plays. To change them, edit and run `tooling/samples/generate_samples.sh` (needs ffmpeg) and commit the
result; keep the ids, or the old ones stay in existing databases. With `ENV_PROTUBE_STORAGE=local` and no store of your
own, uploads are written to that folder; `.gitignore` keeps them out of git.

### Static storage (S3)

With `ENV_PROTUBE_STORAGE=s3` (the default in `compose.yaml`) videos, thumbnails and avatars live in an S3 bucket
instead of the store folder (`storage/` package, `StorageConfig`):

* Uploads (US-06, avatars of US-03) are written to the bucket and deleted from it with the video or the account.
* On startup (`ENV_PROTUBE_LOAD_INITIAL_DATA=true`) the videos of the store folder are copied to the bucket if they
  are not there yet, so a new bucket gets the videoGrabber videos.
* The API keeps returning `/media/<file>` URLs; the backend answers them with a redirect to
  `ENV_PROTUBE_S3_PUBLIC_URL/<file>`, so the browser downloads the files from the storage and not through Spring.
  In Docker nginx proxies `/storage/` to the public bucket (read-only, with range requests for seeking).
* The backend creates the bucket with public read access if it does not exist.

`compose.yaml` uses [SeaweedFS](https://github.com/seaweedfs/seaweedfs) (the MinIO images are no longer published on
Docker Hub); its data lives in the `s3_data` volume. For AWS, leave `ENV_PROTUBE_S3_ENDPOINT` empty and set the
bucket, region, keys and public URL (e.g. `https://<bucket>.s3.<region>.amazonaws.com`). Outside Docker the default
`local` keeps working as before. The backend tests of the S3 storage start a throwaway SeaweedFS with Testcontainers.

### Search (US-08)

`GET /api/videos?q=<text>` (the search box of the home page) splits the text into words (on any whitespace) and returns the videos where
**every** word appears, in any order, in the title, a tag, the author, the category or the description. Matching is
case-insensitive and also finds parts of words ("gat divertit" finds "Divertit vídeo de gat", "kitten" finds the tag
"kittens"). `%`, `_` and `\` are matched literally. Repeated words are ignored and only the first 10 are used. A blank
`q` returns the whole list, newest first.

Results are ranked by how the title matches the whole text (exact, starts with it, contains it), then by the best field
each word was found in (title > tag > author > category > description), then newest first. The category is matched by
its stored name (`PETS_AND_ANIMALS`), so English words like "pets" or "animals" find it; translated labels only exist
in the frontend. The query is built in `VideoSearchRepositoryImpl` with `ILIKE`. PostgreSQL full text search was not
used: it matches whole stemmed words in a single language, while the content mixes Catalan, Spanish and English and
users type parts of words.

### Cache (Redis)

With `ENV_PROTUBE_CACHE=redis` (the default in `compose.yaml`) the pages of `GET /api/videos`, the home list and the
search results, are kept in Redis (`CacheConfig`, cache `videoPages` in `VideoService`):

* The key is the page, the size and the trimmed search text, e.g. `protube:videoPages::0:12:beach`; a blank search
  shares the key of the list. The value is the JSON of the page, so it can be read with `redis-cli`
  (`docker compose exec redis redis-cli keys 'protube:*'`).
* Every change to the videos shown in a page removes all the cached pages, after its transaction is committed:
  uploading (US-06), editing (US-07) and deleting a video, renaming the uploader and deleting the account. They are
  also removed on startup, because Redis keeps them while the backend restarts. Views, ratings and comments do not
  appear in the list, so they do not touch the cache.
* Pages expire after `ENV_PROTUBE_CACHE_TTL_MINUTES` (10) anyway, and the `redis` service holds at most 64 MB
  (least recently used pages go first, nothing is written to disk).
* The cache is optional: if Redis is down, the error is logged and the request reads PostgreSQL as without cache.

Outside Docker the default `none` caches nothing. To try it locally: `docker compose up -d db redis` and start the
backend with `ENV_PROTUBE_CACHE=redis`. The backend tests of the cache start a throwaway Redis with Testcontainers.

### Using PostgreSQL

The `prod` profile already points to PostgreSQL (`jdbc:postgresql://${ENV_PROTUBE_DB_HOST}:5432/${ENV_PROTUBE_DB}`
in `application.properties`); the MVP requires a real database (NFR-01 in [REQUIREMENT.md](./REQUIREMENT.md)). To
run it locally:

1. Start PostgreSQL, e.g. with the `db` service of `compose.yaml` (`docker compose up -d db`), which reads
   `ENV_PROTUBE_DB`, `ENV_PROTUBE_DB_USER` and `ENV_PROTUBE_DB_PASS`.
2. Set `ENV_PROTUBE_DB_HOST=localhost`, `ENV_PROTUBE_DB` (e.g. `protube`), `ENV_PROTUBE_DB_USER` (e.g. `postgres`) and
   `ENV_PROTUBE_DB_PASS`.
3. Run the backend with the `prod` profile (`mvn -Pprod spring-boot:run`).

### Database migrations

The schema belongs to [Flyway](https://documentation.red-gate.com/flyway) ([ADR 0006](./docs/adr/0006-flyway-migrations.md)):
on startup, before Hibernate, it runs the files of `backend/src/main/resources/db/migration` that the database does not
have yet and records them in the table `flyway_schema_history`. Hibernate only checks the result
(`ddl-auto=validate`, in every profile): the backend does not start if a table or a column of an entity is missing.

To change the schema:

1. Change the entity.
2. Add `V<next number>__<short_description>.sql` (two underscores) with the SQL, e.g. `V<n>__add_videos_language.sql`:
   ```sql
   ALTER TABLE videos ADD COLUMN language varchar(10);
   ```
   A new `NOT NULL` column needs a `DEFAULT` (or an `UPDATE` first), because the tables already have rows.
3. Run the backend or any `@SpringBootTest`: both start from the migrations, and fail if the SQL is wrong or does not
   match the entities. `validate` only looks at tables, columns and types, not at nullability, lengths, constraints,
   foreign keys or indexes: review those in the SQL. A new `VideoCategory` also needs a migration that replaces
   `videos_category_check`, or saving a video with it fails.

Rules: never edit or rename a migration that is in `develop` (its checksum is recorded and the backend would not start:
`Migration checksum mismatch`), write another one instead. If two branches take the same number, the second one to be
merged renumbers its file. Never set `SPRING_JPA_HIBERNATE_DDL_AUTO`: it overrides `validate`.

Databases created before Flyway keep their data: they are marked as being at V1 without running it
(`baseline-on-migrate`) and continue with V2. Make a backup before the first start anyway (on Windows from Git Bash:
the `>` of PowerShell 5.1 changes the encoding of the file):

```bash
docker compose up -d db
docker compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB"' > protube-backup.sql
```

To see what a database has: `select version, description, type, success from flyway_schema_history;` (the type is
`BASELINE` for the V1 of those databases).

## 6. Workflow reminders

* `main` and `develop` are protected by a ruleset: work in a `task/<issue>-short-name` branch from `develop` and open
  a Pull Request into `develop`; it needs one approval, all Copilot review comments resolved and green CI, and is
  squash-merged. Only release and hotfix PRs go into `main`. Full conventions: [AGENTS.md](./AGENTS.md).
* Use [conventional commits](https://www.conventionalcommits.org/en/v1.0.0/#summary) and reference the task.
* If AI generated part of a change, mark it in the commit message and reference the prompt from `prompts/` that was
  used (see [prompts/README.md](./prompts/README.md)).
* Setting up the GitHub repository: [docs/GITHUB_SETUP.md](./docs/GITHUB_SETUP.md).

## Troubleshooting

* **`Schema-validation: missing column ...` (or `missing table`)**: an entity changed without its migration, see
  [Database migrations](#database-migrations). In an old database, it was created by a version older than V1: start it
  once with commit `4bb2b80`, which still uses `ddl-auto=update`, and then with the current version.
* **`Could not resolve placeholder 'ENV_PROTUBE_STORE_DIR'`** (or `ENV_PROTUBE_DB_USER`, ...): the variable isn't
  set in the environment of the process running the app. IDEs usually need a restart to pick up new OS-level
  variables.
* **Videos list loads but thumbnails/videos 404**: check that `ENV_PROTUBE_STORE_DIR` ends with a path separator and
  points to the folder containing the `.mp4`/`.webp` files.
* **Frontend can't reach the API in dev**: make sure the backend is running on port 8080, or adjust
  `VITE_API_DOMAIN` in `.env.development.local`.
* **Port already in use**: change `server.port` (backend) or run `npm run dev -- --port 5174` (frontend). With Docker
  Compose, set `PROTUBE_FRONTEND_PORT` / `PROTUBE_BACKEND_PORT` / `PROTUBE_DB_PORT` in the root `.env`.
* **Docker backend keeps restarting with `role "..." does not exist`**: the `postgres_data` volume was initialised
  earlier with other credentials (PostgreSQL only applies `POSTGRES_USER`/`POSTGRES_PASSWORD` on first start). Reuse
  the old credentials in `.env`, or wipe the volume with `docker compose down -v`.
