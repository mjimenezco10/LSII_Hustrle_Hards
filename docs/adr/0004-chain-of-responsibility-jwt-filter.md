# ADR 0004 — Chain of Responsibility: the JWT filter in the Spring Security chain

**Status:** Accepted (Jira HH-117; records the authentication of US-01/US-02, with the token version of HH-99, HH-107
and HH-108)

## Context

The API is stateless: every request carries its access token in `Authorization: Bearer <token>`. `SecurityConfig`
turns off what only makes sense with a server session: `csrf`, `formLogin`, `httpBasic` and Spring's `logout` are
disabled and the session policy is `STATELESS` (the logout is `POST /api/auth/logout`, which revokes the tokens).
Some routes are public (the video list and detail, profiles, login and register...) and the rest of `/api/**` needs a
valid session. Every request has to be read once, before any controller runs, to know who sends it.

## Decision

Apply the **Chain of Responsibility** pattern through Spring Security's `SecurityFilterChain`: each filter does its
part and calls `chain.doFilter(request, response)` to hand the request to the next one.

* **Handler**: `JwtAuthenticationFilter extends OncePerRequestFilter`. In `doFilterInternal` it only acts when the
  header starts with `Bearer `: it calls `SessionService.authenticate(token)` and, if it returns a username, sets a
  `UsernamePasswordAuthenticationToken` in the `SecurityContextHolder`. **It always calls `chain.doFilter`**: without a
  token, or with an invalid, expired or revoked one, the request goes on as anonymous.
* **Validation**: `SessionService.authenticate` reads the token with `JwtService.readAccessToken` (signature, expiry,
  access and not refresh token) and then `isCurrent` checks in the database that the user of the id still exists,
  has the username of the token and the token's version as its current `tokenVersion`.
* **Order**: `SecurityConfig` adds it with `addFilterBefore(new JwtAuthenticationFilter(sessionService),
  UsernamePasswordAuthenticationFilter.class)`, so it runs before the authorization at the end of the chain. The
  rules of `authorizeHttpRequests` then decide: public routes answer, and private ones answer 401 through the
  `HttpStatusEntryPoint` of `exceptionHandling`.
* It is not a `@Component` on purpose: Spring Boot would also register it as a plain servlet filter, outside the
  security chain.

## Alternatives considered

* **Read the token in every controller** (or in a Spring MVC `HandlerInterceptor`): the check would be repeated or run
  after Spring Security has already decided, so `authorizeHttpRequests` could not use the user, and a forgotten call
  would leave a route open.
* **Spring OAuth2 Resource Server** (`BearerTokenAuthenticationFilter` with a `JwtDecoder` and an
  `AuthenticationProvider`): a standard, but our tokens are signed by the backend itself and need a database check of
  the token version on every request (revocation, HH-99), which still needs custom code; a small filter is simpler to
  read and to test, and adds no dependency.

## Consequences

* One validation for every route: a new endpoint is protected by `.requestMatchers("/api/**").authenticated()`
  without any code of its own.
* Public routes work with or without a token, also with an invalid one: the filter never answers by itself, the
  authorization rules do.
* The order of the filter in the chain matters: it must run before the authorization, which is why it is added with
  `addFilterBefore` and not as a servlet filter.
* One database query per request with a token (`findTokenVersion`), so a logout or a password change rejects the old
  tokens at once. Users are not cached; a cache of users would have to be evicted when the username or version
  changes.

## Tests

`JwtAuthenticationFilterTest` (a valid token authenticates; a revoked token and a non-Bearer header leave the request
anonymous; the chain goes on in every case), `SessionServiceTest` (current version, revoked, deleted or renamed user,
invalid token without a database read), `AuthControllerTest` and `AnalyticsControllerTest` (a private route answers 401
with an invalid token) and `VideosControllerTest.aPublicRouteStillAnswersWithAnInvalidToken`.
