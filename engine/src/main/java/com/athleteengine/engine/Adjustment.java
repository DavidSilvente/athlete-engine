package com.athleteengine.engine;

import java.util.List;

/**
 * A change the engine proposes, with its reason, to a planned non-fixed Session. Once decided, its
 * occurrences are matched by planned Session id and date; the reason, a cut's proposed Prescription
 * and the occurrences' snapshot content describe the proposal as shown, for the caller's history
 * only, and the engine never derives Effective content or identity from them (ADR 0005).
 */
public sealed interface Adjustment permits SessionExchange, Cut {
  SessionOccurrence target();

  AdjustmentRule rule();

  Lever lever();

  String reason();

  /**
   * The occurrences this Adjustment changes, target first: the target and, for an exchange, its
   * partner.
   */
  List<SessionOccurrence> occurrences();

  /**
   * Whether this Adjustment changes the occurrence {@code occurrence}: its target or, for an
   * exchange, its partner, matched by planned Session id and date whatever the occurrences'
   * snapshot content.
   */
  default boolean changes(OccurrenceKey occurrence) {
    return key().occurrences().contains(occurrence);
  }

  /** What identifies this Adjustment, whatever its reason and Prescriptions. */
  default AdjustmentKey key() {
    return new AdjustmentKey(
        rule(), lever(), occurrences().stream().map(SessionOccurrence::key).toList());
  }

  /**
   * Whether {@code other} is the same Adjustment as this one, as far as not repeating a decided
   * Adjustment goes: the same {@link #key}. Prescriptions, reasons and the occurrences' snapshot
   * content may differ.
   */
  default boolean isSameAs(Adjustment other) {
    return key().equals(other.key());
  }
}
