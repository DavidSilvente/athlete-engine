package com.athleteengine.engine;

import java.util.Optional;

/** A change the engine proposes, with its reason, to a planned non-fixed Session. */
public sealed interface Adjustment permits SessionExchange, VolumeCut, IntensityCut {
  SessionOccurrence target();

  AdjustmentRule rule();

  Lever lever();

  String reason();

  /**
   * Whether {@code other} is the same Adjustment as this one, as far as not repeating a decided
   * Adjustment goes: same target, rule, Lever and, for an exchange, partner. Prescriptions and
   * reasons may differ.
   */
  default boolean isSameAs(Adjustment other) {
    return target().equals(other.target())
        && rule() == other.rule()
        && lever() == other.lever()
        && partnerOf(this).equals(partnerOf(other));
  }

  private static Optional<SessionOccurrence> partnerOf(Adjustment adjustment) {
    return adjustment instanceof SessionExchange exchange
        ? Optional.of(exchange.partner())
        : Optional.empty();
  }
}
