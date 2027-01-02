package com.athleteengine.engine;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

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
   * Replaces the minutes, effort and Session type of the log of {@code corrected}'s occurrence with
   * its own; the check and the write are atomic.
   *
   * @param corrected a log of a planned Session occurrence
   * @return false, storing nothing, when that occurrence is not logged
   * @throws IllegalArgumentException when its Session type is not the Athlete's
   */
  boolean correct(AthleteId athlete, LoggedSession corrected);

  /**
   * Replaces the Unplanned session starting in the minute of {@code start} with {@code corrected},
   * its start included; the check and the write are atomic.
   *
   * @return false, storing nothing, when none starts in that minute
   * @throws IllegalArgumentException when its Session type is not the Athlete's
   * @throws UnplannedSessionConflictException when another one starts in the minute of {@code
   *     corrected}
   */
  boolean correctUnplanned(AthleteId athlete, LocalDateTime start, LoggedSession corrected);

  /**
   * Deletes the Unplanned session starting in the minute of {@code start}.
   *
   * @return it as it was when deleted, read atomically with the delete; empty when none starts in
   *     that minute
   */
  Optional<LoggedSession> removeUnplanned(AthleteId athlete, LocalDateTime start);

  /**
   * The Logged sessions starting from {@code from} (inclusive) to {@code to} (exclusive), by start.
   */
  List<LoggedSession> startedBetween(AthleteId athlete, LocalDateTime from, LocalDateTime to);
}
