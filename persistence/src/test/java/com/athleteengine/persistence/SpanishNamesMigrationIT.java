package com.athleteengine.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** V10 on a database used before it: what the Athlete stored keeps its meaning. */
@Testcontainers
class SpanishNamesMigrationIT {

  /** An accepted cut of Thursday Full Body, as a removed set records it. */
  private static final String AFTER_A_CUT =
      "R3_SYSTEMIC.CUT_INTENSITY.1." + base64("thu-full-body") + ".2026-12-17";

  @Container
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"));

  private final DriverManagerDataSource database = new DriverManagerDataSource();
  private final JdbcClient jdbc = JdbcClient.create(database);

  @BeforeEach
  void migrateToTheVersionBefore() {
    database.setUrl(POSTGRES.getJdbcUrl());
    database.setUsername(POSTGRES.getUsername());
    database.setPassword(POSTGRES.getPassword());
    Flyway before = Flyway.configure().dataSource(database).cleanDisabled(false).target("9").load();
    before.clean();
    before.migrate();
  }

  @Test
  void translatesTheSeededNames() {
    migrate();

    assertThat(names())
        .containsExactlyInAnyOrder(
            "Boxeo · Técnica",
            "Boxeo · Sparring",
            "Boxeo · Acondicionamiento",
            "Gimnasio · Torso (estético)",
            "Gimnasio · Torso",
            "Gimnasio · Torso y pierna",
            "Gimnasio · Pierna");
  }

  @Test
  void keepsWhatWasLoggedPlannedAndRankedOnTheSameTypesAndDisciplines() {
    jdbc.sql("update discipline set priority_rank = 1 where name = 'Gym'").update();
    jdbc.sql(
            """
            insert into logged_session (athlete_id, started_at, minutes, session_type_id, effort)
            select d.athlete_id, '2026-12-16 19:00', 60, t.id, 8
            from session_type t join discipline d on d.id = t.discipline_id
            where t.name = 'Conditioning'
            """)
        .update();
    List<Map<String, Object>> types = ids("session_type");
    List<Map<String, Object>> disciplines = ids("discipline");

    migrate();

    assertThat(ids("session_type")).isEqualTo(types);
    assertThat(ids("discipline")).isEqualTo(disciplines);
    assertThat(
            one(
                "select t.name from logged_session l join session_type t on t.id = l.session_type_id"))
        .isEqualTo("Acondicionamiento");
    assertThat(one("select name from discipline where priority_rank = 1")).isEqualTo("Gimnasio");
    assertThat(
            one(
                """
                select t.name from planned_session p join session_type t on t.id = p.session_type_id
                where p.session_id = 'thu-full-body'
                """))
        .isEqualTo("Torso y pierna");
  }

  @Test
  void leavesTheNamesTheAthleteAdded() {
    define("Boxing", "Pads");
    define("Boxing", "Lower");
    define("Football", "Technique");

    migrate();

    assertThat(names()).contains("Boxeo · Pads", "Boxeo · Lower", "Football · Technique");
  }

  @Test
  void leavesANameWhoseTranslationTheAthleteAlreadyUses() {
    define("boxeo", "Sombra");
    define("Gym", "TORSO");

    migrate();

    assertThat(names())
        .contains(
            "boxeo · Sombra",
            "Boxing · Acondicionamiento",
            "Gimnasio · TORSO",
            "Gimnasio · Upper",
            "Gimnasio · Torso (estético)");
  }

  @Test
  void keepsTheRemovedSetsOnTheirExercise() {
    define("Gym", "Core");
    define("Football", "Lower");
    String exercise = "0\0Peso muerto rumano con pausa en el suelo ¿¿??>>\0LOWER_BODY\0003\0rir:2";
    remove("2026-12-17", "", "Gym\0Full Body", exercise);
    remove("2026-12-24", AFTER_A_CUT, "Gym\0Upper (aesthetic)", exercise);
    remove("2026-12-31", "", "Gym\0Core", exercise);
    remove("2027-01-07", "", "Football\0Lower", exercise);

    migrate();

    assertThat(removed())
        .containsOnly(
            entry("2026-12-17", choice("2026-12-17", "", "Gimnasio\0Torso y pierna", exercise)),
            entry(
                "2026-12-24",
                choice("2026-12-24", AFTER_A_CUT, "Gimnasio\0Torso (estético)", exercise)),
            entry("2026-12-31", choice("2026-12-31", "", "Gimnasio\0Core", exercise)),
            entry("2027-01-07", choice("2027-01-07", "", "Football\0Lower", exercise)));
  }

  private void migrate() {
    Flyway.configure().dataSource(database).target("10").load().migrate();
  }

  private void define(String discipline, String type) {
    jdbc.sql(
            """
            insert into discipline (athlete_id, name) select id, ? from athlete
            on conflict do nothing
            """)
        .param(discipline)
        .update();
    jdbc.sql(
            """
            insert into session_type (discipline_id, name, systemic, lower_body, upper_body_impact)
            select id, ?, 'LOW', 'LOW', 'LOW' from discipline where name = ?
            """)
        .params(type, discipline)
        .update();
  }

  private void remove(String date, String decisions, String type, String exercise) {
    jdbc.sql(
            """
            insert into manual_reduction (athlete_id, planned_session_id, date, choice)
            select id, 'thu-full-body', ?::date, ? from athlete
            """)
        .params(date, choice(date, decisions, type, exercise))
        .update();
  }

  /** What the engine's ManualReduction stores for a removed set. */
  private static String choice(String date, String decisions, String type, String exercise) {
    return decisions + ":" + base64(String.join("\0", "thu-full-body", date, type, exercise));
  }

  private static String base64(String value) {
    return Base64.getUrlEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
  }

  private Map<String, String> removed() {
    return jdbc
        .sql("select date::text, choice from manual_reduction")
        .query((rs, row) -> Map.entry(rs.getString(1), rs.getString(2)))
        .list()
        .stream()
        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
  }

  private List<String> names() {
    return jdbc.sql(
            """
            select d.name || ' · ' || t.name
            from session_type t join discipline d on d.id = t.discipline_id
            """)
        .query(String.class)
        .list();
  }

  /** Every column but the name. */
  private List<Map<String, Object>> ids(String table) {
    List<Map<String, Object>> rows =
        jdbc.sql("select * from " + table + " order by id").query().listOfRows();
    rows.forEach(row -> row.remove("name"));
    return rows;
  }

  private String one(String sql) {
    return jdbc.sql(sql).query(String.class).single();
  }
}
