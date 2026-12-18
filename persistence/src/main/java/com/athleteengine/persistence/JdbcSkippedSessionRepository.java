package com.athleteengine.persistence;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.OccurrenceConflictException;
import com.athleteengine.engine.OccurrenceConflictException.Existing;
import com.athleteengine.engine.OccurrenceKey;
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
    var key = new OccurrenceKey(skipped.plannedSessionId(), skipped.date());
    OccurrenceLock.take(jdbc, athlete, key);
    if (OccurrenceLock.isLogged(jdbc, athlete, key)) {
      throw new OccurrenceConflictException(key, Existing.LOGGED);
    }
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
