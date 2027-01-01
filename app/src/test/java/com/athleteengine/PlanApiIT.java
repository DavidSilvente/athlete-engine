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
import java.util.List;
import java.util.Map;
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
    assertThat(JsonPath.<List<String>>read(plan, "$.days[*].label"))
        .containsExactly(
            "Mon 14 Dec",
            "Tue 15 Dec",
            "Wed 16 Dec",
            "Thu 17 Dec",
            "Fri 18 Dec",
            "Sat 19 Dec",
            "Sun 20 Dec");
    assertThat(JsonPath.<List<String>>read(plan, "$.days[*].date"))
        .startsWith("2026-12-14")
        .endsWith("2026-12-20");
    assertThat(JsonPath.<Map<String, Object>>read(plan, "$.days[0]"))
        .containsOnlyKeys("date", "label", "sessions", "unplanned");
  }

  @Test
  void showsFixedBoxingWithItsTimeAndDuration() {
    String plan = plan();

    assertThat(JsonPath.<Map<String, Object>>read(plan, "$.days[3].sessions[0]"))
        .containsEntry("sessionId", "thu-boxing")
        .containsEntry("date", "2026-12-17")
        .containsEntry("time", "09:00")
        .containsEntry("title", "Boxing")
        .containsEntry("fixed", true)
        .containsEntry("minutes", 60);
    assertThat(JsonPath.<Map<String, Object>>read(plan, "$.days[3].sessions[1]"))
        .containsEntry("time", "17:00")
        .containsEntry("title", "Gym · Full Body")
        .containsEntry("fixed", false);
  }

  @Test
  void showsThePrescriptionOfEachGymSession() {
    String plan = plan();

    assertThat(JsonPath.<Integer>read(plan, "$.days[3].sessions[1].minutes")).isEqualTo(75);
    assertThat(JsonPath.<List<Object>>read(plan, "$.days[3].sessions[1].exercises"))
        .contains(
            Map.of("name", "Back squat", "dose", "4 × 80% 1RM"),
            Map.of("name", "Romanian deadlift", "dose", "3 × RIR 2"));
    assertThat(JsonPath.<List<String>>read(plan, "$.days[*].sessions[*].title"))
        .contains("Gym · Upper (aesthetic)", "Gym · Upper", "Gym · Lower");
    assertThat(JsonPath.<List<String>>read(plan, "$.days[*].sessions[*].exercises[*].name"))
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
        .containsEntry("status", "Logged")
        .containsEntry("chip", "Logged")
        .containsEntry("logged", "effort 5, 60 min, Boxing · Sparring · load 300");
    assertThat(JsonPath.<String>read(plan, "$.days[4].sessions[0].status")).isEqualTo("Skipped");
  }

  @Test
  void anAcceptedIntensityCutShowsItsAdjustedPrescription() {
    log("Conditioning", 8);

    accept("Cut intensity");

    assertThat(JsonPath.<Object>read(plan(), "$.days[3].sessions[1].exercises[0]"))
        .isEqualTo(Map.of("name", "Back squat", "dose", "4 × 72% 1RM"));
  }

  @ParameterizedTest
  @CsvSource({
    "Exchange, '', 4 × 80% 1RM",
    "Exchange, Cut intensity, 4 × 72% 1RM",
    "Cut intensity, Exchange, 4 × 72% 1RM"
  })
  void anAcceptedExchangeSwapsTheSessionsOfTheWeek(String first, String second, String bench) {
    log("Conditioning", 8);
    String occurrence = body(THU_FULL_BODY);

    accept(occurrence, first);
    if (!second.isEmpty()) {
      accept(occurrence, second);
    }

    String plan = plan();
    assertThat(JsonPath.<String>read(plan, "$.days[3].sessions[1].time")).isEqualTo("17:00");
    assertThat(JsonPath.<String>read(plan, "$.days[3].sessions[1].title")).isEqualTo("Gym · Upper");
    assertThat(JsonPath.<Object>read(plan, "$.days[3].sessions[1].exercises[0]"))
        .isEqualTo(Map.of("name", "Bench press", "dose", bench));
    assertThat(JsonPath.<List<String>>read(plan, "$.days[5].sessions[*].title"))
        .contains("Gym · Full Body");
  }

  @Test
  void showsProposalsWithoutStoringThem() {
    log("Conditioning", 8);

    assertThat(JsonPath.<String>read(plan(), "$.days[3].sessions[1].chip")).isEqualTo("Proposal");

    assertThat(jdbc.sql("select count(*) from adjustment").query(Long.class).single()).isZero();
  }

  @Test
  void listsTheUnplannedSessionsOfTheirDay() {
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

    assertThat(JsonPath.<List<Object>>read(plan(), "$.days[1].unplanned"))
        .containsExactly(
            Map.of(
                "time", "11:00",
                "title", "Boxing · Sparring",
                "minutes", 90,
                "logged", "effort 8 · load 720"));
  }

  private void log(String type, int effort) {
    write(
        THU_BOXING + "/log",
        "{\"effort\": %d, \"minutes\": 60, \"sessionType\": \"%s\"}".formatted(effort, type));
  }

  private void accept(String label) {
    accept(body(THU_FULL_BODY), label);
  }

  /** Accepts the proposal labelled {@code label} of the occurrence in {@code proposals}. */
  private void accept(String proposals, String label) {
    List<Object> keys =
        JsonPath.read(proposals, "$.adjustments.forThis[?(@.label == '" + label + "')].key");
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
