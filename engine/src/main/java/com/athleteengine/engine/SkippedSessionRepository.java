package com.athleteengine.engine;

import java.time.LocalDate;
import java.util.List;

/** Port: the Session occurrences an Athlete marked as skipped. */
public interface SkippedSessionRepository {

  /** Records {@code skipped}; recording the same occurrence again changes nothing. */
  void save(AthleteId athlete, SkippedSession skipped);

  /** The Skipped sessions dated from {@code from} (inclusive) to {@code to} (exclusive). */
  List<SkippedSession> datedBetween(AthleteId athlete, LocalDate from, LocalDate to);
}
