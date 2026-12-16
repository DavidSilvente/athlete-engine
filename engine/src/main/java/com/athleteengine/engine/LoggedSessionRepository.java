package com.athleteengine.engine;

import java.time.LocalDateTime;
import java.util.List;

/** Port: the Sessions an Athlete logged, planned or Unplanned. */
public interface LoggedSessionRepository {

  /**
   * Records {@code session}. Its Session type, if any, must be one the Athlete has defined.
   *
   * @throws IllegalArgumentException when it is not
   */
  void save(AthleteId athlete, LoggedSession session);

  /**
   * The Logged sessions starting from {@code from} (inclusive) to {@code to} (exclusive), by start.
   */
  List<LoggedSession> startedBetween(AthleteId athlete, LocalDateTime from, LocalDateTime to);
}
