# Roadmap

Athlete Engine is the founder's own training tool and their main portfolio project. This roadmap builds on what already exists. It does not start from scratch.

**Filter for new work:** a change goes in only if the founder uses it or it makes existing work visible. The engine's quality is the differentiator, not the number of technologies.

## Already built

These are features to explain, not to build.

| Area | What exists | Where |
|---|---|---|
| Decision engine | Explicit, explainable Adjustment rules (lower-body clash, upper-body clash, systemic). No numeric fatigue model, on purpose | `engine/`, ADR-0001 |
| Evidence | Research note on training load, with inline sources and verification levels | `docs/research/multi-sport-training-load.md` |
| Domain language | Glossary of terms and invariants | `GLOSSARY.md` |
| Architecture | Modular monolith. The `engine` is framework-free and `verifyFrameworkFree` enforces it in the build | `build.gradle.kts`, ADR-0003 |
| Decisions | Nine ADRs | `docs/adr/` |
| Infrastructure | PostgreSQL with Flyway, Testcontainers integration tests, Error Prone, Spotless, GitHub Actions CI and a Docker image | `persistence/`, `.github/workflows/ci.yml`, `Dockerfile` |
| Product | Mobile-first React SPA over a JSON API: a decide-then-log Session screen, a Plan editor, weekly stats and accumulation notices | `frontend/`, `api/`, ADR-0009 |

## Phase 1 — Make it visible

The most return for the least code.

- [x] **README rewrite.** One-paragraph pitch, a module diagram and a "Key decisions" section linking to the ADRs.
- [ ] **GIF and screenshots** of a local run with a fictional Athlete, never the founder's data. They stand in for the demo until it exists.
- [ ] **Public demo instance** (deferred; zero cost only, on a free tier). A separate deployment with its own database and a fictional Athlete. Demo credentials are published in the README. Data resets nightly.
  - Never shares a database or deployment with the founder's real data.
  - The seed is generated relative to the current date. A seed with fixed dates would leave the demo with no recent Sessions and no firing rules within days.
  - Keeps single-Athlete form login (ADR-0004) unchanged.
  - Needs an ADR that records where it is hosted and how it resets.
- [x] **Diagrams.** A module and dependency diagram in the README, plus sequence diagrams of the evaluation and decision flows in `docs/architecture.md`.

## Phase 2 — Make it defensible

Depth of the engine.

- [x] **`docs/business-rules.md`.** A catalogue of rules. Each entry gives its trigger, its proposed Adjustment, its configurable settings, and the evidence behind it, labelled Validated, Plausible or Speculative as in the research note.
- [x] **Property-style tests for existing invariants** (plain JUnit, no library; [#98](https://github.com/DavidSilvente/athlete-engine/pull/98)). They found and fixed an input-order defect in the engine:
  - Accepting Adjustments in any order yields the same effective week (#82).
  - A manual reduction always leaves at least one set.
  - Plan edits apply forward only. A Session that has started keeps its Plan (ADR-0006).
  - Evaluation is deterministic for the same inputs.
- [x] **`docs/validation.md`.** Software correctness and scientific validity, kept separate. It covers what the tests prove, what rests on published evidence, what is the founder's own hypothesis, and the known limitations.

## Phase 3 — Only if the founder uses it

- [ ] **What-if simulator** on the founder's own week: "if I add this Session, which rules fire and why?"
- [ ] **"Why not Banister?" experiment.** Fit a fitness-fatigue model to the founder's logged data and report how stable its parameters are. The result is evidence for or against ADR-0001, not a new decision input.

## Out of scope unless a real need appears

- A REST API or OpenAPI spec. The web app renders on the server (ADR-0007), so an API would have no consumer.
- Performance benchmarks. The roadmap makes no performance claim for a benchmark to support.
- Multiple Athlete profiles. This conflicts with ADR-0004 and is a different product.
- A numeric readiness or fatigue score as a decision input. ADR-0001 rejects it.

## Engineering principles

- Prefer simplicity. Add a technology only when it solves a real need.
- Keep business logic independent of infrastructure.
- Record every relevant decision as an ADR.
- Correctness before optimisation.
- Results are explainable and reproducible.
- Document both capabilities and limitations.

## Definition of Done

The project is ready to present when each audience can do the following:

| Audience | Time | Verifiable when |
|---|---|---|
| Recruiter | 2 min | The README's first screen shows the pitch and the GIF, plus a working demo link once the demo exists. |
| Tech Lead | 20 min | The README links to the architecture diagram, the ADR index, the module boundary check and a "start reading here" entry point in the engine. |
| Interview | 1 h | The author can defend each ADR, the rules over a fatigue model, and the separation between software correctness and scientific validity, citing the research note and `docs/validation.md`. |
