package com.athleteengine.engine;

import java.util.Optional;

/**
 * A change the engine proposes, with its reason, to a planned non-fixed Session. Once decided, its
 * occurrences are matched by planned Session id and date; the reason, a cut's proposed Prescription
 * and the occurrences' snapshot content describe the proposal as shown, for the caller's history
 * only, and the engine never derives Effective content or identity from them (ADR 0005).
 */
public sealed interface Adjustment permits SessionExchange, VolumeCut, IntensityCut {
  SessionOccurrence target();

  AdjustmentRule rule();

  Lever lever();

  String reason();

  /**
   * Whether {@code other} is the same Adjustment as this one, as far as not repeating a decided
   * Adjustment goes: same target, rule, Lever and, for an exchange, partner, occurrences matched by
   * planned Session id and date. Prescriptions, reasons and the occurrences' snapshot content may
   * differ.
   */
  default boolean isSameAs(Adjustment other) {
    return target().key().equals(other.target().key())
        && rule() == other.rule()
        && lever() == other.lever()
        && partnerOf(this).equals(partnerOf(other));
  }

  private static Optional<OccurrenceKey> partnerOf(Adjustment adjustment) {
    return adjustment instanceof SessionExchange exchange
        ? Optional.of(exchange.partner().key())
        : Optional.empty();
  }
}
