package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.util.Optional;

/**
 * An Adjustment the Athlete has accepted or rejected. Pending proposals are never decided ones.
 *
 * @param rejectionReason the Athlete's own words on why they rejected it; always empty for an
 *     accepted one
 */
public record DecidedAdjustment(
    Adjustment adjustment, Status status, Optional<String> rejectionReason) {

  /** The Athlete's decision on an Adjustment. */
  public enum Status {
    ACCEPTED,
    REJECTED
  }

  public DecidedAdjustment {
    requireNonNull(adjustment);
    requireNonNull(status);
    requireNonNull(rejectionReason);
    if (status == Status.ACCEPTED && rejectionReason.isPresent()) {
      throw new IllegalArgumentException("an accepted adjustment has no rejection reason");
    }
  }

  public static DecidedAdjustment accepted(Adjustment adjustment) {
    return new DecidedAdjustment(adjustment, Status.ACCEPTED, Optional.empty());
  }

  public static DecidedAdjustment rejected(Adjustment adjustment) {
    return new DecidedAdjustment(adjustment, Status.REJECTED, Optional.empty());
  }

  public static DecidedAdjustment rejected(Adjustment adjustment, Optional<String> reason) {
    return new DecidedAdjustment(adjustment, Status.REJECTED, reason);
  }
}
