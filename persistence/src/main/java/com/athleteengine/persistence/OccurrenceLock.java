package com.athleteengine.persistence;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.OccurrenceKey;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Serialises writes to one Session occurrence: a PostgreSQL advisory lock held until the current
 * transaction ends, keyed by the Athlete, the planned Session id and the date. Both the
 * logged-session and the skipped-session adapters take it before checking and writing, so a Session
 * occurrence is either logged or skipped, never both, and logged at most once. Two occurrences
 * whose keys hash alike only wait for each other.
 */
final class OccurrenceLock {

  private OccurrenceLock() {}

  /** Takes the lock of {@code key}; must run inside a transaction. */
  static void take(JdbcClient jdbc, AthleteId athlete, OccurrenceKey key) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))")
        .param(athlete.value() + "|" + key.plannedSessionId() + "|" + key.date())
        .query((rs, row) -> 0)
        .single();
  }

  /** Whether the Athlete logged the occurrence {@code key}. */
  static boolean isLogged(JdbcClient jdbc, AthleteId athlete, OccurrenceKey key) {
    return jdbc.sql(
            """
            select exists (
              select 1 from logged_session
              where athlete_id = ? and planned_session_id = ? and started_at::date = ?)
            """)
        .params(athlete.value(), key.plannedSessionId(), key.date())
        .query(Boolean.class)
        .single();
  }

  /** Whether the Athlete skipped the occurrence {@code key}. */
  static boolean isSkipped(JdbcClient jdbc, AthleteId athlete, OccurrenceKey key) {
    return jdbc.sql(
            """
            select exists (
              select 1 from skipped_session
              where athlete_id = ? and planned_session_id = ? and date = ?)
            """)
        .params(athlete.value(), key.plannedSessionId(), key.date())
        .query(Boolean.class)
        .single();
  }
}
