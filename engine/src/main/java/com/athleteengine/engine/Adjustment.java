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
   * Whether this Adjustment changes the occurrence {@code key}: its target or, for an exchange, its
   * partner, matched by planned Session id and date whatever the occurrences' snapshot content.
   */
  default boolean changes(OccurrenceKey key) {
    return occurrences().stream().anyMatch(occurrence -> occurrence.key().equals(key));
  }

  /**
   * Whether {@code other} is the same Adjustment as this one, as far as not repeating a decided
   * Adjustment goes: same target, rule, Lever and, for an exchange, partner, occurrences matched by
   * planned Session id and date. Prescriptions, reasons and the occurrences' snapshot content may
   * differ.
   */
  default boolean isSameAs(Adjustment other) {
    return rule() == other.rule() && lever() == other.lever() && keys(this).equals(keys(other));
  }

  private static List<OccurrenceKey> keys(Adjustment adjustment) {
    return adjustment.occurrences().stream().map(SessionOccurrence::key).toList();
  }
}
