package com.athleteengine.engine;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * The days the engine evaluates around "now": last, this and next week, from the Monday of last
 * week up to, not including, the Monday after next week (ADR 0006).
 *
 * @param from the Monday of last week
 * @param to the Monday after next week, excluded
 */
public record EvaluatedSpan(LocalDate from, LocalDate to) {

  /** The span evaluated at {@code now}. */
  public static EvaluatedSpan around(LocalDateTime now) {
    LocalDate monday = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    return new EvaluatedSpan(monday.minusWeeks(1), monday.plusWeeks(2));
  }

  /** Whether the span starts after the Session occurrence {@code key}, dated before last week. */
  public boolean startsAfter(OccurrenceKey key) {
    return key.date().isBefore(from);
  }
}
