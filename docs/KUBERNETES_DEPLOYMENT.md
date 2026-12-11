# ProTube Kubernetes Deployment on Raspberry Pi

## Overview

This document records the ProTube deployment on a Raspberry Pi 4 with 4 GB of RAM. The Raspberry Pi boots from an SSD, runs a single-node K3s cluster, and stores the video files and PostgreSQL data on that SSD. Cloudflare Quick Tunnel provides temporary public access without router port forwarding or a purchased domain.

The deployment was verified on 28 November 2026.

## Deployed source and images

At the time of deployment, the repository on the Raspberry Pi was on branch `develop` at commit `43982a2`:

```text
feat(storage): observer for unused media files and design pattern ADRs (HH-93) (#73)
```

The images were built on the Raspberry Pi for ARM64 and imported into K3s's containerd image store:

- `protube-backend:1.0.0`
- `protube-frontend:1.0.0`

This deployment uses local file storage and does not run S3/SeaweedFS. The standard `frontend/docker/nginx.conf` includes the `/storage/` proxy route for the Docker Compose S3 setup. The Kubernetes frontend image uses the committed local-storage variant, `frontend/docker/nginx.local.conf`, which omits that route so Nginx does not try to resolve a missing `s3` service. Select it at build time with `--build-arg NGINX_CONFIG=docker/nginx.local.conf`. The Kubernetes deployment itself is defined in [`k8s/`](../k8s) (a copy of `~/protube-k8s.yaml` on the Pi).

## Architecture

```text
Browser
  │ HTTPS
  ▼
Cloudflare Quick Tunnel
(cloudflared pod)
  │ HTTP to frontend:8080 over the Kubernetes service network
  ▼
Frontend service and pod
(Nginx serves the React SPA and proxies /api and /media)
  │ HTTP to backend:8080
  ▼
Backend service and pod
(Spring Boot 3.3, Java 21)
  ├── PostgreSQL service and pod
  └── /data/videos in the container
      backed by /opt/protube/videos on the Raspberry Pi
```

All four workloads run on one K3s node in the `protube` namespace:

| Workload | Image / role | Persistence and configuration |
|---|---|---|
| `frontend` | `protube-frontend:1.0.0`; Nginx and the built React app | ClusterIP service on port 8080 |
| `backend` | `protube-backend:1.0.0`; Spring Boot API | ClusterIP service on port 8080; host directory `/opt/protube/videos` mounted at `/data/videos` |
| `postgres` | `postgres:16` | PVC `postgres-data`, requesting 10 Gi |
| `cloudflared` | `cloudflare/cloudflared:latest` | Quick Tunnel forwards to `http://frontend:8080` |

No public Kubernetes Service or router port forwarding is required. Cloudflared makes an outbound connection to Cloudflare and forwards requests to the frontend service inside K3s.

## Raspberry Pi and K3s

- **Hardware:** Raspberry Pi 4, 4 GB RAM.
- **Operating system:** Debian GNU/Linux 13 (Trixie), ARM64.
- **Root filesystem:** `/dev/sda2`, mounted at `/` from the SSD.
- **Memory cgroup:** enabled; `/sys/fs/cgroup/cgroup.controllers` included `memory`.
- **Kubernetes:** K3s single-node cluster; node `raspberry2` reported `Ready`.
- **Default StorageClass:** `local-path`.

Docker was installed on the Pi to build the images. K3s runs the workloads using its own containerd runtime, so the locally built images were explicitly imported:

```bash
sudo docker save protube-backend:1.0.0 | sudo k3s ctr images import -
sudo docker save protube-frontend:1.0.0 | sudo k3s ctr images import -
sudo k3s ctr images list | grep protube
```

The Kubernetes Deployments use `imagePullPolicy: Never` for those locally imported application images.

## Video and database storage

The video store is at `/opt/protube/videos` on the SSD. It was copied from the development Mac with `scp`. The directory contains MP4 video files, WebP thumbnails, and JSON metadata. Some temporary videoGrabber files were also present.

The backend mounts the host directory into the container:

```yaml
volumes:
  - name: videos
    hostPath:
      path: /opt/protube/videos
      type: Directory
```

