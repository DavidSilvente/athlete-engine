package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.util.List;
import java.util.Optional;

/**
 * The engine's Evaluation of the Athlete's week, with its Adjustments as stored pending proposals,
 * so that the Athlete can accept or reject each one by id.
 *
 * @param proposals the Evaluation's Adjustments, in the same order, with their ids
 */
public record EvaluatedWeek(Evaluation evaluation, List<ProposedAdjustment> proposals) {
  public EvaluatedWeek {
    requireNonNull(evaluation);
    proposals = List.copyOf(proposals);
  }

  public List<Adjustment> adjustments() {
    return evaluation.adjustments();
  }

  public List<MissingLog> missingLogs() {
    return evaluation.missingLogs();
  }

  /** See {@link Evaluation#effectiveContent}. */
  public Optional<SessionContent> effectiveContent(OccurrenceKey key) {
    return evaluation.effectiveContent(key);
  }
}
