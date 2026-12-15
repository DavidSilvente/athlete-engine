package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.util.List;

/**
 * An accepted Adjustment and the occurrences it still applies to after Plan edits: the existing
 * ones among those it involves, matched by planned Session id and date (ADR 0005). An exchange
 * applies to each side on its own, judged by the Plan version in force at that side's start (ADR
 * 0006).
 *
 * @param appliesTo the occurrences around "now" it changes, never empty
 */
record AcceptedAdjustment(Adjustment adjustment, List<SessionOccurrence> appliesTo) {
  AcceptedAdjustment {
    requireNonNull(adjustment);
    appliesTo = List.copyOf(appliesTo);
    if (appliesTo.isEmpty()) {
      throw new IllegalArgumentException("an accepted adjustment applying to nothing has lapsed");
    }
  }

  /** Whether it changes {@code occurrence}. */
  boolean appliesTo(OccurrenceKey occurrence) {
    return appliesTo.stream().anyMatch(o -> o.key().equals(occurrence));
  }

  /** Whether it still changes its target, so that its rule is done with that occurrence. */
  boolean appliesToTarget() {
    return appliesTo(adjustment.target().key());
  }
}
