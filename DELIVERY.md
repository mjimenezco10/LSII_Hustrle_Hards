# ProTube — Delivery

Final delivery of the Hustle Hards team (Software Lab II, Tecnocampus).

## Team members

* Marc Jiménez Comí (mjimenezco@edu.tecnocampus.cat), Product Owner
* Joan Ribera i Fuster (jriberaif@edu.tecnocampus.cat)
* Víctor Martínez Vizcaino (vmartinezvi@edu.tecnocampus.cat)
* Albert Vega (avegaa@edu.tecnocampus.cat)
* Albert Mora Costillo (amorac@edu.tecnocampus.cat)

## Links

* Assignment rules: [README.md](./README.md) · MVP stories and NFRs: [REQUIREMENT.md](./REQUIREMENT.md)
* How to run, test and configure the app: [DEVELOPMENT.md](./DEVELOPMENT.md)
* Architecture decisions: [docs/adr/](./docs/adr/README.md) · Design system: [docs/DESIGN_SYSTEM.md](./docs/DESIGN_SYSTEM.md)
* Wireframes and style guide (Figma): [design file](https://www.figma.com/design/nf5pURJJrGFhQk6tZNSbrV/Protube-style?node-id=0-1&t=DLSaVc9aogPdgvXq-1) · [prototype](https://www.figma.com/proto/nf5pURJJrGFhQk6tZNSbrV/Protube-style?node-id=1-4&t=q5jvf6ZnJsqLXfEM-1), also attached as PDF to [HH-86] and [HH-87]
* Architecture diagrams (Miro): [ProTube board](https://miro.com/welcomeonboard/NVkrZVVHSVdTUnlwTlhtaDIzaG91ZVl5T09WUzVxS2RvOURRUHdjZE8yUmkrYUtReW12SjUyQlZUSWRuQm9aMUhHS2dkdHhUUDk5YlFod2xBRmlIYjB4Y1lpYjRMOGg1clFWK3pFQUFtQTBPYWtMbzJsR2RWNnpPRjFab1lYRGxhWWluRVAxeXRuUUgwWDl3Mk1qRGVRPT0hdjE=?share_link_id=136235211753)
* Project management: [Jira project **HH** (board 4)](https://edu-team-j0v8m15u.atlassian.net/jira/software/projects/HH/boards/4), with the minutes of every
  ceremony attached to its tasks; project documentation in the [Confluence space **Hustle_Hards**](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/overview)

## Contents

1. [Running the delivery](#1-running-the-delivery)
2. [Status of the MVP and improvements done](#2-status-of-the-mvp-and-improvements-done)
3. [Kubernetes deployment on a Raspberry Pi](#3-kubernetes-deployment-on-a-raspberry-pi)
4. [Project management (Jira)](#4-project-management-jira)
5. [Requirements verified outside the code](#5-requirements-verified-outside-the-code)
6. [Content outside the repository](#6-content-outside-the-repository)

---

## 1. Running the delivery

```bash
git clone https://github.com/mjimenezco10/LSII_Hustrle_Hards.git && cd LSII_Hustrle_Hards
docker compose up -d --build    # http://localhost:8080 (no .env needed)
```

`compose.yaml` starts PostgreSQL, SeaweedFS (S3), Redis, the backend and the frontend (nginx). On startup the backend
imports the video store into the database and copies its files to the bucket:

* **Without any setup** the store is `samples/videos`: six short sample videos versioned in the repository (synthetic
  clips made with ffmpeg by `tooling/samples/generate_samples.sh`, no third-party content), so the home page already
  lists videos that play.
* **With your own store** (the full catalog of `tooling/videoGrabber`), set `ENV_PROTUBE_STORE_DIR` in `.env` (copy of
  [.env.example](./.env.example)) or in your environment and start again. It is used instead of the samples:

```bash
cd tooling/videoGrabber
pip install -r dependencies.txt        # needs yt-dlp, ffmpeg and ffprobe on the PATH (README.md "Video grabber")
python3 main.py --store=/absolute/path/to/videos/ --id=10 --videos=../../resources/video_list.txt
```

Restarting (`docker compose restart`, `down` + `up`) never duplicates videos: the import skips the ones already in the
database (by their store id) and only copies the files missing in the bucket. `docker compose down -v` deletes the
volumes, so the next start imports the store again from scratch.

**Test users:** the repository ships no accounts or passwords. Open http://localhost:8080, go to **Log in** and create
an account (username of 3–30 letters, digits, `_`, `.` or `-`; password of at least 8 characters); it is logged in
straight away, can log in later with the username or the email, and can upload, comment, rate, subscribe and add favourites. A second account is useful to check
subscriptions and comments from another user. "Sign in with Google" only shows up when
`ENV_PROTUBE_GOOGLE_CLIENT_ID` is set.

### Environment variables (name, use, value)

`compose.yaml` runs the backend in production mode (`SPRING_PROFILES_ACTIVE: prod`) and passes it these variables.
Docker Compose reads them from a root `.env` file (copy of [.env.example](./.env.example)); every one has a default
that works with `docker compose up`, so the file is optional. The full list, also for running the backend outside
Docker, is in [DEVELOPMENT.md](./DEVELOPMENT.md#2-environment-variables).

| Name | Use | Value (default in `compose.yaml`) |
|---|---|---|
| `ENV_PROTUBE_DB_USER` | User of the PostgreSQL database | `protube` |
| `ENV_PROTUBE_DB_PASS` | Password of the PostgreSQL database | `protube` |
| `ENV_PROTUBE_STORE_DIR` | Folder of the video store (`.mp4`, `.webp`, `.json` of the videoGrabber), absolute path ending with `/` or `\`; it is mounted in the backend container as `/data/videos/` | `./samples/videos` (six sample videos) |
| `ENV_PROTUBE_GOOGLE_CLIENT_ID` | OAuth client id of "Sign in with Google" (optional: without it the Google button is not shown) | empty; the team's value is sent by email |
| `ENV_PROTUBE_GOOGLE_CLIENT_SECRET` | Not used: the backend only verifies the Google ID token with the client id, so there is no client secret | — |
| `ENV_PROTUBE_JWT_SECRET` | Key that signs the session tokens, 32 characters or more | development-only value; the team's value is sent by email |
| `ENV_PROTUBE_DB` | Name of the PostgreSQL database (`ENV_PROTUBE_DB_HOST` is `db` inside Compose) | `protube` |
| `ENV_PROTUBE_LOAD_INITIAL_DATA` | Import the video store into the database on startup | `true` |
| `ENV_PROTUBE_STORAGE`, `ENV_PROTUBE_S3_*` | Static storage of the media: `local` folder or an S3 bucket | `s3` (SeaweedFS service of `compose.yaml`) |
| `ENV_PROTUBE_CACHE`, `ENV_PROTUBE_REDIS_*`, `ENV_PROTUBE_CACHE_TTL_MINUTES` | Cache of the video list and search pages (`none` turns it off) | `redis`, 10 minutes |
| `ENV_PROTUBE_JWT_EXPIRATION_MINUTES`, `ENV_PROTUBE_JWT_REFRESH_DAYS` | Lifetime of the access and refresh tokens | 60 minutes, 30 days |
| `PROTUBE_FRONTEND_PORT`, `PROTUBE_BACKEND_PORT` | Host ports of the app and of the backend (Swagger) | `8080`, `8082` |

**Secrets are not in the repository.** The real values used by the team (the Google OAuth client id authorised for
`http://localhost:8080` and a JWT secret) are sent to the professor by email, ready to paste into `.env`. Without them
the app still runs with the defaults above, only without "Sign in with Google". The Secrets of the Kubernetes
deployment are created on the cluster only ([k8s/secrets.example.yaml](./k8s/secrets.example.yaml) has placeholders).

### Where to find each deliverable

| What | Where |
|---|---|
| App | http://localhost:8080 |
| REST API documentation (Swagger UI) | http://localhost:8082/swagger-ui.html (served by the backend; nginx does not expose it on 8080) |
| Frontend code documentation (TypeDoc) | `cd frontend && npm run docs` → `frontend/docs/index.html` |
| Coverage reports | `backend/target/site/jacoco/index.html`, `frontend/coverage/`; also artifacts of every CI run |
| E2E tests (Playwright) | `cd e2e && npm test` (16 specs) |
| Code quality | SonarCloud: the CI analysis with the backend and frontend coverage goes to the project `VegaAlbert_LSII_Hustrle_Hards` (the `SONAR_TOKEN` secret is Albert Vega's, only his account can open it); the [public project](https://sonarcloud.io/summary/overall?id=mjimenezco10_LSII_Hustrle_Hards&branch=develop) linked from every PR is the automatic analysis (quality gate, no coverage). Local SonarQube with `docker compose --profile sonar`, with the coverage of both apps (section 5) |
| Architecture decisions (ADRs) | [docs/adr/](./docs/adr/README.md) |
| Jira board (backlog, sprints, epics) | [edu-team-j0v8m15u.atlassian.net/jira/software/projects/HH/boards/4](https://edu-team-j0v8m15u.atlassian.net/jira/software/projects/HH/boards/4) |
| Confluence documentation | [Space "ProTube — Hustle Hards"](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/overview) |
| Wireframes and style guide | [Figma design file](https://www.figma.com/design/nf5pURJJrGFhQk6tZNSbrV/Protube-style?node-id=0-1&t=DLSaVc9aogPdgvXq-1) · [Figma prototype](https://www.figma.com/proto/nf5pURJJrGFhQk6tZNSbrV/Protube-style?node-id=1-4&t=q5jvf6ZnJsqLXfEM-1) · PDF attached to [HH-86] and [HH-87] |
| Architecture diagrams | [Miro board](https://miro.com/welcomeonboard/NVkrZVVHSVdTUnlwTlhtaDIzaG91ZVl5T09WUzVxS2RvOURRUHdjZE8yUmkrYUtReW12SjUyQlZUSWRuQm9aMUhHS2dkdHhUUDk5YlFod2xBRmlIYjB4Y1lpYjRMOGg1clFWK3pFQUFtQTBPYWtMbzJsR2RWNnpPRjFab1lYRGxhWWluRVAxeXRuUUgwWDl3Mk1qRGVRPT0hdjE=?share_link_id=136235211753) |
| Ceremony minutes | `.docx` attached to the Jira ceremony tasks [HH-37] to [HH-59], [HH-126] and [HH-127] (links in section 4) |
| Improvements with their Jira ticket | Section 2 · [Confluence: Improvements and degree of achievement](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9961473/Improvements+and+degree+of+achievement) |

---

## 2. Status of the MVP and improvements done

### Status of the MVP

Every feature of "EVALUATION (6)" of the README, with its user story or NFR of [REQUIREMENT.md](./REQUIREMENT.md).

| Feature | Done | Comments |
|---|:---:|---|
| Authentication (Basic Register/login, etc.) | ✅ | US-01, US-02: register with username, email and password; log in with the username or the email; JWT access and refresh tokens, revoked on logout and on a password change. E2E `auth.spec.ts` |
| View list of videos (using videos generated by `videoGrabber` tool) | ✅ | US-04: the videos of the store are imported on startup and listed in pages. E2E `videos.spec.ts` |
| Persistence using a database (not in memory or h2) | ✅ | NFR-01: PostgreSQL in every profile, schema by Flyway migrations; the tests use Testcontainers PostgreSQL |
| Upload videos for authenticated users | ✅ | US-06: MP4/WebM and a thumbnail, checked by their real content and size; nothing is published if a step fails. E2E `upload.spec.ts` |
| Analytics for authenticated users | ✅ | US-11: views per day, comments, likes, subscribers, ratings and favourites of each video; empty state. E2E `analytics.spec.ts` |
| Play a video and show information about the video (title, description, comments, etc.) | ✅ | US-05: player, details and comments; not found page for an unknown video. E2E `videos.spec.ts` |
| Presentations of the progress on sprint reviews/demo | ✅ | Minutes of every sprint review in Jira: [HH-39], [HH-45], [HH-51], [HH-57], [HH-126] |
| Search engine to search videos by title, description, etc. | ✅ | US-08: every word in the title, tags, author, category or description; empty state; an empty search lists every video. E2E `videos.spec.ts` |
| Comments (replies, likes, etc.) | ✅ | US-09, US-10: comments, nested replies and likes; the author edits and deletes them. E2E `comments.spec.ts` |
| User profile (avatar, description, etc.) | ✅ | US-03: avatar and description, public profile without edit controls. E2E `profile.spec.ts` |
| Video metadata editor (tags, description, category, etc.) | ✅ | US-07: title, description, tags and category, only by the owner. E2E `edit-video.spec.ts` |
| E2E tests (Cypress, Selenium, etc.)* | ✅ | NFR-02: Playwright, 16 specs and 84 tests against a fresh backend, frontend and PostgreSQL, in the CI |
| Use of containerization (docker-compose) to deliver the application.* | ✅ | NFR-03: `compose.yaml` with PostgreSQL, SeaweedFS (S3), Redis, the backend in production mode and the frontend (nginx); section 1 |
| Validation of the changes via a CI pipeline (Github Actions) | ✅ | NFR-04: `.github/workflows/main.yml` (build, tests, lint, format, E2E, SonarCloud); `build-and-test` and `e2e` are required to merge (section 5) |
| **EVERYTHING** has to be well tested and have more than 50% of coverage | ✅ | NFR-05: backend 99.3% of lines (JaCoCo), frontend 98.4% of statements (Jest); the build fails below 90% (section 5) |

### Improvements done

The MVP ("EVALUATION (6)" of the README) is complete: every user story US-01 to US-11 and every NFR-01 to NFR-07 is
implemented and covered by unit, integration and E2E tests. On top of it, the team delivered the following
improvements (Jira epics HH-69 "Improvements" and HH-88 "Group extensions"). Before Sprint 4 started
(before 18/11/2026), the team presented in class the extensions of the MVP: favourites (US-12), subscriptions
(US-13), mobile and tablet layout (US-14) and settings and account management. The professor said they were enough
to aim for the full grade of the project (10). The rest of the improvements were chosen by the team from the list of
the README.

**Degree of achievement:** ✅ complete · 🟡 complete with limitations · ❌ not done

#### Product

| Improvement | Jira | Degree | Detail | Evidence |
|---|---|---|---|---|
| Authentication with OAuth (Google) | [HH-70] | ✅ | "Sign in with Google" next to the login with username or email and password. The backend verifies the Google ID token (signature, audience, expiry) and creates or links the account by email. Sessions use a short access token plus a refresh token. The client id is configured only in the backend and read by the frontend at runtime. | `GoogleTokenVerifier`, `AuthService`, [docs/GOOGLE_LOGIN.md](./docs/GOOGLE_LOGIN.md), E2E `auth.spec.ts` |
| Edit and delete comments | [HH-125] | ✅ | The author edits a comment in its place (shown as edited) or deletes it. A deleted comment with replies stays as "[deleted]", without its text nor its author, until its last reply is gone. | `CommentService`, E2E `comments.spec.ts` |
| Rating videos | [HH-71] | ✅ | 1 to 5 stars per user and video; the average and the number of ratings are public, and a user can change their rating. | `RatingService`, `StarRating*`, E2E `ratings.spec.ts` |
| Dark mode | [HH-72] | ✅ | Light, dark and system themes, remembered between visits. Every page passes the accessibility checks in both themes. | `ThemeProvider`, E2E `theme.spec.ts`, `accessibility.spec.ts` |
| Internationalization (i18n) | [HH-73] | ✅ | English, Spanish and Catalan, detected from the browser and selectable in Settings. Backend error messages are translated too (`Accept-Language`). | `frontend/src/i18n/`, `messages_*.properties`, E2E `i18n.spec.ts` |
| Accessibility (a11y) | [HH-74] | ✅ | Pages checked against WCAG 2.1 AA with axe in the E2E suite (visitor, logged-in user, phone layout, both themes); issues reported by SonarQube fixed. | E2E `accessibility.spec.ts`, PR #69, PR #77 |
| Mobile / responsiveness | [HH-91] | ✅ | Grid, player, user menu, forms and analytics adapt from 320 px phones to tablets, with no horizontal scroll. | E2E `responsive.spec.ts` (US-14 in REQUIREMENT.md), phone screenshot in section 3 |
| Favourite videos | [HH-90] | ✅ | Mark or unmark a video as favourite and list the favourites at `/favourites`. | `FavouriteService`, E2E `favourites.spec.ts` (US-12) |
| Subscriptions to other users | [HH-89] | ✅ | Subscribe to the channel of any video (uploaded or imported), `/subscriptions` page, subscriber count in Analytics. | `SubscriptionService`, E2E `subscriptions.spec.ts` (US-13) |
| Delete your own videos | [HH-116] | ✅ | The owner deletes a video from its page, after confirming; its comments, ratings, favourites, views and files go with it. | `VideoDeletionService`, E2E `delete-video.spec.ts` |
| Settings and account management | — | ✅ | Text size, autoplay and playback speed preferences; change username, email and password; delete the account with everything it wrote. Validated by the professor as an extension of the MVP. | `AccountService`, `AccountDeletionService`, E2E `settings.spec.ts` |

#### Engineering

| Improvement | Jira | Degree | Detail | Evidence |
|---|---|---|---|---|
| Code quality tooling (SonarQube, ESLint, Prettier) | [HH-75] | ✅ | SonarCloud on every pull request: the CI step sends the analysis with the backend and frontend coverage to the project of Albert Vega, who holds the `SONAR_TOKEN`, and the automatic analysis of the public project shows its quality gate on the PR. Local SonarQube with the `sonar` profile of `compose.yaml`; ESLint and Prettier checks fail the CI. | `.github/workflows/main.yml`, `sonar-project.properties` |
| More than 90% test coverage | [HH-76] | ✅ | 90% minimum enforced by the build on both apps (JaCoCo in `backend/pom.xml`, `coverageThreshold` in `frontend/jest.config.ts`). The CI fails below it. | Coverage artifacts of the CI |
| Static server (S3) | [HH-78] | 🟡 | Videos, thumbnails and avatars go through the `MediaStorage` strategy: local folder or an S3 bucket (SeaweedFS in `compose.yaml`, AWS-compatible). Limitation: the Kubernetes deployment uses the local folder (section 3). | `S3MediaStorage`, [ADR-0001](./docs/adr/0001-strategy-media-storage.md) |
| Caching system (Redis) | [HH-77] | 🟡 | Pages of the video list and the search results are cached in Redis and evicted when a video is uploaded, edited or deleted; the app keeps working if Redis is down. Limitation: not deployed on Kubernetes (`ENV_PROTUBE_CACHE=none`). | `CacheConfig`, `VideoService` |
| Design patterns | [HH-93] | ✅ | Strategy (`MediaStorage`), static factory methods (`*Response.from`), Observer (`MediaCleanupEvent` deletes unused files after the commit), Chain of Responsibility (`JwtAuthenticationFilter` in the Spring Security chain) and Proxy (Spring Cache on the video pages), each recorded as an ADR (the last two in HH-117). | [docs/adr/](./docs/adr/README.md) |
| Documentation (Swagger, JSDoc) | [HH-92] | ✅ | OpenAPI description with `@Operation` and the responses of every endpoint (Swagger UI); JSDoc on every frontend export, published as TypeDoc HTML. | `OpenApiConfig`, PR #79, PR #80 |
| Kubernetes deployment | [HH-79] | 🟡 | K3s single-node cluster on a Raspberry Pi 4, reachable from the Internet through a Cloudflare tunnel. Limitations: one node, temporary Quick Tunnel URL, no S3/Redis. See section 3. | [k8s/](./k8s), [docs/KUBERNETES_DEPLOYMENT.md](./docs/KUBERNETES_DEPLOYMENT.md) |
| E2E tests | NFR-02 | ✅ | Playwright suite of 16 specs that starts its own backend, frontend and throwaway PostgreSQL, and runs in the CI on every PR. | `e2e/` |
| CI pipeline | NFR-04 | ✅ | Build, unit tests with coverage, lint, format check, E2E and SonarCloud on every PR to `develop` and `main`. | `.github/workflows/main.yml` |
| Deploy on a hyperscaler | — | ❌ | Not done: Vercel was evaluated in Sprint 4 but only covered the frontend, so the team deployed on Kubernetes instead. | Sprint 4 retrospective ([HH-58]) |
| Microservices / hexagonal architecture | — | ❌ | Not done: the backend is a layered monolith (controller → service → repository). | — |

#### Agile

| Improvement | Jira | Degree | Detail | Evidence |
|---|---|---|---|---|
| All ceremonies every sprint | [HH-82] | ✅ | Daily, refinement, review/demo, retrospective, planning and Definition of Done check in Sprints 1 to 4, each with its minutes. | `.docx` minutes attached to the ceremony tasks of [HH-37] to [HH-59]; the Definition of Done checks have their result per NFR as a comment |
| Gitflow | [HH-83] | ✅ | `main` for releases, `develop` for integration, `task/*` and `feature/*` branches, squash-merged PRs with one approval. | PR history, [docs/GITHUB_SETUP.md](./docs/GITHUB_SETUP.md) |
| Jira | [HH-84] | ✅ | Backlog with epics, user stories with story points, sprints with goals, ceremony tasks per sprint. | Section 4 · [Jira board](https://edu-team-j0v8m15u.atlassian.net/jira/software/projects/HH/boards/4) |
| Confluence | [HH-84] | ✅ | Space "Hustle_Hards": product backlog with the PR of each story, improvements, architecture and ADRs, development and quality, deployment, way of working, and one page per sprint with the delivered PRs and the retrospective. | [Confluence space](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/overview) |
| Figma (wireframes, style guide) | [HH-85], [HH-86], [HH-87] | ✅ | Wireframes and the style guide were designed in Figma and implemented as the design system. | [Figma design file](https://www.figma.com/design/nf5pURJJrGFhQk6tZNSbrV/Protube-style?node-id=0-1&t=DLSaVc9aogPdgvXq-1) · [prototype](https://www.figma.com/proto/nf5pURJJrGFhQk6tZNSbrV/Protube-style?node-id=1-4&t=q5jvf6ZnJsqLXfEM-1) · [docs/DESIGN_SYSTEM.md](./docs/DESIGN_SYSTEM.md) |
| Miro and Discord | [HH-94] | ✅ | Miro for the architecture diagrams and Discord for the team communication, used in parallel with GitHub and Jira, without sending their notifications to Discord. The retrospectives are recorded in the minutes attached in Jira. The Miro link is an invitation to the board, so the professor gets access to it. | [Miro board](https://miro.com/welcomeonboard/NVkrZVVHSVdTUnlwTlhtaDIzaG91ZVl5T09WUzVxS2RvOURRUHdjZE8yUmkrYUtReW12SjUyQlZUSWRuQm9aMUhHS2dkdHhUUDk5YlFod2xBRmlIYjB4Y1lpYjRMOGg1clFWK3pFQUFtQTBPYWtMbzJsR2RWNnpPRjFab1lYRGxhWWluRVAxeXRuUUgwWDl3Mk1qRGVRPT0hdjE=?share_link_id=136235211753) |
| Good backlog | — | ✅ | User stories with acceptance criteria (REQUIREMENT.md), MoSCoW priority and Fibonacci estimates from planning poker. | Section 4 |

<img src="docs/images/jira/03-improvements.jpg" width="900" alt="Jira: improvement features of epics HH-69 and HH-88, all finished"/>

---

## 3. Kubernetes deployment on a Raspberry Pi

ProTube runs on a single-node **K3s** cluster on a **Raspberry Pi 4 Model B (4 GB RAM)** that boots from an
SSD, with **Debian GNU/Linux 13 (trixie), ARM64** and **K3s v1.37.2+k3s1**. The full step-by-step report is in
[docs/KUBERNETES_DEPLOYMENT.md](./docs/KUBERNETES_DEPLOYMENT.md); the manifests are in [k8s/](./k8s).

```text
Browser ──HTTPS──▶ Cloudflare Quick Tunnel (cloudflared pod)
                     │ http://frontend:8080
                     ▼
                   frontend (nginx: React SPA, proxies /api and /media)
                     │ http://backend:8080
                     ▼
                   backend (Spring Boot) ──▶ postgres (PVC postgres-data, 10 Gi)
                     │
                     └─ /data/videos ◀── hostPath /opt/protube/videos on the SSD (436 files, 1.8 GB)
```

### State of the cluster

Checked on 05/12/2026 with `kubectl` on the Pi:

```text
$ kubectl get nodes -o wide
NAME         STATUS   ROLES           AGE    VERSION        INTERNAL-IP     OS-IMAGE                       KERNEL-VERSION               CONTAINER-RUNTIME
raspberry2   Ready    control-plane   7d8h   v1.37.2+k3s1   192.168.1.151   Debian GNU/Linux 13 (trixie)   6.18.60+rpt-rpi-v8 (arm64)   containerd://2.3.7-k3s1

$ kubectl -n protube get deploy,svc,pvc
NAME                          READY   UP-TO-DATE   AVAILABLE   AGE
deployment.apps/backend       1/1     1            1           7d6h
deployment.apps/cloudflared   1/1     1            1           7d6h
deployment.apps/frontend      1/1     1            1           7d6h
deployment.apps/postgres      1/1     1            1           7d6h

NAME               TYPE        CLUSTER-IP     PORT(S)
service/backend    ClusterIP   10.43.114.41   8080/TCP
service/frontend   ClusterIP   10.43.54.172   8080/TCP
service/postgres   ClusterIP   10.43.67.168   5432/TCP

NAME                                  STATUS   CAPACITY   ACCESS MODES   STORAGECLASS
persistentvolumeclaim/postgres-data   Bound    10Gi       RWO            local-path

$ kubectl top nodes
NAME         CPU(cores)   CPU(%)   MEMORY(bytes)   MEMORY(%)
raspberry2   408m         10%      1979Mi          52%
```

The app served by the cluster, opened through the Cloudflare Quick Tunnel
(`https://<random>.trycloudflare.com`, a new URL every time the `cloudflared` pod starts):

<img src="docs/images/k8s/01-home-on-k3s.jpg" width="900" alt="ProTube home page served by the K3s cluster on the Raspberry Pi, through the Cloudflare tunnel"/>

<img src="docs/images/k8s/02-player-on-k3s.jpg" width="900" alt="A video playing on ProTube served by the K3s cluster on the Raspberry Pi"/>

The same deployment at the width of a phone (375 px, US-14), checked on 09/12/2026: home, video player and settings,
with no horizontal scroll:

<img src="docs/images/k8s/03-mobile-on-k3s.jpg" width="900" alt="ProTube on the Raspberry Pi at 375 px wide: home, video player and settings pages adapted to a phone"/>

When the app does not need to be public, the tunnel is turned off with
`kubectl -n protube scale deployment/cloudflared --replicas=0` (and back on with `--replicas=1`); the rest of the
cluster keeps running.

**Testing the Kubernetes deployment:** the tunnel URL changes, so it is not published here. To test the deployment on
the Raspberry Pi, send an email to mjimenezco@edu.tecnocampus.cat, who will reply as soon as possible with the current
link.

### Configuration

| File | Content |
|---|---|
| [k8s/namespace.yaml](./k8s/namespace.yaml) | Namespace `protube` |
| [k8s/protube.yaml](./k8s/protube.yaml) | The manifest applied on the Pi: Deployments and Services of `postgres`, `backend`, `frontend` and `cloudflared`, and the PVC of PostgreSQL |
| [k8s/configmap.example.yaml](./k8s/configmap.example.yaml) | Non-secret settings of the backend (`protube-config`): `prod` profile, local storage, no cache, store import |
| [k8s/secrets.example.yaml](./k8s/secrets.example.yaml) | Shape of the Secrets (`protube-secrets`, `cloudflared`) with placeholder values; the real ones are created on the cluster only |

Design decisions of the manifest:

* **Images built on the Pi** (ARM64) and imported into the containerd of K3s, hence `imagePullPolicy: Never`
  (`protube-backend:1.0.1`, `protube-frontend:1.0.1`; the frontend is built with `NGINX_CONFIG=docker/nginx.local.conf`
  because there is no S3 service).
* **Probes:** `pg_isready` for PostgreSQL; a TCP `startupProbe` of up to 10 minutes for the backend, because the
  first start imports the video store on a Raspberry Pi; HTTP `readinessProbe` for the frontend.
* **Resource requests and limits** on every container, so the four pods fit in 4 GB (the JVM uses
  `-XX:MaxRAMPercentage=60.0` of its 1 Gi limit).
* **No public Service or router port forwarding:** `cloudflared` opens an outbound tunnel to Cloudflare. A named tunnel
  needs a domain managed by Cloudflare, which the team does not have, so the deployment uses a Quick Tunnel whose
  `trycloudflare.com` URL changes when the pod restarts (the Google OAuth origin has to be updated then).
* **Persistence:** the PostgreSQL PVC (`local-path` StorageClass of K3s, on the SSD) and the video store as a
  `hostPath`. Backups of the database and the store are kept in `~/backups` on the Pi
  (`protube-2026-12-02.sql`, `videos-2026-12-02.tgz`, and the previous manifest `protube-k8s-1.0.0.yaml`).

### Deploying

```bash
kubectl apply -f k8s/namespace.yaml
kubectl -n protube apply -f k8s/configmap.yaml          # from configmap.example.yaml
kubectl -n protube create secret generic protube-secrets \
  --from-literal=ENV_PROTUBE_DB_PASS="$(openssl rand -hex 24)" \
  --from-literal=ENV_PROTUBE_JWT_SECRET="$(openssl rand -hex 32)"
kubectl -n protube create secret generic cloudflared --from-literal=TUNNEL_TOKEN=unused
kubectl -n protube apply -f k8s/protube.yaml
kubectl -n protube logs deployment/cloudflared | grep -oE 'https://[a-z0-9-]+\.trycloudflare\.com' | tail -1
```

### Limitations

* One node: the Raspberry Pi is a single point of failure (Docker Compose remains the alternative for grading).
* The Quick Tunnel URL is temporary and has no uptime guarantee (ask for the current one by email, see above).
* S3 and Redis are not deployed on the cluster; the media are served from the local folder.

---

## 4. Project management (Jira)

The project is managed in Jira (project **HH**, board 4) with Scrum: two-week sprints, one epic per MVP area plus
the epics of the setup, the ceremonies and the improvements, and one task per ceremony and sprint with its minutes
attached as `.docx`.

<img src="docs/images/jira/02-epics-done.jpg" width="900" alt="Jira: all epics finished"/>

### Sprints: dates and goals

The dates are the ones of the minutes (planning, review and retrospective of each sprint).

| Sprint | Dates | Goal | Story points committed (planning minutes) |
|---|---|---|---|
| Sprint 0 | 28/09 – 11/10 | Set up the repository, the tooling, the video store and the development environment on the computer of every team member. | Setup tasks, not estimated |
| Sprint 1 | 12/10 – 26/10 | A visitor can register, log in, browse and search the video catalog, the app runs with Docker Compose, and the UI has wireframes and a style guide. | 16 |
| Sprint 2 | 21/10 – 04/11 | Play a video with its details, sign in with Google, and align the whole frontend with the style guide. | 15 |
| Sprint 3 | 04/11 – 18/11 | An authenticated user can upload a video, edit its metadata, comment on it and see its analytics: closes the content block of the MVP. | 35 |
| Sprint 4 | 18/11 – 02/12 | Get ProTube ready to deliver: usable on phones and accessible, with the API and the design documented, and deployed. | 13 (improvements optional) |
| Sprint 5 | 03/12 – 11/12 | Fix the gaps found in the final audit and deliver ProTube to `main` with all the documentation up to date and the app deployed and reachable for grading. | Audit corrections and engineering tasks, not estimated: 27 issues, all done |

Confluence page of each sprint (delivered PRs and retrospective): [Sprint 0](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9863336/Sprint+0+Setup) ·
[Sprint 1](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/10027009/Sprint+1+Authentication+catalog+and+search) ·
[Sprint 2](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9830454/Sprint+2+Playback+Google+sign-in+and+style+guide) ·
[Sprint 3](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9994268/Sprint+3+Content+block+of+the+MVP) ·
[Sprint 4](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9961570/Sprint+4+Ready+to+deliver) ·
[Sprint 5](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9961628/Sprint+5+Final+delivery)

Notes on the history of the board:

* **Sprint 2 overlaps Sprint 1** (21/10 to 26/10), as recorded in the minutes.
* Stories that were carried over (US-01, US-02, US-03) appear in several sprints, so the velocity chart of Jira counts
  their points only in the sprint where they were closed. The committed points above come from the planning
  minutes; what each sprint actually delivered (merged PRs, from the git history) is on its Confluence page.
* **Story points:** user stories and the group extensions were estimated with planning poker (Fibonacci). The NFR
  tasks are part of the Definition of Done ("verified every sprint, not tracked as one-off stories", REQUIREMENT.md)
  and are not estimated; most improvements of HH-69 were planned as optional work without points, as recorded in the
  Sprint 4 retrospective.
* Issues **HH-34, HH-80, HH-81 and HH-96** were deleted (HH-80/HH-96 were the first deployment tickets, replaced by
  HH-79).
* The setup tasks of Sprint 0 (HH-20, HH-25, HH-26, HH-28 to HH-35) have no assignee on purpose: every member did them
  on their own computer.

### Ceremonies

| Ceremony | Frequency | Evidence |
|---|---|---|
| Daily standup | Every working day | [HH-37], [HH-43], [HH-49], [HH-55] |
| Refinement / grooming with planning poker | Once per sprint | [HH-38], [HH-44], [HH-50], [HH-56] |
| Sprint review / demo | End of each sprint | [HH-39], [HH-45], [HH-51], [HH-57], [HH-126] |
| Retrospective (Start · Stop · Continue, with voting) | End of each sprint | [HH-40], [HH-46], [HH-52], [HH-58], [HH-127] |
| Sprint planning | End of each sprint | [HH-41], [HH-47], [HH-53], [HH-59] |
| Definition of Done check (NFRs) | End of each sprint | [HH-42], [HH-48], [HH-54], [HH-60], [HH-128] (result per NFR as a comment on each task) |

The result of each Definition of Done check (HH-42, HH-48, HH-54, HH-60, HH-128) is a comment on its task, checking
every NFR against the state of `develop` at the end of the sprint. NFR-02 (E2E tests)
was not met in Sprints 1 and 2: the Playwright suite arrived in Sprint 3 (#43, #49). The dev profile used H2 until
Sprint 4 (#70), while the delivered app (prod profile) always used PostgreSQL.

Every retrospective produces action points with an owner and a target sprint; they are copied as a comment on the
retrospective task, and the next retrospective checks them. The only open one, versioning the Kubernetes manifest
(Sprint 4), is HH-97, delivered with this document ([k8s/](./k8s), PR #86) and closed.

Sprint 5 holds the work merged after the release of Sprint 3.1 (#83): every PR merged into `develop` from #85 to #107 has its issue (HH-97 and
HH-99 to HH-125, each with a comment that links its PR), plus the ceremony tasks HH-126 to HH-128. The
[Confluence page of Sprint 5](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9961628/Sprint+5+Final+delivery)
lists the PR, merge date and issue of each change.

<img src="docs/images/jira/01-sprint-5-backlog.jpg" width="900" alt="Jira: Sprint 5 Final delivery started, with its goal and 27 issues, the work merged from PR 85 to PR 107"/>

---

## 5. Requirements verified outside the code

Some acceptance criteria of the NFRs in [REQUIREMENT.md](./REQUIREMENT.md) depend on how the repository, the
environment or the team work, not on the code. This is how each one is met.

### NFR-01: data survives a restart

PostgreSQL keeps its data in the named volume `postgres_data` of `compose.yaml`, outside the container, and the media
files are kept in the `s3_data` volume (or in the store folder with local storage). Users, videos, comments, ratings,
favourites and subscriptions are still there after `docker compose down` and `docker compose up -d`, or after a
restart of the machine; only `docker compose down -v` deletes the volumes. The Kubernetes deployment does the same
with a PersistentVolumeClaim (section 3).

### NFR-03: a clean machine with Docker only

`docker compose up -d --build` starts the whole application (PostgreSQL, SeaweedFS, Redis, backend and frontend)
without any other step: every variable of `compose.yaml` has a default, so the `.env` file is optional, and the
database schema and the S3 bucket are created on startup. The catalog is not empty either: without a store of your
own, the six sample videos versioned in `samples/videos` are imported, and restarting never duplicates them (Jira
HH-106). `.env` only overrides the defaults (for example to enable "Sign in with Google" or to use the full catalog of
the videoGrabber). Checked with a fresh `git clone` in an empty folder, without `.env`: `docker compose up -d --build`,
then the home page lists the sample videos and they play.

### NFR-04: pull requests checked before merging

`main` and `develop` are protected by the repository ruleset `protect-main-develop` (repository level, enforced):
changes only through a pull request with one approving review (also of the last push) and with the CI jobs
`build-and-test` and `e2e` passed (required status checks), squash merge only, no force pushes and no deletions.
**Copilot code review** is requested automatically on every pull request by the ruleset ("Automatically request
Copilot code review"). On the first repository, owned by Albert Vega, it had to be turned off because GitHub banned
his account for using it; the team discussed it with the professor and agreed to move the repository to the account of
Marc Jiménez Comí, where it is now and where Copilot review is active again.
A pull request with a failing or unfinished CI cannot be merged: GitHub
refuses the squash merge with "Repository rule violations found" until the required checks pass, even after the
approval (PR #107, while `build-and-test` was still running):

<img src="docs/images/github/03-pr-blocked-until-ci.jpg" width="300" alt="Pull request 107 approved but not mergeable: Repository rule violations found, required status check build-and-test is in progress"/>

<img src="docs/images/github/01-ruleset-main-develop.jpg" width="460" alt="GitHub ruleset protect-main-develop on main and develop: pull request with one approval, required status checks build-and-test and e2e, squash merge only, no force pushes and no deletions"/>

The CI of `.github/workflows/main.yml` runs on every pull request to `develop` and `main` (build, unit tests with
coverage, lint, format check, E2E and SonarCloud), and its result and the approval are shown on the pull request
before it is merged:

<img src="docs/images/github/02-pr-checks-and-approval.jpg" width="900" alt="Pull request 82: SonarCloud quality gate passed, approval of a teammate and the three checks passed before the merge into develop"/>

### NFR-05: coverage tracked every sprint

The build fails below 90% coverage on both apps (JaCoCo in `backend/pom.xml`, `coverageThreshold` in
`frontend/jest.config.ts`), so the coverage cannot regress without the CI failing. The minimum of every sprint is
recorded in the Definition of Done checks (section 4). Coverage on 09/12/2026, from `mvn clean verify -Pcoverage` and
`npm run test`:

| App | Instructions / statements | Branches | Lines | Methods / functions |
|---|---|---|---|---|
| Backend (JaCoCo) | 99% (35 of 6,175 missed) | 94% (14 of 258 missed) | 99.2% (10 of 1,193 missed) | 98.2% (8 of 444 missed) |
| Frontend (Jest, 477 tests) | 98.24% | 91.75% | 99.06% | 97.87% |

<img src="docs/images/coverage/01-backend-jacoco.jpg" width="900" alt="JaCoCo coverage report of the backend"/>

<img src="docs/images/coverage/02-frontend-jest.jpg" width="900" alt="Jest coverage report of the frontend: 98.24% statements, 91.75% branches, 97.87% functions, 99.06% lines"/>

### Code quality: local SonarQube

The free plan of SonarCloud limits the analysis of the CI, so the team also analyses `develop` with the SonarQube
Community of the `sonar` profile of `compose.yaml`, after the backend and frontend tests (commands in
[DEVELOPMENT.md](./DEVELOPMENT.md)). Analysis of 11/12/2026, new code since 30/11/2026 (13k lines of code): 0 new
issues, 0 accepted issues, 99.3% coverage on 208 new lines to cover (the quality gate asks for 80% or more), 0.07%
duplications (3% or less) and 0 security hotspots.

<img src="docs/images/sonarqube/01-local-sonarqube-develop.jpg" width="900" alt="Local SonarQube, project ProTube, new code since 30/11/2026: 0 new issues, 0 accepted issues, 99.3% coverage, 0.07% duplications, 0 security hotspots"/>

The SonarQube container starts with the user `admin` and the password `admin`, and asks for a new one at the first
login, so its credentials are never in the repository. The SonarCloud quality gate is shown on every pull request,
but it is not one of the required checks of the ruleset (section NFR-04): what blocks the merge are `build-and-test`
and `e2e`.

### NFR-06 and NFR-07: AI configuration and prompts approved by the team

The team agreed that the review of a pull request is the approval of its prompt or AI configuration: the prompt
file is committed in the same pull request as what it generated, and the ruleset above does not let it reach
`develop` without the approval of a teammate. Every file of [prompts/](./prompts/README.md) records the pull request
that approved it and its reviewers (`Approved on` and `Approved by`); the shared AI configuration (`AGENTS.md`,
`CLAUDE.md`, `.claude/`) was approved the same way in PR #20 (`prompts/02-ai-configuration.md`), and later changes to
it go through a pull request too (AGENTS.md, "AI usage"). AI-assisted commits cite their prompt
(`AI-assisted: prompts/...`).

---

## 6. Content outside the repository

Everything the team produced outside this repository, and where to open it. Checked on 11/12/2026 against every issue
of the Jira project (attachments, links and comments) and every page of the Confluence space.

### Jira (project HH, board 4)

| Content | Where |
|---|---|
| Backlog, epics, user stories with acceptance criteria and story points, sprints with their goals | [Board](https://edu-team-j0v8m15u.atlassian.net/jira/software/projects/HH/boards/4) · [backlog](https://edu-team-j0v8m15u.atlassian.net/jira/software/projects/HH/boards/4/backlog) |
| Minutes of Sprint 1 (`.docx`): daily, refinement, review/demo, retrospective, planning of Sprint 2 | [HH-37], [HH-38], [HH-39], [HH-40], [HH-41] |
| Minutes of Sprint 2 | [HH-43], [HH-44], [HH-45], [HH-46], [HH-47] |
| Minutes of Sprint 3 | [HH-49], [HH-50], [HH-51], [HH-52], [HH-53] |
| Minutes of Sprint 4, with the planning of the final delivery (Sprint 5) | [HH-55], [HH-56], [HH-57], [HH-58], [HH-59] |
| Definition of Done checks: result per NFR as a comment | [HH-42], [HH-48], [HH-54], [HH-60], [HH-128] |
| Minutes of Sprint 5: review and retrospective | [HH-126], [HH-127] |
| Style guide exported from Figma (`Protube_GuiaEstil.pdf`) and links to the Figma file and prototype | [HH-86], [HH-87] |
| Link to the Miro board | [HH-94] |
| The PR that delivered each issue of Sprint 5 (comment on the issue) | HH-97, HH-99 to HH-125 |

Sprint 0 (setup) has no ceremony tasks in Jira, so it has no minutes.

### Confluence (space "Hustle_Hards")

| Page | Content |
|---|---|
| [ProTube — Hustle Hards](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/overview) | Start page of the space, with the links to the rest |
| [Product backlog and MVP status](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9928705/Product+backlog+and+MVP+status) | Every story and NFR with its Jira issue, PRs, status and E2E spec |
| [Improvements and degree of achievement](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9961473/Improvements+and+degree+of+achievement) | Same as section 2, with the owner of each improvement |
| [Architecture](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9961543/Architecture) | Layers, cross-cutting decisions and the ADRs |
| [Development and quality](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9830402/Development+and+quality) | Commands, environment variables, quality gates and E2E specs |
| [Deployment](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9994241/Deployment) | Kubernetes deployment on the Raspberry Pi, with screenshots |
| [Way of working](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9830432/Way+of+working) | How the team works and the tools it uses |
| [Sprints](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9928777/Sprints) | Dates, goals and committed points of every sprint |
| Sprint pages | [Sprint 0](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9863336/Sprint+0+Setup) · [Sprint 1](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/10027009/Sprint+1+Authentication+catalog+and+search) · [Sprint 2](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9830454/Sprint+2+Playback+Google+sign-in+and+style+guide) · [Sprint 3](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9994268/Sprint+3+Content+block+of+the+MVP) · [Sprint 4](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9961570/Sprint+4+Ready+to+deliver) · [Sprint 5](https://edu-team-j0v8m15u.atlassian.net/wiki/spaces/H/pages/9961628/Sprint+5+Final+delivery): delivered PRs and retrospective |

### Other tools

| Tool | Content | Access |
|---|---|---|
| Figma | Wireframes and style guide: [design file](https://www.figma.com/design/nf5pURJJrGFhQk6tZNSbrV/Protube-style?node-id=0-1&t=DLSaVc9aogPdgvXq-1) · [prototype](https://www.figma.com/proto/nf5pURJJrGFhQk6tZNSbrV/Protube-style?node-id=1-4&t=q5jvf6ZnJsqLXfEM-1) | Link; PDF copy in [HH-86] |
| Miro | [Architecture diagrams](https://miro.com/welcomeonboard/NVkrZVVHSVdTUnlwTlhtaDIzaG91ZVl5T09WUzVxS2RvOURRUHdjZE8yUmkrYUtReW12SjUyQlZUSWRuQm9aMUhHS2dkdHhUUDk5YlFod2xBRmlIYjB4Y1lpYjRMOGg1clFWK3pFQUFtQTBPYWtMbzJsR2RWNnpPRjFab1lYRGxhWWluRVAxeXRuUUgwWDl3Mk1qRGVRPT0hdjE=?share_link_id=136235211753) | Invitation link, which gives the professor access to the board |
| GitHub | [Repository](https://github.com/mjimenezco10/LSII_Hustrle_Hards), pull requests with their reviews, the ruleset `protect-main-develop` and the CI runs with the coverage and E2E reports as artifacts | Repository link |
| SonarCloud | [Public project](https://sonarcloud.io/summary/overall?id=mjimenezco10_LSII_Hustrle_Hards&branch=develop) (automatic analysis and quality gate of every PR); CI analysis with coverage in `VegaAlbert_LSII_Hustrle_Hards` | Public link; the second only with the account of Albert Vega |
| SonarQube (local) | Analysis with coverage, screenshot in section 5 | Each member's machine (`docker compose --profile sonar`) |
| Kubernetes (Raspberry Pi) | The deployed app, section 3 | Temporary URL, by email on request |
| Google Cloud | OAuth client of "Sign in with Google" | Client id by email |
| Discord | Team communication | Private team group, not shared |

---


[HH-37]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-37
[HH-38]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-38
[HH-39]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-39
[HH-40]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-40
[HH-41]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-41
[HH-42]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-42
[HH-43]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-43
[HH-44]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-44
[HH-45]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-45
[HH-46]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-46
[HH-47]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-47
[HH-48]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-48
[HH-49]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-49
[HH-50]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-50
[HH-51]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-51
[HH-52]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-52
[HH-53]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-53
[HH-54]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-54
[HH-55]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-55
[HH-56]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-56
[HH-57]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-57
[HH-58]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-58
[HH-59]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-59
[HH-60]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-60
[HH-70]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-70
[HH-71]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-71
[HH-72]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-72
[HH-73]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-73
[HH-74]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-74
[HH-75]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-75
[HH-76]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-76
[HH-77]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-77
[HH-78]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-78
[HH-79]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-79
[HH-82]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-82
[HH-83]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-83
[HH-84]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-84
[HH-85]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-85
[HH-86]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-86
[HH-87]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-87
[HH-89]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-89
[HH-90]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-90
[HH-91]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-91
[HH-92]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-92
[HH-93]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-93
[HH-94]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-94
[HH-116]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-116
[HH-125]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-125
[HH-126]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-126
[HH-127]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-127
[HH-128]: https://edu-team-j0v8m15u.atlassian.net/browse/HH-128
