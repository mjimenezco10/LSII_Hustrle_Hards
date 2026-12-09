# Containerized delivery with Docker Compose

**Approved on:** 2026-10-21 (review of [PR #26](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/26), squash-merged into `develop`)
**Approved by:** @jriberaif in [PR #26](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/26)
**Used for:** containerizing the full application (backend, frontend, database) with Docker Compose

## Prompt

Del REQUIREMENT.md he d'implementar aquesta funcionalitat:

NFR-03: Containerized delivery
Requirement: The application must be delivered using containerization (e.g. docker-compose).

Acceptance criteria

Given a clean machine with Docker installed, when docker-compose up (or equivalent) is run, then the full
application (backend, frontend, database) starts and is usable without manual setup steps.
Priority: Must have

No facis el commit

## Notes

Produced `compose.yaml`, `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/docker/nginx.conf`, both
`.dockerignore` files and the Docker Compose section in `DEVELOPMENT.md`.
