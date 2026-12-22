package com.athleteengine.engine;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Port: an Athlete's Adjustments, from proposal to decision. Pending proposals are only the latest
 * Evaluation's; decided ones are kept for good, whatever happens to the Plan (ADR 0005).
 */
public interface AdjustmentRepository {

  /**
   * Supersedes the pending proposals with {@code proposals}, proposed at {@code now}. A pending
   * proposal the same as a new one (see {@link Adjustment#isSameAs}) keeps its id and takes the new
   * one's reason and proposed Prescription; the other pending ones are dropped.
   *
   * @return {@code proposals}, in order, with their ids
   */
  List<ProposedAdjustment> replacePending(
      AthleteId athlete, List<Adjustment> proposals, LocalDateTime now);

  /**
   * Accepts the pending proposal {@code id} at {@code now}, after every Adjustment accepted before.
   *
   * @return false, changing nothing, when {@code id} is not a pending proposal of the Athlete
   */
  boolean accept(AthleteId athlete, long id, LocalDateTime now);

  /**
   * Rejects the pending proposal {@code id} at {@code now}, with the Athlete's optional reason.
   *
   * @return false, changing nothing, when {@code id} is not a pending proposal of the Athlete
   */
  boolean reject(AthleteId athlete, long id, Optional<String> reason, LocalDateTime now);

  /**
   * The decided Adjustments whose target is dated from {@code from} (inclusive) to {@code to}
   * (exclusive), accepted ones in acceptance order.
   */
  List<DecidedAdjustment> decidedTargeting(AthleteId athlete, LocalDate from, LocalDate to);
}
