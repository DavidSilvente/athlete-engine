# Architecture

Athlete Engine is a modular monolith (ADR 0003). The `engine` module holds the domain and the Adjustment rules in plain Java, and the build fails if it depends on Spring or another module. `web`, `api` and `persistence` are adapters around it, and `app` wires them together; `api` also serves the React SPA built from `frontend` (ADR 0009). See the module diagram in the [README](../README.md#architecture).

## Design properties

- **The engine is a pure evaluation of history at an instant.** `AdjustmentEngine` never reads a clock. It receives `now` together with the Plan history, the Logged and Skipped sessions, the Decided Adjustments, the Rule settings and the Discipline priority. The same inputs always give the same Evaluation. The `Clock` is read at the edges: the controllers, `PlanEditor`, `Logbook.removeSet` and `JdbcPlanRepository`.
- **Proposals are derived, never stored** (ADR 0008). Each page load evaluates again. Only the Athlete's decisions are persisted.
- **Logging does not trigger the engine.** `Logbook.log` stores the Logged session. The next evaluation reads it.
- **Ports belong to the engine.** Repositories such as `AdjustmentRepository` and `PlanRepository` are interfaces in `engine`. The JDBC implementations live in `persistence`.

## Flow 1: evaluating the week

This flow runs when the Athlete opens a Session occurrence (`GET /sessions/{sessionId}/{date}`), the home page (`GET /`) or the Plan (`GET /plan`).

```mermaid
sequenceDiagram
  actor A as Athlete
  participant C as SessionOccurrenceController (web)
  participant L as Logbook (engine)
  participant P as Repository ports (engine) / JDBC (persistence)
  participant E as AdjustmentEngine (engine)
  participant R as Rules R1, R2, R3 (engine)

  A->>C: GET /sessions/{sessionId}/{date}
  C->>C: now = LocalDateTime.now(clock)
  C->>L: evaluate(athlete, now)
  L->>P: Plan history, Logged and Skipped sessions, Decided Adjustments, Rule settings, Discipline priority, manual reductions
  P-->>L: history
  L->>E: evaluate(history, now)
  E->>E: Evaluated span = last, this and next week
  E->>E: build Effective week (accepted decisions still applying, rejections still blocking)
  alt a recent Session has no log, effort or Session type
    E-->>L: Evaluation with Missing logs and no Adjustments
  else every recent Session is logged
    loop each prescribed Session starting within the next 24 h
      E->>E: hard Sessions in the look-back window
      loop each active rule not yet accepted for this target
        E->>R: evaluate(RuleContext)
        R-->>E: optional Adjustment with its reason
        E->>E: drop it if already rejected, an exchange claims its partner
      end
    end
    E-->>L: Evaluation with Adjustments
  end
  L-->>C: Evaluation
  C-->>A: page with Missing logs or proposals and their reasons
```

The Missing-log check is a guard. While any recent Session is unlogged, the rules do not run: the engine never decides on incomplete data, and asks for the log instead.

## Flow 2: deciding a proposal

This flow runs on `POST /sessions/{sessionId}/{date}/adjustments/accept`, or `/reject` with an optional reason.

```mermaid
sequenceDiagram
  actor A as Athlete
  participant C as SessionOccurrenceController (web)
  participant L as Logbook (engine)
  participant J as JdbcAdjustmentRepository (persistence)
  participant DB as PostgreSQL

  A->>C: POST accept (rule, lever, occurrences)
  C->>C: build AdjustmentKey, now = LocalDateTime.now(clock)
  C->>L: accept(athlete, key, now)
  L->>J: decide(athlete, now, decision)
  J->>DB: pg_advisory_xact_lock(adjustment, athlete)
  J->>L: decision.make()
  L->>L: evaluate(athlete, now), as in Flow 1
  L->>L: find the proposal with this key
  L-->>J: accepted DecidedAdjustment, or none
  alt the engine still proposes it and it is not yet decided
    J->>DB: INSERT INTO adjustment
    J-->>L: true
    L-->>C: done
    C-->>A: redirect to the occurrence
  else no longer proposed, or already decided
    J-->>L: false
    L-->>C: IllegalStateException
    C-->>A: 409, the page again with a notice
  end
```

The proposal the form shows is never trusted. Under a per-Athlete advisory lock, the engine evaluates again and accepts only what it still proposes now. A stale tab, a double submit or two concurrent decisions cannot store an Adjustment the engine would not make. Because nothing about a proposal is stored before the decision, there is no proposal state to go stale (ADR 0008).
