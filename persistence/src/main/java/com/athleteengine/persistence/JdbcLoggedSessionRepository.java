package com.athleteengine.persistence;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.OccurrenceConflictException;
import com.athleteengine.engine.OccurrenceConflictException.Existing;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.SessionType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcLoggedSessionRepository implements LoggedSessionRepository {

  private final JdbcClient jdbc;

  JdbcLoggedSessionRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional
  public void save(AthleteId athlete, LoggedSession session) {
    Long typeId = session.type().map(Catalog.of(jdbc, athlete)::idOf).orElse(null);
    session
        .plannedSessionId()
        .ifPresent(plannedSessionId -> {
          var key = new OccurrenceKey(plannedSessionId, session.start().toLocalDate());
          OccurrenceLock.take(jdbc, athlete, key);
          if (OccurrenceLock.isSkipped(jdbc, athlete, key)) {
            throw new OccurrenceConflictException(key, Existing.SKIPPED);
          }
          if (OccurrenceLock.isLogged(jdbc, athlete, key)) {
            throw new OccurrenceConflictException(key, Existing.LOGGED);
          }
        });
    jdbc.sql(
            """
            insert into logged_session (athlete_id, started_at, minutes, session_type_id, effort,
              planned_session_id)
            values (?, ?, ?, ?, ?, ?)
            """)
        .params(
            athlete.value(),
            session.start(),
            session.minutes(),
            typeId,
            session.effort().isPresent() ? session.effort().getAsInt() : null,
            session.plannedSessionId().orElse(null))
        .update();
  }

  @Override
  @Transactional(readOnly = true)
  public List<LoggedSession> startedBetween(
      AthleteId athlete, LocalDateTime from, LocalDateTime to) {
    var catalog = Catalog.of(jdbc, athlete);
    return jdbc.sql(
            """
            select * from logged_session
            where athlete_id = ? and started_at >= ? and started_at < ?
            order by started_at, id
            """)
        .params(athlete.value(), from, to)
        .query((rs, row) -> {
          long typeId = rs.getLong("session_type_id");
          Optional<SessionType> type =
              rs.wasNull() ? Optional.empty() : Optional.of(catalog.sessionType(typeId));
          int effortValue = rs.getInt("effort");
          OptionalInt effort = rs.wasNull() ? OptionalInt.empty() : OptionalInt.of(effortValue);
          return new LoggedSession(
              rs.getObject("started_at", LocalDateTime.class),
              rs.getInt("minutes"),
              type,
              effort,
              Optional.ofNullable(rs.getString("planned_session_id")));
        })
        .list();
  }
}
