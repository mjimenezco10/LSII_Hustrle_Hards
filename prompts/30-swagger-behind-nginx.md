# Swagger UI behind nginx

**Approved on:** PENDING — proposed in the PR of branch `fix/swagger-behind-nginx`
**Approved by:** PENDING team review
**Used for:** serving Swagger UI and the OpenAPI description through the nginx of the Docker app (and a tunnel)

## Prompt

The prompt was written in Catalan and is kept verbatim below (NFR-07 asks to preserve the exact prompt). The link was
a Cloudflare tunnel to the Docker app. Summary in English: "<tunnel URL> how do I see Swagger?".

```text
https://<tunnel>.trycloudflare.com com miro el swagger?
```

## Notes

* nginx only proxied `/api/` and `/media/` to the backend; `/swagger-ui*` and `/v3/api-docs` fell back to the SPA and
  answered `index.html`. Both `nginx.conf` and `nginx.local.conf` now proxy them.
* Behind a proxy or tunnel the backend sees `http` and the internal host. A relative OpenAPI server (`/`) makes
  "Try it out" call the host of the page, and `server.tomcat.use-relative-redirects=true` keeps
  `/swagger-ui.html` → `/swagger-ui/index.html` on that host and scheme.
