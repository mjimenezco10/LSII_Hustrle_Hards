# ADR 0005 — Proxy: the cache of the video pages with Spring Cache

**Status:** Accepted (Jira HH-117; records the cache of HH-77)

## Context

`GET /api/videos` (the home list, US-04, and the search, US-08) is the most frequent request of the app: every visit
to the home page and every search reads a page of videos from PostgreSQL, and the search ranks every word with
`ILIKE` queries. Its pages change only when a video is uploaded, edited or loses its uploader, so most reads return the
same data. The README improvement "Use of a caching system" asks for Redis or similar. The cache had to be optional
(development, the tests and the Kubernetes deployment run without Redis) and the service logic should not change.
REQUIREMENT.md has no performance NFR: the goal is to avoid repeated work, not a measured target.

## Decision

Apply the **Proxy** pattern through Spring Cache:

* **Subject**: `VideoService.searchVideos(query, page, size)`, annotated with `@Cacheable(cacheNames =
  VIDEO_PAGES_CACHE, key = "#page + ':' + #size + ':' + (#query == null ? '' : #query.trim())")`. A blank query shares
  the key of the plain list.
* **Proxy**: `@EnableCaching` (in `CacheConfig`) makes Spring wrap the `VideoService` bean in an AOP proxy. A call
  from `VideosController` goes to the proxy, which returns the cached page if the key exists and only calls the real
  method when it does not, storing its result. The service does not know the cache exists.
* **Invalidation**: `@CacheEvict(cacheNames = VIDEO_PAGES_CACHE, allEntries = true)` on every change to what a page
  shows: `VideoService.updateVideo`, `VideoUploadService.upload`, `VideoDeletionService.deleteVideo`,
  `AccountService.changeUsername` (the author of the uploads) and `AccountDeletionService.deleteAccount`.
  `AppStartupRunner` also clears it on startup, because Redis keeps the pages while the backend restarts.
* **Where the pages live**: `spring.cache.type` (`ENV_PROTUBE_CACHE`) picks the `CacheManager`: `none` (default,
  nothing cached) or `redis` (the `redis` service of `compose.yaml`). `CacheConfig` sets the TTL
  (`pro_tube.cache.ttl-minutes`), the `protube:` prefix, JSON of the exact page type, and a `LoggingCacheErrorHandler`
  so a Redis failure only logs and reads the database.
* `@EnableCaching(order = Ordered.LOWEST_PRECEDENCE - 1)` puts the cache advice outside `@Transactional`: a page is
  evicted after the change is committed, and a cache hit opens no database transaction.

## Alternatives considered

* **A manual cache inside `VideoService`** (read Redis, else query and store): mixes cache code with the business
  logic in every method and every eviction, and ties the service to Redis.
* **HTTP caching** (`Cache-Control`, `ETag`): saves the transfer, not the query; the backend would still have to build
  the page to compute the ETag, and the browser would keep stale pages after an upload with no way to evict them.
* **A cache in the frontend**: only helps one browser, and every visitor would still query the database once.

## Consequences

* Caching or not is configuration: switching `none`/`redis` needs no code change, since the services only see Spring's
  `CacheManager`.
* Every service that changes what a page shows must evict it (rule of AGENTS.md); `allEntries` is simple and safe
  because the pages of all searches depend on the same videos. A forgotten eviction would show old data until the TTL
  (10 minutes by default) ends.
* Views, ratings and comments are not in the list, so they do not evict anything.
* A call inside the same class does not go through the proxy: `searchVideos` calls `getVideos(page, size)` for a blank
  query, and that call is never intercepted. That is why the annotation is on `searchVideos`, the method the controller
  calls, and not on `getVideos`.

## Tests

`CacheConfigTest` (Redis errors are logged, TTL and prefix, a page stored as JSON and read back with its type),
`VideoPagesCacheTest` (against a throwaway Redis with Testcontainers: the list is served from Redis until a video is
edited, a rejected edit keeps the pages, searches are cached per trimmed query, page and size, deleting a video,
renaming the uploader and deleting the account evict them) and `VideoPagesCacheUnavailableTest` (the list is read from the database when
Redis is down).
