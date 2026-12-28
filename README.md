# Athlete Engine

A training decision engine for athletes combining multiple Disciplines. See `GLOSSARY.md` and `docs/adr/`.

## Modules

| Module | Role |
|---|---|
| `engine` | Domain and Adjustment rules. Plain Java; `verifyFrameworkFree` fails the build if it depends on Spring or another module. |
| `web` | Web adapter: Thymeleaf + htmx PWA, single-Athlete protection. |
| `persistence` | Persistence adapter: PostgreSQL, Flyway migrations (schema and the founder's seed), JDBC repositories for the engine's ports. |
| `app` | Spring Boot application wiring the above. |

## Before a Session

Open an upcoming prescribed Session to see whether you logged at least two hard Sessions on one of its high-demand areas in the seven days before its start. Each area is counted separately, including systemic demand across Disciplines. If the same pattern occurred in the preceding seven days, the notice also shows that count. Only recorded efforts count: no notice does not mean you are recovered. This information does not change your Plan.

To ease a single workout, open the upcoming Session and choose an exercise under **Remove one set**. This option does not require an accumulation notice. It removes one set from that exercise for this occurrence only, leaves at least one set, and does not change the recurring Plan or accept an engine proposal.

## Edit the recurring Plan

Open **Edit recurring Plan** from **This week** (`/plan`). Add, edit, or remove one recurring Session at a time. Choose an existing Discipline for a Fixed session or an existing Session type for a non-fixed Session. Non-fixed Sessions need at least one exercise; enter its body region, sets, and a target in RIR or % 1RM.

Saving creates a new Plan version immediately. Sessions that already started keep the Plan they started with. If someone saved a newer version while the form was open, reload the current Plan before reapplying your changes.

## Build

Requires Docker (Testcontainers). Java 25 is provisioned by the Gradle toolchain if missing.

```sh
./gradlew build          # tests, Error Prone, Spotless check, framework-free check
./gradlew spotlessApply  # format
```

## Run

```sh
docker build -t athlete-engine .
docker run -p 8080:8080 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://<host>:5432/<db> \
  -e SPRING_DATASOURCE_USERNAME=... -e SPRING_DATASOURCE_PASSWORD=... \
  -e APP_USERNAME=... -e APP_PASSWORD=... -e APP_REMEMBER_ME_KEY=... \
  athlete-engine
```

`APP_PASSWORD` may be plain text or encoded, e.g. `{bcrypt}$2a$10$...`. `PORT` overrides the HTTP port. `APP_TIME_ZONE` sets the Athlete's time zone, in which the Plan's days and times are read (default `Europe/Madrid`).