The corresponding mount path is `/data/videos`, and `ENV_PROTUBE_STORE_DIR` is set to `/data/videos/` (including the trailing slash). `ENV_PROTUBE_LOAD_INITIAL_DATA=true` imports valid store entries on backend startup. Entries that have invalid metadata or are missing required video/thumbnail files are skipped by the importer.

PostgreSQL data is stored in the `postgres-data` PVC, provisioned by K3s's `local-path` StorageClass. Since the Pi's root filesystem is on the SSD, the local-path data is also stored on the SSD. The PVC has a requested capacity of 10 Gi.

The application uses local media storage (`ENV_PROTUBE_STORAGE=local`) and disables caching (`ENV_PROTUBE_CACHE=none`). S3/SeaweedFS and Redis are not deployed.

The PVC survives pod restarts but is not a backup. A disk failure can lose both the database and video files. Back up the PostgreSQL data and `/opt/protube/videos` to a separate device or remote location. Do not delete the PVC as part of a routine deployment update.

## Kubernetes configuration and secrets

Resources were created in the `protube` namespace. The `protube-config` ConfigMap contains non-secret settings, including:

- Spring production profile.
- PostgreSQL service host and database name.
- Local media storage and disabled cache.
- Initial video-store import enabled.
- JVM memory sizing via `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=60.0`.
- Google OAuth Client ID, added after initial deployment.

The `protube-secrets` Secret contains randomly generated PostgreSQL and JWT secrets. The `cloudflared` Secret was created for the named tunnel initially; after switching the Deployment to Quick Tunnel mode, the tunnel token is not used by its command arguments.

Do not commit Kubernetes Secrets, Cloudflare tokens, Google client secrets, or other credentials to the repository. The Google OAuth integration uses the public Client ID in the backend configuration; it does not require the OAuth client secret in ProTube.

## Cloudflare access

A named Cloudflare Tunnel was initially created, but the available DuckDNS hostname was not a Cloudflare-managed zone and could not be used as a hostname for the named tunnel route. A published route was briefly configured in the Cloudflare dashboard, but it did not provide working DNS for the DuckDNS hostname.

The `cloudflared` Deployment was therefore changed to run a Quick Tunnel with:

```text
cloudflared tunnel --no-autoupdate --url http://frontend:8080
```

At verification time, Cloudflare generated a temporary `trycloudflare.com` URL and ProTube was reachable through it. The URL is ephemeral and may change when the `cloudflared` pod is recreated. Retrieve the current URL from the pod logs:

```bash
sudo k3s kubectl -n protube logs deployment/cloudflared \
  | grep -oE 'https://[a-z0-9-]+\.trycloudflare\.com' \
  | tail -1
```

Quick Tunnels are intended for experimentation and do not provide an uptime guarantee or a permanent hostname. For a stable hostname with a named Tunnel, use a domain managed in Cloudflare and configure a published application route to `http://frontend:8080`.

## Google OAuth

The Google OAuth JavaScript origin was configured for the Quick Tunnel URL that was active during setup. The Client ID was added to the `protube-config` ConfigMap as `ENV_PROTUBE_GOOGLE_CLIENT_ID`, then the backend Deployment was restarted.

The frontend retrieves the configured Client ID from the backend using `GET /api/auth/google/config`. If the Quick Tunnel URL changes, update the authorized JavaScript origin in Google Cloud Console to match the new HTTPS hostname. A stable named-tunnel hostname avoids updating this setting whenever the Quick Tunnel URL changes.

## Deployment and verification

The principal Kubernetes resources are applied from the versioned manifest ([`k8s/protube.yaml`](../k8s/protube.yaml), the same as `~/protube-k8s.yaml` on the Pi), after the namespace, the ConfigMap and the Secrets:

```bash
sudo k3s kubectl apply -n protube -f k8s/protube.yaml
sudo k3s kubectl -n protube get pods
```

The successful final state had the `backend`, `frontend`, `postgres`, and `cloudflared` pods running and ready. The ProTube site was opened through the generated Quick Tunnel URL, and Google sign-in was confirmed to work.

Useful status and diagnostics commands:

```bash
sudo k3s kubectl get nodes
sudo k3s kubectl -n protube get pods
sudo k3s kubectl -n protube get pvc
sudo k3s kubectl -n protube logs deployment/backend --tail=100
sudo k3s kubectl -n protube logs deployment/frontend --tail=100
sudo k3s kubectl -n protube logs deployment/cloudflared --tail=100
```

