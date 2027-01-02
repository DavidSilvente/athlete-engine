package com.athleteengine.engine;

import java.time.LocalDate;
import java.util.List;

/** Port: the Session occurrences an Athlete marked as skipped. */
public interface SkippedSessionRepository {

  /**
   * Records {@code skipped}; recording the same occurrence again changes nothing. It is refused
   * when the occurrence is already logged; the check and the write are atomic.
   *
   * @throws OccurrenceConflictException when the occurrence is already logged
   */
  void save(AthleteId athlete, SkippedSession skipped);

  /**
   * Records {@code skipped}, removing the log of its occurrence, if any, in the same unit.
   * Recording it again changes nothing.
   */
  void saveInPlaceOfLog(AthleteId athlete, SkippedSession skipped);

  /** Forgets {@code skipped}; changes nothing when it is not recorded. */
  void remove(AthleteId athlete, SkippedSession skipped);

  /** The Skipped sessions dated from {@code from} (inclusive) to {@code to} (exclusive). */
  List<SkippedSession> datedBetween(AthleteId athlete, LocalDate from, LocalDate to);
}
