package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/** An Adjustment the Athlete has accepted or rejected. Pending proposals are never decided ones. */
public record DecidedAdjustment(Adjustment adjustment, Status status) {

  /** The Athlete's decision on an Adjustment. */
  public enum Status {
    ACCEPTED,
    REJECTED
  }

  public DecidedAdjustment {
    requireNonNull(adjustment);
    requireNonNull(status);
  }

  public static DecidedAdjustment accepted(Adjustment adjustment) {
    return new DecidedAdjustment(adjustment, Status.ACCEPTED);
  }

  public static DecidedAdjustment rejected(Adjustment adjustment) {
    return new DecidedAdjustment(adjustment, Status.REJECTED);
  }
}
