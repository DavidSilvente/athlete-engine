package com.athleteengine.engine;

import java.time.LocalDateTime;
import java.util.List;

/** Port: the Sessions an Athlete logged, planned or Unplanned. */
public interface LoggedSessionRepository {

  /**
   * Records {@code session}. Its Session type, if any, must be one the Athlete has defined. A log
   * of a planned Session occurrence (its planned Session id and the day it started) is refused when
   * that occurrence is already skipped or logged; the check and the write are atomic. An Unplanned
   * session is refused when another one already starts in the same minute, atomically too; a log of
   * a planned Session occurrence never conflicts with an Unplanned session.
   *
   * @throws IllegalArgumentException when its Session type is not the Athlete's
   * @throws OccurrenceConflictException when its occurrence is already skipped or logged
   * @throws UnplannedSessionConflictException when it is an Unplanned session and one is already
   *     logged starting in the same minute
   */
  void save(AthleteId athlete, LoggedSession session);

  /**
   * The Logged sessions starting from {@code from} (inclusive) to {@code to} (exclusive), by start.
   */
  List<LoggedSession> startedBetween(AthleteId athlete, LocalDateTime from, LocalDateTime to);
}