## Updating the deployment

K3s does not automatically rebuild or deploy new repository commits. The running pods use the local images built on the Pi. Updating the repository alone does not change the running application.

The Pi repository was on `develop` at the deployment commit listed above. The deployment has not been switched to `main`. Before updating from another branch:

1. Back up PostgreSQL and `/opt/protube/videos`.
2. Select the local-storage Nginx configuration when rebuilding the frontend: `--build-arg NGINX_CONFIG=docker/nginx.local.conf`.
3. Check out and update the intended branch only after resolving local changes.
4. Rebuild the backend and frontend images on the Pi with new version tags.
5. Import the images into K3s containerd.
6. Update the image references in the Kubernetes manifest and apply it.
7. Verify pod readiness, application behavior, and the current Cloudflare URL.

Example build and import commands (replace the tag with the release identifier being deployed):

```bash
cd ~/LSII_Hustrle_Hards
sudo docker build -t protube-backend:1.0.1 ./backend
sudo docker build --build-arg NGINX_CONFIG=docker/nginx.local.conf \
  -t protube-frontend:1.0.1 ./frontend
sudo docker save protube-backend:1.0.1 | sudo k3s ctr images import -
sudo docker save protube-frontend:1.0.1 | sudo k3s ctr images import -
```

Before applying a manifest with new image tags, change the backend and frontend `image` values to those tags. Do not delete the PostgreSQL PVC or the host video directory during an application update.

### First update to a version with Flyway

The versions with the folder `backend/src/main/resources/db/migration` change the schema with Flyway migrations instead of Hibernate
([ADR 0006](./adr/0006-flyway-migrations.md)). The database of the Pi was created before that: on the first start Flyway
marks it as being at V1 and runs V2, which adds `users.token_version` if it is missing. No data is deleted. In addition
to the steps above:

1. Back up the database first and check that the file is not empty:
   ```bash
   sudo k3s kubectl -n protube exec deployment/postgres -- pg_dump -U protube protube > protube-before-flyway.sql
   ```
2. Remove the old override from the ConfigMap; with it Hibernate would keep changing the schema on its own. Remove the
   same line from your copy of `configmap.yaml`:
   ```bash
   sudo k3s kubectl -n protube patch configmap protube-config --type=json \
     -p '[{"op":"remove","path":"/data/SPRING_JPA_HIBERNATE_DDL_AUTO"}]'
   ```
3. Check that the only column missing in the tables of the Pi, compared with `V1__initial_schema.sql`, is
   `users.token_version`, the one V2 adds. This only reads:
   ```bash
   sudo k3s kubectl -n protube exec deployment/postgres -- pg_dump -U protube --schema-only protube
   ```
4. Apply the manifest with the new image tags, wait for the new pod and check the migration:
   ```bash
   sudo k3s kubectl -n protube rollout status deployment/backend --timeout=10m
   sudo k3s kubectl -n protube logs deployment/backend | grep -i -E "flyway|migrat|baselin|Schema-validation"
   sudo k3s kubectl -n protube exec deployment/postgres -- psql -U protube -d protube \
     -c "select version, type, success from flyway_schema_history"
   ```
   Expected: version 1 with type `BASELINE` and version 2 with type `SQL`, both successful.

If the backend does not start, the data is still there: save the log of the failing pod first, and then go back to the
previous image, which ignores the `flyway_schema_history` table and the new column.

## Limitations and operational notes

- This is a single-node cluster; the Raspberry Pi is a single point of failure.
- The Pi is intended for a demonstration or light usage, not high traffic.
- Quick Tunnel hostnames are temporary and have no uptime guarantee.
- Local-path storage is tied to this node and SSD.
- Backups must be stored separately from the Pi.
- The deployment manifest applied on the Pi (`~/protube-k8s.yaml`) is versioned in [`k8s/protube.yaml`](../k8s/protube.yaml), with the namespace and examples of the ConfigMap and the Secrets (no real values).
- The frontend image must be built with `NGINX_CONFIG=docker/nginx.local.conf` for this local-storage Kubernetes deployment. The default configuration remains intended for the S3-backed Docker Compose deployment.
