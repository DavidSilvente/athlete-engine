package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One occurrence of a planned Session on a concrete date of a given week. It is identified by its
 * {@link #key() key} (the Session's id and the date); {@code planned} is a snapshot of the
 * Session's content, which may have changed in the Plan since.
 */
public record SessionOccurrence(LocalDate date, PlannedSession planned) {
  public SessionOccurrence {
    requireNonNull(date);
    requireNonNull(planned);
    if (date.getDayOfWeek() != planned.day()) {
      throw new IllegalArgumentException(
          planned.id() + " is planned on " + planned.day() + ", not on " + date);
    }
  }

  /** The planned Session's id and the date, whatever that Session's content. */
  public OccurrenceKey key() {
    return new OccurrenceKey(planned.id(), date);
  }

  public LocalDateTime start() {
    return date.atTime(planned.time());
  }
}
