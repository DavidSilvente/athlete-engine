package com.athleteengine.persistence;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.SessionType;
import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * An Athlete's Disciplines and Session types, by row id both ways, so that repositories can map
 * them to and from their foreign keys.
 */
final class Catalog {

  private final Map<Long, Discipline> disciplines = new HashMap<>();
  private final Map<Discipline, Long> disciplineIds = new HashMap<>();
  private final Map<Long, SessionType> sessionTypes = new HashMap<>();
  private final Map<SessionType, Long> sessionTypeIds = new HashMap<>();

  private Catalog() {}

  static Catalog of(JdbcClient jdbc, AthleteId athlete) {
    var catalog = new Catalog();
    jdbc.sql("select id, name from discipline where athlete_id = ?")
        .param(athlete.value())
        .query(rs -> {
          var discipline = new Discipline(rs.getString("name"));
          catalog.disciplines.put(rs.getLong("id"), discipline);
          catalog.disciplineIds.put(discipline, rs.getLong("id"));
        });
    jdbc.sql(
            """
            select t.id, t.discipline_id, t.name, t.systemic, t.lower_body, t.upper_body_impact
            from session_type t join discipline d on d.id = t.discipline_id
            where d.athlete_id = ?
            """)
        .param(athlete.value())
        .query(rs -> {
          var type =
              new SessionType(
                  catalog.disciplines.get(rs.getLong("discipline_id")),
                  rs.getString("name"),
                  new DemandProfile(
                      Level.valueOf(rs.getString("systemic")),
                      Level.valueOf(rs.getString("lower_body")),
                      Level.valueOf(rs.getString("upper_body_impact"))));
          catalog.sessionTypes.put(rs.getLong("id"), type);
          catalog.sessionTypeIds.put(type, rs.getLong("id"));
        });
    return catalog;
  }

  Discipline discipline(long id) {
    return disciplines.get(id);
  }

  SessionType sessionType(long id) {
    return sessionTypes.get(id);
  }

  /** The row id of {@code discipline}; it must be one the Athlete defined. */
  long idOf(Discipline discipline) {
    Long id = disciplineIds.get(discipline);
    if (id == null) {
      throw new IllegalArgumentException("unknown Discipline: " + discipline.name());
    }
    return id;
  }

  /** The row id of {@code type}; it must be one the Athlete defined, Demand profile included. */
  long idOf(SessionType type) {
    Long id = sessionTypeIds.get(type);
    if (id == null) {
      throw new IllegalArgumentException("unknown Session type: " + type);
    }
    return id;
  }

  Iterable<SessionType> sessionTypes() {
    return sessionTypes.values();
  }
}
