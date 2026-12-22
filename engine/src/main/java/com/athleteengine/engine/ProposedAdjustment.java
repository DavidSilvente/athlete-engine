package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/**
 * A pending Adjustment as stored after an Evaluation, so that the Athlete can accept or reject it
 * by {@code id}. A later Evaluation that proposes the same Adjustment again keeps its id.
 */
public record ProposedAdjustment(long id, Adjustment adjustment) {
  public ProposedAdjustment {
    requireNonNull(adjustment);
  }
}
