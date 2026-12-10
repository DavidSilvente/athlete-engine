package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One occurrence of a planned Session on a concrete date of a given week. */
public record SessionOccurrence(LocalDate date, PlannedSession planned) {
  public SessionOccurrence {
    requireNonNull(date);
    requireNonNull(planned);
    if (date.getDayOfWeek() != planned.day()) {
      throw new IllegalArgumentException(
          planned.id() + " is planned on " + planned.day() + ", not on " + date);
    }
  }

  public LocalDateTime start() {
    return date.atTime(planned.time());
  }
}
