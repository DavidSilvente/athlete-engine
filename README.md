# Athlete Engine

**Lift and box in the same week, and no app sees both.** Athlete Engine reads what you actually trained across every Discipline and proposes concrete, explained changes to your Plan, with no opaque readiness score.

I train strength and boxing, and every app I tried saw only half my week. So I built an engine that sees all of it and tells me, with reasons, what to change.

## What it does

1. **You own the Plan.** You or your coach write the recurring week. The engine never writes it.
2. **You log what you did.** Each Session gets a post-session effort rating (CR-10) and its duration. Their product is the Session load.
3. **The engine checks your upcoming Sessions.** For each planned Session, it looks at your hard Sessions in the look-back window and the demand each one placed on your body.
4. **It proposes an Adjustment, with its reason.** You accept or reject it. Accepted changes apply to that one occurrence; the recurring Plan stays as you wrote it.

If a recent Session has not been logged yet, the engine asks for the log instead of guessing.

## How the engine decides

Every Session type has a Demand profile: low, medium or high on three axes (systemic, lower body, upper body/impact). Three explicit rules compare recent hard Sessions with the planned one:

| Rule | When | Proposes |
|---|---|---|
| R1 Lower-body clash | A hard Session with high lower-body demand, followed by a planned Session with high lower-body demand | Exchange it with a later low-lower-body Session of the same week; otherwise cut its lower-body volume |
| R2 Upper-body clash | A hard Session with high upper-body/impact demand, followed by a planned Session with high upper-body/impact demand | Cut its upper-body volume |
| R3 Systemic | A hard Session with high systemic demand and effort at or above the systemic threshold | Cut the intensity of the whole planned Session |

*Example.* Last night's sparring was logged at effort 8, and its Session type has high upper-body/impact demand. Today's Upper strength Session also has high upper-body demand. R2 proposes cutting its upper-body sets (with the default cut, 3 sets become 2) and shows why.

Every threshold is one of the Athlete's Rule settings: which rules are active, what counts as hard, the look-back window, which Levers each axis allows and how much each Lever cuts. The Discipline priority raises the hard threshold when the planned Session's Discipline outranks the recent one, so the Discipline you care most about yields last. Each rule, its exact behaviour and the evidence behind every number are catalogued in [`docs/business-rules.md`](docs/business-rules.md).

### Why rules instead of a fatigue score

No validated fatigue model exists for strength and boxing combined. Fitness-fatigue (Banister) parameters are unstable even in single-sport athletes, and acute:chronic workload ratios are contested. Rules can be audited, explained with every proposal, and corrected when the Athlete rejects them. The full evidence, with sources and verification levels, is in [`docs/research/multi-sport-training-load.md`](docs/research/multi-sport-training-load.md); the decision is [ADR 0001](docs/adr/0001-explicit-rules-over-fatigue-model.md).

## Key decisions

| ADR | Decision |
|---|---|
| [0001](docs/adr/0001-explicit-rules-over-fatigue-model.md) | Adjustments come from explicit rules, not a numeric fatigue model |
| [0002](docs/adr/0002-mobile-web-app-for-mvp.md) | The MVP is a mobile-first web app (PWA) |
| [0003](docs/adr/0003-java-spring-modular-monolith.md) | Java 25 + Spring Boot 4 modular monolith with a framework-free engine |
| [0004](docs/adr/0004-single-athlete-form-login.md) | Single-Athlete protection is a form login with one configured credential |
| [0005](docs/adr/0005-decided-adjustments-survive-plan-edits.md) | Decided Adjustments survive Plan edits and lapse when their occurrence leaves the Plan |
| [0006](docs/adr/0006-plan-edits-apply-forward-only.md) | Plan edits apply forward only |
| [0007](docs/adr/0007-plain-forms-first-htmx-where-it-earns-its-keep.md) | Plain forms first, htmx only where a partial update earns its keep (superseded by 0009) |
| [0008](docs/adr/0008-proposals-are-not-stored.md) | Proposals are not stored; only decided Adjustments are |
| [0009](docs/adr/0009-react-spa-over-a-json-api.md) | The PWA becomes a React SPA over a JSON API, served by the same application |
| [0010](docs/adr/0010-spanish-screens-that-show-the-body.md) | The screens speak Spanish and show the body, not the engine's numbers |

The domain language (Session, Plan, Adjustment, Lever and the rest) is defined in [`GLOSSARY.md`](GLOSSARY.md). What the tests prove, and what is still a hypothesis, is in [`docs/validation.md`](docs/validation.md). The roadmap is in [`docs/roadmap.md`](docs/roadmap.md).

## Architecture

```mermaid
flowchart LR
  app[app<br/>Spring Boot wiring] --> web
  app --> persistence
  app --> engine
  app --> api
  api --> web
  api[api<br/>JSON + SPA host] --> frontend[frontend<br/>React SPA]
  web[web<br/>sign-in, screen content] --> engine
  persistence[persistence<br/>PostgreSQL + Flyway] --> engine
  engine[engine<br/>domain and rules, plain Java]
```

