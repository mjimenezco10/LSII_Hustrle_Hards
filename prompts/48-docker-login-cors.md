# Login behind nginx rejected by CORS

**Approved on:** 2026-12-11
**Approved by:** PR "fix(docker): same-origin API calls behind nginx and tunnels"
**Used for:** debugging a request that works with curl but fails from the browser behind the Docker nginx proxy

## Prompt

Logging in on the Docker app (http://localhost:8080) shows "Unexpected error. Try again", while the same request with
curl works. Find the cause in the nginx and backend logs and fix it so the app works on localhost:8080 and behind a
Cloudflare tunnel (https), without allowing other origins:

- Compare a request with and without the browser's `Origin` header, then with `Origin` with and without the port.
- nginx must forward what the browser used (host with port, scheme, port) and the backend must apply it, so Spring's
  same-origin check passes; `pro_tube.cors.allowed-origins` stays as it is.
- Test it on a real Tomcat (random port), with the headers nginx sends: Docker origin, tunnel origin, another site.
- Validate both nginx configs with `nginx -t`, rebuild the Docker app and repeat the checks with curl.

## Notes

- Cause: nginx sent `Host: $host` (no port) and `X-Forwarded-Proto: http`, so the backend saw `http://localhost` and
  rejected `Origin: http://localhost:8080` (403 since the exact CORS origins of #76).
- `server.forward-headers-strategy=native` makes Tomcat's RemoteIpValve apply `X-Forwarded-Proto` and
  `X-Forwarded-Port`. With `X-Forwarded-Proto` but no port header it assumes 80/443, so nginx sends the port too.
- Repeated failed attempts also hit the nginx rate limit on `/api/auth/*` (10 per minute, 429).
