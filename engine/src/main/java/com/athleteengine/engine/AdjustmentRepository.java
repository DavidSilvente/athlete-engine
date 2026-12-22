package com.athleteengine.engine;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Port: an Athlete's decided Adjustments, kept for good whatever happens to the Plan (ADR 0005).
 * Proposals are never stored: each Evaluation makes them afresh, and only the Athlete's decision on
 * one is kept (ADR 0008).
 */
public interface AdjustmentRepository {

  /**
   * Accepts {@code adjustment} at {@code now}, after every Adjustment accepted before.
   *
   * @return false, changing nothing, when an Adjustment the same as it (see {@link
   *     Adjustment#isSameAs}) is already decided
   */
  boolean accept(AthleteId athlete, Adjustment adjustment, LocalDateTime now);

  /**
   * Rejects {@code adjustment} at {@code now}, with the Athlete's optional reason.
   *
   * @return false, changing nothing, when an Adjustment the same as it (see {@link
   *     Adjustment#isSameAs}) is already decided
   */
  boolean reject(
      AthleteId athlete, Adjustment adjustment, Optional<String> reason, LocalDateTime now);

  /**
   * The decided Adjustments whose target is dated from {@code from} (inclusive) to {@code to}
   * (exclusive), accepted ones in acceptance order.
   */
  List<DecidedAdjustment> decidedTargeting(AthleteId athlete, LocalDate from, LocalDate to);
}
