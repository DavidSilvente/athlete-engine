package com.athleteengine.persistence;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.OccurrenceConflictException;
import com.athleteengine.engine.OccurrenceConflictException.Existing;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.UnplannedSessionConflictException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcLoggedSessionRepository implements LoggedSessionRepository {

  private static final String ONE_LOG_PER_OCCURRENCE = "logged_session_one_per_occurrence";
  private static final String ONE_UNPLANNED_PER_MINUTE = "logged_session_one_unplanned_per_minute";

  private final JdbcClient jdbc;

  JdbcLoggedSessionRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional
  public void save(AthleteId athlete, LoggedSession session) {
    Long typeId = session.type().map(Catalog.of(jdbc, athlete)::idOf).orElse(null);
    Optional<OccurrenceKey> key = session.occurrenceKey();
    key.ifPresent(
        occurrence -> OccurrenceClaim.claim(jdbc, athlete, occurrence, OccurrenceClaim.Intent.LOG));
    try {
      insert(athlete, session, typeId);
    } catch (DuplicateKeyException e) {
      // The claim should keep a second log of an occurrence from ever reaching the insert; if one
      // bypassed it, the index refuses it, and that is the same "already logged" conflict.
      if (key.isPresent() && violates(e, ONE_LOG_PER_OCCURRENCE)) {
        throw new OccurrenceConflictException(key.get(), Existing.LOGGED);
      }
      if (key.isEmpty() && violates(e, ONE_UNPLANNED_PER_MINUTE)) {
        throw new UnplannedSessionConflictException(session.start());
      }
      throw e;
    }
  }

  @Override
  @Transactional
  public boolean correct(AthleteId athlete, LoggedSession corrected) {
    OccurrenceKey key = corrected.occurrenceKey().orElseThrow();
    Long typeId = corrected.type().map(Catalog.of(jdbc, athlete)::idOf).orElse(null);
    OccurrenceClaim.lock(jdbc, athlete, key);
    int updated =
        jdbc.sql(
                """
                update logged_session set minutes = ?, session_type_id = ?, effort = ?
                where athlete_id = ? and planned_session_id = ? and started_at::date = ?
                """)
            .params(
                corrected.minutes(),
                typeId,
                corrected.effort().isPresent() ? corrected.effort().getAsInt() : null,
                athlete.value(),
                key.plannedSessionId(),
                key.date())
            .update();
    return updated > 0;
  }

  @Override
  @Transactional
  public boolean correctUnplanned(AthleteId athlete, LocalDateTime start, LoggedSession corrected) {
    Long typeId = corrected.type().map(Catalog.of(jdbc, athlete)::idOf).orElse(null);
    try {
      int updated =
          jdbc.sql(
                  """
                  update logged_session
                  set started_at = ?, minutes = ?, session_type_id = ?, effort = ?
                  where athlete_id = ? and planned_session_id is null
                    and date_trunc('minute', started_at) = ?
                  """)
              .params(
                  corrected.start(),
                  corrected.minutes(),
                  typeId,
                  corrected.effort().isPresent() ? corrected.effort().getAsInt() : null,
                  athlete.value(),
                  start.truncatedTo(ChronoUnit.MINUTES))
              .update();
      return updated > 0;
    } catch (DuplicateKeyException e) {
      if (violates(e, ONE_UNPLANNED_PER_MINUTE)) {
        throw new UnplannedSessionConflictException(corrected.start());
      }
      throw e;
    }
  }

  @Override
  @Transactional
  public Optional<LoggedSession> removeUnplanned(AthleteId athlete, LocalDateTime start) {
    return jdbc.sql(
            """
            delete from logged_session
            where athlete_id = ? and planned_session_id is null
              and date_trunc('minute', started_at) = ?
            returning *
            """)
        .params(athlete.value(), start.truncatedTo(ChronoUnit.MINUTES))
        .query(loggedSession(athlete))
        .optional();
  }

  private void insert(AthleteId athlete, LoggedSession session, Long typeId) {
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

  /**
   * Whether the server refused the write for {@code constraint}. PostgreSQL quotes the constraint's
   * name in its message, untranslated whatever the server's language.
   */
  private static boolean violates(DuplicateKeyException e, String constraint) {
    String message = e.getMostSpecificCause().getMessage();
    return message != null && message.contains('"' + constraint + '"');
  }

  @Override
  @Transactional(readOnly = true)
  public List<LoggedSession> startedBetween(
      AthleteId athlete, LocalDateTime from, LocalDateTime to) {
    return jdbc.sql(
            """
            select * from logged_session
            where athlete_id = ? and started_at >= ? and started_at < ?
            order by started_at, id
            """)
        .params(athlete.value(), from, to)
        .query(loggedSession(athlete))
        .list();
  }

  private RowMapper<LoggedSession> loggedSession(AthleteId athlete) {
    var catalog = Catalog.of(jdbc, athlete);
    return (rs, row) -> {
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
    };
  }
}
