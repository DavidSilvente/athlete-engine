# Proposals are not stored; only decided Adjustments are

Every page that shows the week evaluates it, and each Evaluation used to supersede the stored pending proposals with its own, so plain `GET` requests (the week plan, a Session occurrence page) wrote to the database (#63). We store no proposals at all. A decision form names its Adjustment by what identifies it across Evaluations: its rule, its Lever and its occurrences by planned Session id and date (an `AdjustmentKey`, the same identity ADR 0005 gives a Decided Adjustment). Accepting or rejecting evaluates again, decides the Adjustment the engine proposes now under that key, and stores only the decision. Viewing a page reads only.

## Considered options

- **Keep refreshing the pending set on every view**, recorded as a cache of the latest Evaluation: cheapest, but `GET` stays unsafe, so a prefetch, a crawler behind the login or a reload changes stored state.
- **Split read-only evaluation from storing the pending set**: the week plan stops writing, but the occurrence page offers decisions, so it would still store proposals on `GET` to give them ids.

## Consequences

- There is no `PENDING` status: every row of `adjustment` is accepted or rejected, and the migration drops the pending rows that were there.
- A decision on a proposal the engine no longer makes, or one already decided, is refused with "This Adjustment is no longer proposed", as before. Deciding the same Adjustment (the same key) twice is refused under the Athlete's lock, not by an id. The Evaluation that checks the engine still proposes the Adjustment runs under that lock too, in the transaction that stores the decision, so decisions for one Athlete are serialised from check to write (#66). Of two concurrent decisions on different but conflicting Adjustments (say, an exchange and a volume cut of one rule on one target), the second is evaluated after the first is stored and is refused as no longer proposed, rather than both being stored and every later Evaluation failing as invalid input. A plain Evaluation (a page view) still takes no lock and writes nothing.
- What is kept is the proposal as the engine makes it when the Athlete decides (its reason and proposed Prescription), not as the page showed it. They differ only if the Athlete's data changed in between, and they are history only (ADR 0005).
- A decision form carries the key in hidden fields, so the page needs no id for a proposal, and a stale page still decides the right Adjustment if the engine still proposes it.
