# Schema-level guarantee that a Session occurrence is logged or skipped, never both

The database does not enforce "a Session occurrence is either logged or skipped, never both". The
persistence adapters hold that rule, and we do not plan to move it into the schema.

## How the rule is held today

Logged sessions and Skipped sessions live in two tables (`logged_session` and `skipped_session`).
A plain unique index or check constraint cannot express a rule that spans both tables. Instead, both
repository adapters serialise per occurrence inside the transaction of each `save`:

1. take a Postgres transaction-scoped advisory lock keyed by the occurrence (Athlete, planned
   Session id, date);
2. re-check the conflicting state;
3. write, or report an `OccurrenceConflictException`.

The most damaging half of the rule, logging the same planned occurrence twice (which would count
its Session load twice), also has a schema backstop: the partial unique index
`logged_session_one_per_occurrence`.

## Why this is out of scope

The two ways to get a schema-level guarantee both cost more than the risk they remove:

- **A trigger on both tables** puts integrity logic where it is hard to see, review and test, and
  duplicates the locking the adapters already do.
- **A single occurrence-state table** (one row per occurrence, state `logged` or `skipped`) would
  reshape the persistence model for Logged sessions, Skipped sessions and Unplanned sessions alike.

The app is a modular monolith (ADR 0003) for a single Athlete (ADR 0004), and the persistence
adapters are the only path that writes these tables. A write that bypasses them, such as manual
SQL, is an operational mistake, not something the schema needs to defend against.

If another writer ever appears (a second service, bulk imports straight into the tables, several
Athletes writing at high concurrency), reconsider this decision.

## Prior requests

- #53: "Persistence: the database does not stop an occurrence from being both logged and skipped"
