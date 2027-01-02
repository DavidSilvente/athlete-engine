package com.athleteengine.persistence;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.OccurrenceConflictException;
import com.athleteengine.engine.OccurrenceConflictException.Existing;
import com.athleteengine.engine.OccurrenceKey;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Claims a Session occurrence for a log or a skip before the write, so a Session occurrence is
 * either logged or skipped, never both, and logged at most once. The claim takes a PostgreSQL
 * advisory lock held until the current transaction ends, keyed by the Athlete, the planned Session
 * id and the date, then re-checks what the occurrence already is under that lock. Two occurrences
 * whose keys hash alike only wait for each other.
 */
final class OccurrenceClaim {

  /** What the claimant is about to write for the occurrence. */
  enum Intent {
    LOG,
    SKIP
  }

  private OccurrenceClaim() {}

  /**
   * Claims the occurrence {@code key} for {@code intent}; must run inside a transaction, and the
   * caller writes only after it returns. A log conflicts with an existing skip or log; a skip
   * conflicts with an existing log. Skipping an already skipped occurrence is no conflict: the
   * caller's write is then a no-op.
   *
   * @throws OccurrenceConflictException if the occurrence already is in a conflicting state
   */
  static void claim(JdbcClient jdbc, AthleteId athlete, OccurrenceKey key, Intent intent) {
    lock(jdbc, athlete, key);
    switch (intent) {
      case LOG -> {
        if (isSkipped(jdbc, athlete, key)) {
          throw new OccurrenceConflictException(key, Existing.SKIPPED);
        }
        if (isLogged(jdbc, athlete, key)) {
          throw new OccurrenceConflictException(key, Existing.LOGGED);
        }
      }
      case SKIP -> {
        if (isLogged(jdbc, athlete, key)) {
          throw new OccurrenceConflictException(key, Existing.LOGGED);
        }
      }
    }
  }

  /**
   * Makes every other log, skip or correction of the occurrence {@code key} wait until the current
   * transaction ends; must run inside one.
   */
  static void lock(JdbcClient jdbc, AthleteId athlete, OccurrenceKey key) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))")
        .param(athlete.value() + "|" + key.plannedSessionId() + "|" + key.date())
        .query((rs, row) -> 0)
        .single();
  }

  private static boolean isLogged(JdbcClient jdbc, AthleteId athlete, OccurrenceKey key) {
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

  private static boolean isSkipped(JdbcClient jdbc, AthleteId athlete, OccurrenceKey key) {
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
