package com.athleteengine.engine;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Port: an Athlete's decided Adjustments, kept for good whatever happens to the Plan (ADR 0005).
 * Proposals are never stored: each Evaluation makes them afresh, and only the Athlete's decision on
 * one is kept (ADR 0008).
 */
public interface AdjustmentRepository {

  /**
   * Stores the decision that {@code decision} gives, at {@code now}, as one unit under the
   * Athlete's lock: no other decision for the Athlete is checked or stored between the moment
   * {@code decision} is called and the moment its decision is stored. {@code decision} reads the
   * Athlete's data as stored at that point, including decisions stored just before under the same
   * lock, through the other ports, whose reads must see what this one has stored; it may throw, and
   * then nothing is stored. An accepted decision comes after every Adjustment accepted before.
   *
   * @return false, storing nothing, when {@code decision} gives no decision, or an Adjustment the
   *     same as its own (see {@link Adjustment#isSameAs}) is already decided
   */
  boolean decide(
      AthleteId athlete, LocalDateTime now, Supplier<Optional<DecidedAdjustment>> decision);

  /**
   * The decided Adjustments whose target is dated from {@code from} (inclusive) to {@code to}
   * (exclusive), accepted ones in acceptance order.
   */
  List<DecidedAdjustment> decidedTargeting(AthleteId athlete, LocalDate from, LocalDate to);
}
