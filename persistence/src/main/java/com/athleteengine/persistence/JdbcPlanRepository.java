package com.athleteengine.persistence;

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
import com.athleteengine.engine.PlanHistory;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.PlanVersion;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.PrescribedExercise;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.Prescription;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcPlanRepository implements PlanRepository {

  private final JdbcClient jdbc;

  JdbcPlanRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional(readOnly = true)
  public PlanHistory history(AthleteId athlete) {
    var catalog = Catalog.of(jdbc, athlete);
    Map<SessionKey, List<PrescribedExercise>> exercises =
        jdbc
            .sql(
                """
                select e.* from prescribed_exercise e
                join plan_version v on v.id = e.plan_version_id
                where v.athlete_id = ?
                order by e.position
                """)
            .param(athlete.value())
            .query((rs, row) -> Map.entry(SessionKey.of(rs), exercise(rs)))
            .list()
            .stream()
            .collect(groupingBy(Map.Entry::getKey, mapping(Map.Entry::getValue, toList())));
    Map<Long, List<PlannedSession>> sessions =
        jdbc
            .sql(
                """
                select s.* from planned_session s
                join plan_version v on v.id = s.plan_version_id
                where v.athlete_id = ?
                order by s.position
                """)
            .param(athlete.value())
            .query((rs, row) ->
                Map.entry(rs.getLong("plan_version_id"), session(rs, catalog, exercises)))
            .list()
            .stream()
            .collect(groupingBy(Map.Entry::getKey, mapping(Map.Entry::getValue, toList())));
    Map<Long, LocalDateTime> versions = new LinkedHashMap<>();
    jdbc.sql("select id, applies_from from plan_version where athlete_id = ?")
        .param(athlete.value())
        .query((rs, row) ->
            Map.entry(rs.getLong("id"), rs.getObject("applies_from", LocalDateTime.class)))
        .list()
        .forEach(entry -> versions.put(entry.getKey(), entry.getValue()));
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
