package com.athleteengine.persistence;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.SkippedSession;
import com.athleteengine.engine.SkippedSessionRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcSkippedSessionRepository implements SkippedSessionRepository {

  private final JdbcClient jdbc;

  JdbcSkippedSessionRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional
  public void save(AthleteId athlete, SkippedSession skipped) {
    OccurrenceClaim.claim(jdbc, athlete, skipped.occurrenceKey(), OccurrenceClaim.Intent.SKIP);
    insert(athlete, skipped);
  }

  @Override
  @Transactional
  public void saveInPlaceOfLog(AthleteId athlete, SkippedSession skipped) {
    OccurrenceClaim.lock(jdbc, athlete, skipped.occurrenceKey());
    jdbc.sql(
            """
            delete from logged_session
            where athlete_id = ? and planned_session_id = ? and started_at::date = ?
            """)
        .params(athlete.value(), skipped.plannedSessionId(), skipped.date())
        .update();
    insert(athlete, skipped);
  }

  @Override
  @Transactional
  public void remove(AthleteId athlete, SkippedSession skipped) {
    OccurrenceClaim.lock(jdbc, athlete, skipped.occurrenceKey());
    jdbc.sql(
            """
            delete from skipped_session
            where athlete_id = ? and planned_session_id = ? and date = ?
            """)
        .params(athlete.value(), skipped.plannedSessionId(), skipped.date())
        .update();
  }

  private void insert(AthleteId athlete, SkippedSession skipped) {
    jdbc.sql(
            """
            insert into skipped_session (athlete_id, planned_session_id, date) values (?, ?, ?)
            on conflict do nothing
            """)
        .params(athlete.value(), skipped.plannedSessionId(), skipped.date())
        .update();
  }

  @Override
  @Transactional(readOnly = true)
  public List<SkippedSession> datedBetween(AthleteId athlete, LocalDate from, LocalDate to) {
    return jdbc.sql(
            """
            select planned_session_id, date from skipped_session
            where athlete_id = ? and date >= ? and date < ?
            order by date, planned_session_id
            """)
        .params(athlete.value(), from, to)
        .query((rs, row) ->
            new SkippedSession(
                rs.getString("planned_session_id"), rs.getObject("date", LocalDate.class)))
        .list();
  }
}
