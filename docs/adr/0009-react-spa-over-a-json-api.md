# The PWA becomes a React SPA over a JSON API, served by the same application

**Status: accepted and complete.** Every flow lives in the SPA; `/` leads to `/app/`, where the PWA starts, and the Thymeleaf pages are gone. Spring Security's sign-in form, `/status` and `/actuator/health` are the only server endpoints outside `/app/` and `/api` besides the PWA manifest and icons. Supersedes [ADR 0007](0007-plain-forms-first-htmx-where-it-earns-its-keep.md) and the server-rendered PWA of [ADR 0003](0003-java-spring-modular-monolith.md).

ADR 0003 rendered the PWA on the server with Thymeleaf + htmx so that effort went into the engine, and noted that a REST adapter could be added later without touching it. The engine is now built and pinned by tests, and the interface is the bottleneck: it is hard to use at the gym and does not show what the engine does. We add an `api` adapter module that exposes JSON under `/api`, and a React + TypeScript single-page app in `frontend/` (Vite, Tailwind CSS, shadcn/ui, TanStack Query). Gradle builds the SPA and packages it into the application jar, so Spring serves it from the same origin: one deployable, one Docker image, one `./gradlew build`. The backend stays Java and Spring; only the client changes.

The move is incremental (#101). The SPA lives under `/app/` while the Thymeleaf pages keep their URLs, each flow moves once the SPA covers it, and the templates are removed when nothing links to them. The first flow is the core loop of ADR 0002: Home, then a Session occurrence, logging it, and accepting or rejecting its Adjustments.

## Considered options

- **Restyle the Thymeleaf pages** (Tailwind on the templates): cheapest and keeps every page test, but rich interactions such as charts in the stats or updating one Adjustment in place cost more with htmx, and the project is also meant to show a full-stack design with a stable API contract.
- **Deploy the SPA separately** (static host + API): also fits a free tier, but needs CORS, cross-site cookies or tokens, and two deployments. Same origin keeps the sign-in of ADR 0004 as it is.
- **Svelte or Vue**: less code for the same screens; React was chosen for its ecosystem and component libraries.

## Consequences

- ADR 0007 is superseded: invalid input answers 400 and a conflict 409, as RFC 9457 Problem Details carrying the messages the pages showed, and the SPA keeps what the Athlete entered.
- The manifest keeps `"id": "/"`, its identity while it started at `/`, so an app already installed updates in place. `/login` is outside the PWA scope `/app/`, so an installed app may show it with browser controls; remember-me keeps that rare.
- Sign-in stays as ADR 0004 (form login, session cookie, remember-me). Requests under `/api` answer 401 instead of redirecting to the login page, and the CSRF token travels in a cookie that the SPA sends back in a header.
- Decisions keep ADR 0008: the API returns each proposal with its `AdjustmentKey`, accepting or rejecting takes that key, and nothing proposed is stored. `GET` under `/api` stays read-only.
- The engine does not change, and `verifyFrameworkFree` keeps guarding it.
- The build gains Node through Gradle, so CI and the Dockerfile need no separate Node setup, and `./gradlew build` also runs the SPA's type check, lint and tests.
- The API is tested the way the pages were, with Spring integration tests on Testcontainers. The SPA has component tests (Vitest) and one end-to-end test of the first flow (Playwright).
