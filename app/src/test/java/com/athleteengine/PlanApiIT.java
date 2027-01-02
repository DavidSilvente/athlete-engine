package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.UnplannedSessionLog;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.Sql.ExecutionPhase;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** GET /api/plan on the seeded week, on Thursday 17 December 2026 at 10:30 in Madrid. */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AfterThursdayBoxing.class})
// Cleans up afterwards too: other ITs share the database and expect the week untouched.
@Sql(scripts = "/clean-week.sql")
@Sql(scripts = "/clean-week.sql", executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
class PlanApiIT {

  private static final String THU_BOXING = "/api/sessions/thu-boxing/2026-12-17";
  private static final String THU_FULL_BODY = "/api/sessions/thu-full-body/2026-12-17";

  @Autowired MockMvcTester mvc;
  @Autowired MovableClock clock;
  @Autowired Logbook logbook;
  @Autowired AthleteRepository athletes;
  @Autowired JdbcClient jdbc;

  @BeforeEach
  void startRightAfterThursdayBoxing() {
    clock.moveTo(AfterThursdayBoxing.NOW);
  }

  @Test
  void signedOutItAnswers401() {
    assertThat(mvc.get().uri("/api/plan")).hasStatus(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void showsEachDayOfThisWeek() {
    clock.moveTo(Instant.parse("2026-12-16T11:00:00Z"));

    String plan = plan();

    assertThat(JsonPath.<Map<String, Object>>read(plan, "$")).containsOnlyKeys("today", "days");
    assertThat(JsonPath.<String>read(plan, "$.today")).isEqualTo("2026-12-16");
    assertThat(JsonPath.<List<String>>read(plan, "$.days[*].date"))
        .containsExactly(
            "2026-12-14",
            "2026-12-15",
            "2026-12-16",
            "2026-12-17",
            "2026-12-18",
            "2026-12-19",
            "2026-12-20");
    assertThat(JsonPath.<Map<String, Object>>read(plan, "$.days[0]"))
        .containsOnlyKeys("date", "sessions");
  }

  @Test
  void showsFixedBoxingWithItsTimeAndDuration() {
    String plan = plan();

    Map<String, Object> boxing = new HashMap<>();
    boxing.put("sessionId", "thu-boxing");
    boxing.put("date", "2026-12-17");
    boxing.put("time", "09:00");
    boxing.put("minutes", 60);
    boxing.put("title", "Boxeo");
    boxing.put("status", "open");
    boxing.put("effort", null);
    boxing.put("fixed", true);
    boxing.put("change", "");
    boxing.put("prescription", List.of());
    assertThat(JsonPath.<Map<String, Object>>read(plan, "$.days[3].sessions[0]")).isEqualTo(boxing);
    assertThat(JsonPath.<Map<String, Object>>read(plan, "$.days[3].sessions[1]"))
        .containsEntry("time", "17:00")
        .containsEntry("title", "Gimnasio · Torso y pierna")
        .containsEntry("fixed", false);
  }

  @Test
  void showsThePrescriptionOfEachGymSession() {
    String plan = plan();

    assertThat(JsonPath.<Integer>read(plan, "$.days[3].sessions[1].minutes")).isEqualTo(75);
    assertThat(JsonPath.<List<Object>>read(plan, "$.days[3].sessions[1].prescription"))
        .contains(percent("Back squat", 4, 80.0), reserve("Romanian deadlift", 3, 2));
    assertThat(JsonPath.<List<String>>read(plan, "$.days[*].sessions[*].title"))
        .contains("Gimnasio · Torso (estético)", "Gimnasio · Torso", "Gimnasio · Pierna");
    assertThat(JsonPath.<List<String>>read(plan, "$.days[*].sessions[*].prescription[*].name"))
        .contains("Standing calf raise");
  }

  @Test
  void showsWhatWasLoggedAndSkipped() {
    log("Sparring", 5);
    write("/api/sessions/fri-boxing/2026-12-18/skip", "");

    String plan = plan();

    assertThat(JsonPath.<Map<String, Object>>read(plan, "$.days[3].sessions[0]"))
        .containsEntry("sessionId", "thu-boxing")
        .containsEntry("date", "2026-12-17")
        .containsEntry("status", "logged")
        .containsEntry("title", "Boxeo · Sparring")
        .containsEntry("minutes", 60)
        .containsEntry("effort", 5)
        .containsEntry("fixed", true);
    assertThat(JsonPath.<String>read(plan, "$.days[4].sessions[0].status")).isEqualTo("skipped");
  }

  @Test
  void anAcceptedIntensityCutShowsItsAdjustedPrescription() {
    log("Acondicionamiento", 8);

    accept("CUT_INTENSITY");

    String plan = plan();
    assertThat(JsonPath.<Object>read(plan, "$.days[3].sessions[1].prescription[0]"))
        .isEqualTo(percent("Back squat", 4, 72.0));
    // The exchange still waits.
    assertThat(JsonPath.<String>read(plan, "$.days[3].sessions[1].change")).isEqualTo("proposed");
  }

  @ParameterizedTest
  @CsvSource({"EXCHANGE, '', 80", "EXCHANGE, CUT_INTENSITY, 72", "CUT_INTENSITY, EXCHANGE, 72"})
  void anAcceptedExchangeSwapsTheSessionsOfTheWeek(String first, String second, double bench) {
    log("Acondicionamiento", 8);
    String occurrence = body(THU_FULL_BODY);

    accept(occurrence, first);
    if (!second.isEmpty()) {
      accept(occurrence, second);
    }

    String plan = plan();
    assertThat(JsonPath.<String>read(plan, "$.days[3].sessions[1].time")).isEqualTo("17:00");
    assertThat(JsonPath.<String>read(plan, "$.days[3].sessions[1].title"))
        .isEqualTo("Gimnasio · Torso");
    assertThat(JsonPath.<Object>read(plan, "$.days[3].sessions[1].prescription[0]"))
        .isEqualTo(percent("Bench press", 4, bench));
    assertThat(JsonPath.<String>read(plan, "$.days[3].sessions[1].change"))
        .isEqualTo(second.isEmpty() ? "proposed" : "changed");
    assertThat(JsonPath.<List<String>>read(plan, "$.days[5].sessions[*].title"))
        .contains("Gimnasio · Torso y pierna");
  }

  @Test
  void showsProposalsWithoutStoringThem() {
    log("Acondicionamiento", 8);

    assertThat(JsonPath.<String>read(plan(), "$.days[3].sessions[1].change")).isEqualTo("proposed");

    assertThat(jdbc.sql("select count(*) from adjustment").query(Long.class).single()).isZero();
  }

  @Test
  void listsTheUnplannedSessionsAmongThoseOfTheirDayByTime() {
    var athlete = athletes.soleAthlete();
    var sparring =
        athletes.sessionTypes(athlete).stream()
            .filter(type -> type.name().equals("Sparring"))
            .findFirst()
            .orElseThrow();
    logbook.logUnplanned(
        athlete,
        new UnplannedSessionLog(LocalDateTime.parse("2026-12-15T11:00"), 90, sparring, 8),
        LocalDateTime.now(clock));

    String plan = plan();
    assertThat(JsonPath.<List<String>>read(plan, "$.days[1].sessions[*].time"))
        .containsExactly("09:00", "11:00", "17:00");
    assertThat(JsonPath.<Map<String, Object>>read(plan, "$.days[1].sessions[1]"))
        .containsEntry("sessionId", null)
        .containsEntry("date", "2026-12-15")
        .containsEntry("title", "Boxeo · Sparring")
        .containsEntry("minutes", 90)
        .containsEntry("status", "logged")
        .containsEntry("effort", 8)
        .containsEntry("fixed", false)
        .containsEntry("prescription", List.of());
  }

  private static Map<String, Object> percent(String name, int sets, double percent) {
    return dose(name, sets, percent, null);
  }

  private static Map<String, Object> reserve(String name, int sets, int reserve) {
    return dose(name, sets, null, reserve);
  }

  private static Map<String, Object> dose(
      String name, int sets, @Nullable Double percent, @Nullable Integer reserve) {
    Map<String, Object> dose = new HashMap<>();
    dose.put("name", name);
    dose.put("sets", sets);
    dose.put("percent", percent);
    dose.put("reserve", reserve);
    return dose;
  }

  private void log(String type, int effort) {
    write(
        THU_BOXING + "/log",
        "{\"effort\": %d, \"minutes\": 60, \"sessionType\": \"%s\"}".formatted(effort, type));
  }

  private void accept(String lever) {
    accept(body(THU_FULL_BODY), lever);
  }

  /** Accepts the proposal with {@code lever} of the occurrence in {@code proposals}. */
  private void accept(String proposals, String lever) {
    List<Object> keys =
        JsonPath.read(proposals, "$.adjustments.forThis[?(@.key.lever == '" + lever + "')].key");
    assertThat(keys).hasSize(1);
    write(
        THU_FULL_BODY + "/adjustments/accept",
        Configuration.defaultConfiguration().jsonProvider().toJson(Map.of("key", keys.getFirst())));
  }

  private void write(String uri, String json) {
    assertThat(
            mvc.post()
                .uri(uri)
                .with(user("athlete"))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
        .hasStatusOk();
  }

  private String plan() {
    return body("/api/plan");
  }

  private String body(String uri) {
    MvcTestResult result = mvc.get().uri(uri).with(user("athlete")).exchange();
    assertThat(result).hasStatusOk().hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }
}
