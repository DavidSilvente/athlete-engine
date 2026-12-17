package com.athleteengine.engine;

import java.time.LocalDateTime;
import java.util.List;

/** Port: the Sessions an Athlete logged, planned or Unplanned. */
public interface LoggedSessionRepository {

  /**
   * Records {@code session}. Its Session type, if any, must be one the Athlete has defined. A log
   * of a planned Session occurrence (its planned Session id and the day it started) is refused when
   * that occurrence is already skipped or logged; the check and the write are atomic. Unplanned
   * sessions are never refused for this.
   *
   * @throws IllegalArgumentException when its Session type is not the Athlete's
   * @throws OccurrenceConflictException when its occurrence is already skipped or logged
   */
  void save(AthleteId athlete, LoggedSession session);

  /**
   * The Logged sessions starting from {@code from} (inclusive) to {@code to} (exclusive), by start.
   */
  List<LoggedSession> startedBetween(AthleteId athlete, LocalDateTime from, LocalDateTime to);
}
