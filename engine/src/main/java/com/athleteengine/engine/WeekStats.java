package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.DayOfWeek;
import java.time.LocalDate;

/**
 * How one week went, to tell whether the engine is right: its Adjustments the Athlete decided, its
 * Session occurrences planned and completed so far, and what its Logged sessions add up to.
 *
 * @param monday the week's first day
 * @param planned the occurrences that have started by now, or were skipped beforehand; a Skipped
 *     session is planned but not completed
 * @param completed the planned occurrences the Athlete logged
 * @param accepted the accepted Adjustments targeting an occurrence of the week
 * @param rejected the rejected Adjustments targeting an occurrence of the week
 * @param training what the week's Logged sessions add up to
 */
public record WeekStats(
    LocalDate monday,
    int planned,
    int completed,
    int accepted,
    int rejected,
    WeekTraining training) {
  public WeekStats {
    requireNonNull(monday);
    requireNonNull(training);
    if (monday.getDayOfWeek() != DayOfWeek.MONDAY) {
      throw new IllegalArgumentException("a week starts on a Monday, not on " + monday);
    }
    if (completed < 0 || completed > planned || accepted < 0 || rejected < 0) {
      throw new IllegalArgumentException("inconsistent counts for the week of " + monday);
    }
  }

  /** The Adjustments the Athlete accepted or rejected. */
  public int decided() {
    return accepted + rejected;
  }
}
