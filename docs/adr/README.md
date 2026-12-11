# Architecture Decision Records

Short records of the design decisions of ProTube: the context, the decision, the alternatives that were discarded and
the consequences. One file per decision, numbered in order; a decision that changes later gets a new ADR that
supersedes the old one instead of editing it.

| ADR | Pattern | Where |
|---|---|---|
| [0001](./0001-strategy-media-storage.md) | Strategy: local or S3 media storage | `storage/MediaStorage` |
| [0002](./0002-static-factory-dtos.md) | Static factory methods for the response DTOs | `controller/dto/*Response.from/of` |
| [0003](./0003-observer-media-cleanup.md) | Observer: delete unused media files when the transaction ends | `storage/MediaCleanupEvent`, `MediaCleanupListener` |
| [0004](./0004-chain-of-responsibility-jwt-filter.md) | Chain of Responsibility: the JWT filter in the Spring Security chain | `configuration/JwtAuthenticationFilter`, `SecurityConfig` |
| [0005](./0005-proxy-video-pages-cache.md) | Proxy: the cache of the video pages with Spring Cache | `configuration/CacheConfig`, `@Cacheable` in `VideoService` |
| [0006](./0006-flyway-migrations.md) | Flyway migrations instead of `ddl-auto=update` | `backend/src/main/resources/db/migration` |

Template: **Status** · **Context** · **Decision** · **Alternatives considered** · **Consequences** · **Tests**.
