package com.athleteengine.persistence;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toCollection;

import com.athleteengine.engine.AdjustmentRule;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.DisciplinePriority;
import com.athleteengine.engine.Fraction;
import com.athleteengine.engine.IntensityCutSize;
import com.athleteengine.engine.Lever;
import com.athleteengine.engine.RuleSettings;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.VolumeCutSize;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcAthleteRepository implements AthleteRepository {

  private final JdbcClient jdbc;

  JdbcAthleteRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public AthleteId soleAthlete() {
    List<UUID> ids = jdbc.sql("select id from athlete").query(UUID.class).list();
    if (ids.size() != 1) {
      throw new IllegalStateException("expected exactly one Athlete, found " + ids.size());
    }
    return new AthleteId(ids.getFirst());
  }

  @Override
  public RuleSettings ruleSettings(AthleteId athlete) {
    Set<AdjustmentRule> activeRules =
        EnumSet.copyOf(
            jdbc.sql("select rule from active_rule where athlete_id = ?")
                .param(athlete.value())
                .query((rs, row) -> AdjustmentRule.valueOf(rs.getString("rule")))
                .list());
    Map<Axis, Set<Lever>> leversByAxis =
        jdbc
            .sql("select axis, lever from allowed_lever where athlete_id = ?")
            .param(athlete.value())
            .query((rs, row) ->
                Map.entry(Axis.valueOf(rs.getString("axis")), Lever.valueOf(rs.getString("lever"))))
            .list()
            .stream()
            .collect(
                groupingBy(
                    Map.Entry::getKey,
                    () -> new EnumMap<>(Axis.class),
                    mapping(Map.Entry::getValue, toCollection(() -> EnumSet.noneOf(Lever.class)))));
    return jdbc.sql("select * from rule_settings where athlete_id = ?")
        .param(athlete.value())
        .query((rs, row) ->
            new RuleSettings(
                activeRules,
                rs.getInt("hard_effort_threshold"),
                rs.getInt("priority_hard_effort_threshold"),
                rs.getInt("systemic_effort_threshold"),
                Duration.ofMinutes(rs.getInt("look_back_window_minutes")),
                leversByAxis,
                new VolumeCutSize(
                    new Fraction(
                        rs.getInt("sets_cut_numerator"), rs.getInt("sets_cut_denominator"))),
                new IntensityCutSize(
                    rs.getInt("added_reps_in_reserve"),
                    new Fraction(
                        rs.getInt("load_cut_numerator"), rs.getInt("load_cut_denominator")))))
        .single();
  }

  @Override
  public DisciplinePriority disciplinePriority(AthleteId athlete) {
    return new DisciplinePriority(
        jdbc.sql(
                """
                select name from discipline
                where athlete_id = ? and priority_rank is not null
                order by priority_rank
                """)
            .param(athlete.value())
            .query((rs, row) -> new Discipline(rs.getString("name")))
            .list());
  }

  @Override
  public List<Discipline> disciplines(AthleteId athlete) {
    return jdbc.sql("select name from discipline where athlete_id = ? order by lower(name), name")
        .param(athlete.value())
        .query((rs, row) -> new Discipline(rs.getString("name")))
        .list();
  }

  /**
   * Unranks every Discipline of the Athlete first, so that new ranks never clash with old ones
   * under the unique rank per Athlete, then ranks those in {@code priority} from 1.
   */
  @Override
  @Transactional
  public void rankDisciplines(AthleteId athlete, DisciplinePriority priority) {
    var ranked = new HashSet<String>();
    for (Discipline discipline : priority.ranking()) {
      String stored =
          jdbc.sql("select name from discipline where athlete_id = ? and lower(name) = lower(?)")
              .params(athlete.value(), discipline.name())
              .query(String.class)
              .optional()
              .orElseThrow(
                  () -> new IllegalArgumentException("Unknown Discipline: " + discipline.name()));
      if (!ranked.add(stored)) {
        throw new IllegalArgumentException(stored + " is ranked twice");
      }
    }
    jdbc.sql("update discipline set priority_rank = null where athlete_id = ?")
        .param(athlete.value())
        .update();
    List<Discipline> ranking = priority.ranking();
    for (int rank = 1; rank <= ranking.size(); rank++) {
      jdbc.sql(
              "update discipline set priority_rank = ? where athlete_id = ? and lower(name) = lower(?)")
          .params(rank, athlete.value(), ranking.get(rank - 1).name())
          .update();
    }
  }

  @Override
  public List<SessionType> sessionTypes(AthleteId athlete) {
    var types = new ArrayList<SessionType>();
    Catalog.of(jdbc, athlete).sessionTypes().forEach(types::add);
    return types;
  }

  /**
   * Adds the Discipline and the Session type unless the Athlete has them, matching names ignoring
   * case; a Session type of the same name with another Demand profile stays as it was, and is
   * refused after the fact.
   */
  @Override
  @Transactional
  public SessionType defineSessionType(AthleteId athlete, SessionType type) {
    jdbc.sql(
            """
            insert into discipline (athlete_id, name) values (?, ?)
            on conflict (athlete_id, lower(name)) do nothing
            """)
        .params(athlete.value(), type.discipline().name())
        .update();
    jdbc.sql(
            """
            insert into session_type (discipline_id, name, systemic, lower_body, upper_body_impact)
            select id, ?, ?, ?, ? from discipline where athlete_id = ? and lower(name) = lower(?)
            on conflict (discipline_id, lower(name)) do nothing
            """)
        .params(
            type.name(),
            type.demandProfile().systemic().name(),
            type.demandProfile().lowerBody().name(),
            type.demandProfile().upperBodyImpact().name(),
            athlete.value(),
            type.discipline().name())
        .update();
    SessionType defined =
        jdbc.sql(
                """
                select d.name as discipline, t.name, t.systemic, t.lower_body, t.upper_body_impact
                from session_type t join discipline d on d.id = t.discipline_id
                where d.athlete_id = ? and lower(d.name) = lower(?) and lower(t.name) = lower(?)
                """)
            .params(athlete.value(), type.discipline().name(), type.name())
            .query((rs, row) ->
                new SessionType(
                    new Discipline(rs.getString("discipline")),
                    rs.getString("name"),
                    new DemandProfile(
                        Level.valueOf(rs.getString("systemic")),
                        Level.valueOf(rs.getString("lower_body")),
                        Level.valueOf(rs.getString("upper_body_impact")))))
            .single();
    if (!defined.demandProfile().equals(type.demandProfile())) {
      throw new IllegalArgumentException(
          defined.displayName() + " is already defined, with another Demand profile");
    }
    return defined;
  }
}
