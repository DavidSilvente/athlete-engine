package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.util.List;

/**
 * Exchange Lever: the target does the partner's Session type content and vice versa; days and times
 * stay put.
 */
public record SessionExchange(
    SessionOccurrence target, SessionOccurrence partner, AdjustmentRule rule, String reason)
    implements Adjustment {
  public SessionExchange {
    requireNonNull(target);
    requireNonNull(partner);
    requireNonNull(rule);
    requireNonNull(reason);
  }

  @Override
  public Lever lever() {
    return Lever.EXCHANGE;
  }

  /** The target, then the partner: the exchange changes both. */
  @Override
  public List<SessionOccurrence> occurrences() {
    return List.of(target, partner);
  }
}
