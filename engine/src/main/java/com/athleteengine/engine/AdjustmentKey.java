package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.util.List;

/**
 * What identifies an Adjustment from one Evaluation to the next, and once decided: its rule, its
 * Lever and its occurrences by planned Session id and date, target first (ADR 0005). Prescriptions,
 * reasons and the occurrences' snapshot content are not part of it, so the Athlete can decide a
 * proposal by its key without the engine storing it first (ADR 0008).
 */
public record AdjustmentKey(AdjustmentRule rule, Lever lever, List<OccurrenceKey> occurrences) {
  public AdjustmentKey {
    requireNonNull(rule);
    requireNonNull(lever);
    occurrences = List.copyOf(occurrences);
    if (occurrences.isEmpty()) {
      throw new IllegalArgumentException("an Adjustment changes at least its target");
    }
  }
}
