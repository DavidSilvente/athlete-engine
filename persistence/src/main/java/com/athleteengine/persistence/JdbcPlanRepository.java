package com.athleteengine.persistence;

import static com.athleteengine.engine.PlanEditConflictException.Reason.EFFECTIVE_TIME_NOT_AVAILABLE;
import static com.athleteengine.engine.PlanEditConflictException.Reason.STALE_BASE;
import static java.time.temporal.ChronoUnit.MICROS;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.BodyRegion;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Intensity;
import com.athleteengine.engine.Intensity.PercentOfOneRepMax;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.Plan;
import com.athleteengine.engine.PlanEditConflictException;
import com.athleteengine.engine.PlanEditRepository;
import com.athleteengine.engine.PlanHistory;
import com.athleteengine.engine.PlanVersion;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.PrescribedExercise;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.Prescription;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcPlanRepository implements PlanEditRepository {

  private final JdbcClient jdbc;

  JdbcPlanRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional(readOnly = true)
  public PlanHistory history(AthleteId athlete) {
    // Anchor the read before loading children: a concurrent append cannot add a partial snapshot.
    Map<Long, LocalDateTime> versions = new LinkedHashMap<>();
    jdbc.sql("select id, applies_from from plan_version where athlete_id = ?")
        .param(athlete.value())
        .query((rs, row) ->
            Map.entry(rs.getLong("id"), rs.getObject("applies_from", LocalDateTime.class)))
        .list()
        .forEach(entry -> versions.put(entry.getKey(), entry.getValue()));
    if (versions.isEmpty()) {
      return new PlanHistory(List.of());
    }
    var catalog = Catalog.of(jdbc, athlete);
    Map<SessionKey, List<PrescribedExercise>> exercises =
        jdbc
            .sql(
                """
                select * from prescribed_exercise where plan_version_id in (:versions)
                order by position
                """)
            .param("versions", versions.keySet())
            .query((rs, row) -> Map.entry(SessionKey.of(rs), exercise(rs)))
            .list()
            .stream()
            .collect(groupingBy(Map.Entry::getKey, mapping(Map.Entry::getValue, toList())));
    Map<Long, List<PlannedSession>> sessions =
        jdbc
            .sql(
                """
                select * from planned_session where plan_version_id in (:versions)
                order by position
                """)
            .param("versions", versions.keySet())
            .query((rs, row) ->
                Map.entry(rs.getLong("plan_version_id"), session(rs, catalog, exercises)))
            .list()
            .stream()
            .collect(groupingBy(Map.Entry::getKey, mapping(Map.Entry::getValue, toList())));
    return new PlanHistory(
        versions.entrySet().stream()
            .map(version ->
                new PlanVersion(
                    version.getValue(),
                    new Plan(sessions.getOrDefault(version.getKey(), List.of()))))
            .toList());
  }

  @Override
  @Transactional
  public void save(AthleteId athlete, PlanVersion version) {
    lockPlan(athlete);
    insertVersion(athlete, version);
  }

  private long insertVersion(AthleteId athlete, PlanVersion version) {
    var catalog = Catalog.of(jdbc, athlete);
    long versionId;
    try {
      versionId =
          jdbc.sql("insert into plan_version (athlete_id, applies_from) values (?, ?) returning id")
              .params(athlete.value(), version.appliesFrom())
              .query(Long.class)
              .single();
    } catch (DuplicateKeyException e) {
      throw new IllegalArgumentException(
          "a Plan version already applies from " + version.appliesFrom(), e);
    }
    List<PlannedSession> planned = version.plan().sessions();
    for (int position = 0; position < planned.size(); position++) {
      insert(versionId, position, planned.get(position), catalog);
    }
    return versionId;
  }

  @Override
  @Transactional
  public PlanVersion appendEdit(
      AthleteId athlete, Optional<LocalDateTime> base, Plan proposed, Clock clock) {
    lockPlan(athlete);
    var latest =
        jdbc.sql(
                """
                select applies_from from plan_version where athlete_id = ?
                order by applies_from desc limit 1
                """)
            .param(athlete.value())
            .query(LocalDateTime.class)
            .optional();
    if (!latest.equals(base)) {
      throw new PlanEditConflictException(STALE_BASE);
    }
    var initial = effectiveTime(clock);
    if (latest.isPresent() && !initial.isAfter(latest.get())) {
      throw new PlanEditConflictException(EFFECTIVE_TIME_NOT_AVAILABLE);
    }
    long versionId = insertVersion(athlete, new PlanVersion(initial, proposed));
    // Any snapshot insert can block across a Session start. Finalize only this uncommitted row.
    var effective = effectiveTime(clock);
    if (effective.isBefore(initial)) {
      throw new PlanEditConflictException(EFFECTIVE_TIME_NOT_AVAILABLE);
    }
    if (effective.isAfter(initial)) {
      jdbc.sql("update plan_version set applies_from = ? where id = ?")
          .params(effective, versionId)
          .update();
    }
    return new PlanVersion(effective, proposed);
  }

  private static LocalDateTime effectiveTime(Clock clock) {
    var now = LocalDateTime.now(clock);
    if (now.isAfter(LocalDateTime.of(294276, 12, 31, 23, 59, 59, 999_999_000))) {
      // Ceiling would exceed PostgreSQL's last finite timestamp.
      throw new PlanEditConflictException(EFFECTIVE_TIME_NOT_AVAILABLE);
    }
    var effective = now.truncatedTo(MICROS);
    if (effective.isBefore(now)) {
      effective = effective.plus(1, MICROS);
    }
    return effective;
  }

  private void lockPlan(AthleteId athlete) {
    // The Athlete exists even before their first version. This lock does not block foreign-key
    // references to the Athlete; it only excludes other writers taking the same row lock.
    jdbc.sql("select id from athlete where id = ? for no key update")
        .param(athlete.value())
        .query((rs, row) -> rs.getObject(1))
        .single();
  }

  private void insert(long versionId, int position, PlannedSession planned, Catalog catalog) {
    Long typeId =
        planned instanceof PrescribedSession prescribed ? catalog.idOf(prescribed.type()) : null;
    jdbc.sql(
            """
            insert into planned_session (plan_version_id, session_id, position, day, start_time,
              duration_minutes, discipline_id, session_type_id)
            values (?, ?, ?, ?, ?, ?, ?, ?)
            """)
        .params(
            versionId,
            planned.id(),
            position,
            planned.day().name(),
            planned.time(),
            wholeMinutes(planned.duration()),
            catalog.idOf(planned.discipline()),
            typeId)
        .update();
    if (planned instanceof PrescribedSession prescribed) {
      List<PrescribedExercise> exercises = prescribed.prescription().exercises();
      for (int index = 0; index < exercises.size(); index++) {
        var exercise = exercises.get(index);
        jdbc.sql(
                """
                insert into prescribed_exercise (plan_version_id, session_id, position, name,
                  body_region, sets, reps_in_reserve, percent_of_one_rep_max)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """)
            .params(
                versionId,
                planned.id(),
                index,
                exercise.name(),
                exercise.region().name(),
                exercise.sets(),
                exercise.intensity() instanceof RepsInReserve rir ? rir.reps() : null,
                exercise.intensity() instanceof PercentOfOneRepMax percent
                    ? percent.percent()
                    : null)
            .update();
      }
    }
  }

  private static int wholeMinutes(Duration duration) {
    if (duration.toSecondsPart() != 0 || duration.toNanosPart() != 0) {
      throw new IllegalArgumentException("duration must be whole minutes: " + duration);
    }
    return Math.toIntExact(duration.toMinutes());
  }

  private static PlannedSession session(
      ResultSet rs, Catalog catalog, Map<SessionKey, List<PrescribedExercise>> exercises)
      throws SQLException {
    String id = rs.getString("session_id");
    var day = DayOfWeek.valueOf(rs.getString("day"));
    var time = rs.getObject("start_time", LocalTime.class);
    var duration = Duration.ofMinutes(rs.getInt("duration_minutes"));
    long typeId = rs.getLong("session_type_id");
    if (rs.wasNull()) {
      return new FixedSession(
          id, catalog.discipline(rs.getLong("discipline_id")), day, time, duration);
    }
    return new PrescribedSession(
        id,
        catalog.sessionType(typeId),
        day,
        time,
        duration,
        new Prescription(exercises.getOrDefault(SessionKey.of(rs), List.of())));
  }

  private static PrescribedExercise exercise(ResultSet rs) throws SQLException {
    int rir = rs.getInt("reps_in_reserve");
    Intensity intensity =
        rs.wasNull()
            ? new PercentOfOneRepMax(rs.getDouble("percent_of_one_rep_max"))
            : new RepsInReserve(rir);
    return new PrescribedExercise(
        rs.getString("name"),
        BodyRegion.valueOf(rs.getString("body_region")),
        rs.getInt("sets"),
        intensity);
  }

  /** A planned Session of one Plan version, as its exercises reference it. */
  private record SessionKey(long versionId, String sessionId) {
    static SessionKey of(ResultSet rs) throws SQLException {
      return new SessionKey(rs.getLong("plan_version_id"), rs.getString("session_id"));
    }
  }
}