| Module | Role |
|---|---|
| `engine` | Domain and Adjustment rules. Plain Java; `verifyFrameworkFree` fails the build if it depends on Spring or another module. |
| `web` | Single-Athlete sign-in, the PWA manifest, and what each screen shows and accepts, in the words the Athlete reads. |
| `api` | The JSON API under `/api` ([contracts](docs/api/)) and the host of the React SPA at `/app/`, where `/` leads ([ADR 0009](docs/adr/0009-react-spa-over-a-json-api.md)). |
| `frontend` | The installable React + TypeScript SPA (Vite, Tailwind CSS), the only interface. Gradle runs npm to build, lint and test it, and packages the build into the jar. |
| `persistence` | Persistence adapter: PostgreSQL, Flyway migrations (schema and the founder's seed), JDBC repositories for the engine's ports. |
| `app` | Spring Boot application wiring the above. |

The engine defines its repositories as ports; `persistence` implements them, and `web` and `api` call the engine. Neither side knows the other. [`docs/architecture.md`](docs/architecture.md) shows, step by step, how the engine evaluates the week and how a decision is checked again before it is stored.

### Start reading here

All paths are under `engine/src/main/java/com/athleteengine/engine/`.

1. **`AdjustmentEngine.evaluate`**: the whole decision in one pure function, from the Plan history, the logs, the decisions and `now` to an Evaluation.
2. **`LowerBodyClashRule`, `UpperBodyClashRule`, `SystemicRule`**: one small class per rule, behind the `Rule` interface.
3. **`EffectiveWeek`**: how accepted Adjustments and manual reductions turn the Plan into what each Session occurrence will actually hold.
4. **`Logbook`**: the engine's entry point for the adapters. It reads the ports, calls the engine and records decisions.

In `engine/src/test/`, `AdjustmentEngineTest` reads as scenarios of a real week, and the `*PropertiesTest` classes pin the invariants listed in [`docs/validation.md`](docs/validation.md).

## How it's built

- **Discovery before code.** The work started from a PRD ([#1](https://github.com/DavidSilvente/athlete-engine/issues/1)) and a [research note](docs/research/multi-sport-training-load.md) on training load, before the first line of code.
- **Issues, triaged.** Features and fixes are planned as GitHub issues, triaged with labels such as `needs-triage`, `needs-info` and `ready-for-human`. Decisions made in triage stay on the issue, and the docs link to them; for example, the volume cut's rounding was decided in [#11](https://github.com/DavidSilvente/athlete-engine/issues/11).
- **Decisions recorded.** Architectural choices are [ADRs](docs/adr/). Deliberate non-goals live in [`.out-of-scope/`](.out-of-scope/), with the reasoning, such as why the database does not enforce "logged or skipped, never both".
- **Small pull requests.** Larger features are split into chained PRs (for example [#95](https://github.com/DavidSilvente/athlete-engine/pull/95) and [#96](https://github.com/DavidSilvente/athlete-engine/pull/96)), and each one passes the same build in CI as locally.
- **One language.** Terms from [`GLOSSARY.md`](GLOSSARY.md), including the words to avoid, are used in the code, the API and the docs. The screens speak plain Spanish ([0010](docs/adr/0010-spanish-screens-that-show-the-body.md)).

## Using it

### Before a Session

Open an upcoming prescribed Session to see whether you logged at least two hard Sessions on one of its high-demand areas in the seven days before its start. Each area is counted separately, including systemic demand across Disciplines. If the same pattern occurred in the preceding seven days, the notice also shows that count. Only recorded efforts count: no notice does not mean you are recovered. This information does not change your Plan.

To ease a single workout, open the upcoming Session and choose an exercise under **Quitar una serie**. This option does not require an accumulation notice. It removes one set from that exercise for this occurrence only, leaves at least one set, and does not change the recurring Plan or accept an engine proposal.

### Edit the recurring Plan

Open **Ver y editar la semana** from **Mi semana**. Add, edit, or remove one recurring Session at a time. Choose an existing Discipline for a Fixed session (**A hora fija**) or an existing Session type for a non-fixed Session (**Con tus ejercicios**). Non-fixed Sessions need at least one exercise; enter its body region, sets, and a target in reps in reserve or as a percentage of your one-rep max.

Saving creates a new Plan version immediately. Sessions that already started keep the Plan they started with. If someone saved a newer version while the form was open, load the current Session or week before reapplying your changes.

## Build

Requires Docker (Testcontainers). Java 25 is provisioned by the Gradle toolchain if missing, and Gradle downloads the Node.js the SPA needs.

```sh
./gradlew build          # tests, Error Prone, Spotless check, framework-free check, SPA lint and tests
./gradlew spotlessApply  # format
```

CI runs the same build on every push and pull request, then builds the Docker image.

To work on the SPA, start the application on port 8080 and run `npm run dev` in `frontend/`. Vite serves the SPA at `http://localhost:5173/app/` and proxies `/api`, `/login` and `/logout` to the application; sign in at `http://localhost:5173/login`.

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

## License

[MIT](LICENSE)
