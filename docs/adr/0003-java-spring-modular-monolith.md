# Java 25 + Spring Boot 4 modular monolith with a framework-free engine

**Status: accepted; its server-rendered PWA is superseded by [ADR 0009](0009-react-spa-over-a-json-api.md).** The rest stands.

The backend is a single deployable Spring Boot 4 application on Java 25 (LTS), built with Gradle (Kotlin DSL), structured as a hexagonal modular monolith: an `engine` module holding the domain (Plan, Session, Demand profile, Adjustment rules) in plain Java with no Spring dependency, adapter modules for web and persistence, and an app module that wires them. The PWA of ADR 0002 is server-rendered with Thymeleaf + htmx rather than a separate SPA, so effort goes into the engine and backend; a REST adapter can be added later without touching the engine. Persistence is PostgreSQL from day one, with Flyway migrations and Testcontainers integration tests; CI runs on GitHub Actions and the app ships as a Docker image to a low-cost PaaS.

The stack was chosen over a TypeScript one to exercise the Java/Spring ecosystem deliberately, with the engineering practices that come with it. Keeping the engine framework-free is what makes the explicit rules of ADR 0001 unit-testable against concrete athlete scenarios. Microservices were rejected: with a single athlete they add operational cost and no benefit.
