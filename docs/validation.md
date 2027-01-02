# Validation

Two questions, answered separately:

1. **Is the software correct?** Does the engine do exactly what its rules say?
2. **Is the model valid?** Are the rules themselves the right thing for an athlete to follow?

A correct implementation of a wrong rule is still wrong, and passing tests say nothing about the second question. This document keeps the two apart.

## 1. Software correctness

### What is checked on every build

`./gradlew build` runs locally and in CI on every push and pull request:

| Check | Scope |
|---|---|
| Engine tests | 416 tests in 19 classes: 183 example-based, 233 property-style cases |
| Persistence tests | 63 tests against a real PostgreSQL (Testcontainers) |
| Application tests | 225 tests against a real PostgreSQL: 218 over HTTP, and 7 that drive the SPA in a phone-sized headless Chromium |
| SPA tests | 176 component tests (Vitest), plus oxlint |
| Error Prone, `-Werror` | Every compiler and Error Prone warning fails the build |
| Spotless | google-java-format on all Java code |
| `verifyFrameworkFree` | Fails if the `engine` module depends on Spring or another module, test classpath included |

Counts are from the build of 2027-01-02.

### Invariants pinned as properties

Example-based tests check the cases someone thought of. Property-style tests check a rule over a whole input space: exhaustively where the domain is small, with fixed seeds where it is not, so every failure reproduces. They use plain JUnit; no property-testing library was added (see [#98](https://github.com/DavidSilvente/athlete-engine/pull/98) for why jqwik was rejected).

| Invariant | Test class |
|---|---|
| A volume cut keeps `max(1, ⌊sets × (1 − cut)⌋)` sets, for every set count and cut size ([#11](https://github.com/DavidSilvente/athlete-engine/issues/11)) | `VolumeCutPropertiesTest` |
| A manual reduction is offered only above one set and never reaches zero | `ManualReductionPropertiesTest` |
| An intensity cut adds exactly the configured RIR, or lowers % 1RM while keeping it within (0, 100] | `IntensityCutPropertiesTest` |
| Accepting R1 and R3 in either order gives the same week ([#82](https://github.com/DavidSilvente/athlete-engine/issues/82)) | `AcceptanceOrderPropertiesTest` |
| Evaluation is deterministic, also when the input lists arrive in another order | `DeterminismPropertiesTest` |
| Plan edits apply forward only, for an edit at every quarter-hour of a week (ADR 0006) | `ForwardOnlyPlanEditPropertiesTest` |

### Case study: a defect only a property found

The rules take the first hard Session in the look-back window as their trigger, and `RuleContext` documents recent Sessions in chronological order. `AdjustmentEngine.evaluate` kept the order its caller passed instead. With the same logs in a different order, R3's reason changed from *"…at effort 9 on Tue 09:00 was systemically hard…"* to *"…at effort 8 on Thu 09:00…"*.

The 167 example-based engine tests had not caught it, because every example passed its logs in chronological order, as the repository does. The determinism property shuffles the inputs with fixed seeds and failed on the first seed. The fix sorts recent Sessions inside the engine ([`d44b35d`](https://github.com/DavidSilvente/athlete-engine/commit/d44b35d)). Stored data was never affected: the only producer returns logs `order by started_at, id`, and the sort is stable.

Another property failed during that work, and the property was wrong, not the code. Shuffling two accepted decisions on one occurrence changes the order they are reported in. That order is the Acceptance order, a domain input that `evaluate` takes "in acceptance order", so the property was dropped rather than the code changed.

### What the tests do not prove

- **That the Athlete's inputs are right.** Effort ratings and Demand profiles are the Athlete's own judgement. The engine checks that they are well-formed, not that they are accurate.
- **Behaviour on real devices.** The browser tests use a headless Chromium at a phone's screen size. They do not run on a physical phone, in Safari, or as an installed app.
- **Anything about outcomes.** No test can say whether following a proposal makes the Athlete fresher or stronger. That is the second question.

## 2. Model validity

The full evidence behind each choice is in [`docs/business-rules.md`](business-rules.md#evidence-behind-each-choice), with labels from [the research note](research/multi-sport-training-load.md). In short:

- **The structure rests on evidence.** Separating hard Sessions of different modes is Validated for concurrent training in general. Tracking systemic, lower-body and upper-body/impact demand separately is Plausible. Session-RPE is a valid internal-load measure in resistance training and boxing.
- **The numbers are hypotheses.** The effort thresholds (7 and 8), the 24-hour window, the cut sizes and the Levers per axis come from the product requirements, not from a source. Each one is a Rule setting.
- **The worked example is extrapolated.** No boxing-specific meta-analysis of concurrent training was found, and no validated measure of sparring or head-impact load exists.

### Limitations of the model

- **One rating per Session.** Session-RPE collapses different kinds of stress into one number. The Demand profile adds where the load went, but only as low, medium or high, set once per Session type.
- **Only recorded efforts count.** Sleep, work, illness and anything not logged are invisible. The absence of a proposal does not mean the Athlete has recovered.
- **A short horizon.** The rules look back at most seven days (24 hours by default) and act only on Sessions starting in the next 24 hours. They do not model longer-term accumulation; the accumulation notice shows it but changes nothing.
- **One athlete.** Every number was chosen by and for the founder. Nothing has been checked on anyone else.

### How the model can be checked

The rules were chosen because they can be audited and corrected, so the evidence that would test them is part of the product:

- **Acceptance rate.** Mi semana shows how many of the decided Adjustments the Athlete accepted, for this week and each earlier one. A rule whose proposals are consistently rejected is a rule to revisit.
- **Rejection reasons.** A rejection can carry a reason, kept with the decision.
- **Rule settings.** Every threshold and cut size is stored per Athlete, not hard-coded. There is no screen to edit them yet.

No systematic analysis of these signals has been done yet. Testing the thresholds against the founder's logged data, and fitting a fitness-fatigue model to the same data to measure how unstable its parameters are ([ADR 0001](adr/0001-explicit-rules-over-fatigue-model.md)), are listed in Phase 3 of the [roadmap](roadmap.md).
