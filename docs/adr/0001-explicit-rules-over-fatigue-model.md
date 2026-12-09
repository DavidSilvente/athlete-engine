# Adjustments come from explicit rules, not a numeric fatigue model

The engine decides Adjustments with explicit, explainable rules derived from concurrent-training evidence (e.g. "hard sparring or conditioning in the last 24 h + Lower planned today → cut volume or swap Session type"), not from a numeric fatigue model (multi-channel scores, EWMA thresholds, fitted Banister parameters). No validated fatigue model exists for strength + boxing, Banister parameters are unstable even in single-sport athletes, and ACWR-style thresholds are contested (see `docs/research/multi-sport-training-load.md`). Rules can be audited, explained to the Athlete with every proposal, and corrected when the Athlete rejects them.

## Consequences

- Load trends (e.g. rolling sums of Session load) may still be shown, but no score or threshold drives an Adjustment.
- Do not reintroduce a "readiness" or "form" number as the decision input without new evidence; that is the deliberate alternative this ADR rejects.
