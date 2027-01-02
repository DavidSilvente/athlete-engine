package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.Sql.ExecutionPhase;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** GET /api/home on the seeded week, on Thursday 17 December 2026 at 10:30 in Madrid. */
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
class HomeApiIT {

  @Autowired MockMvcTester mvc;
  @Autowired MovableClock clock;

  @BeforeEach
  void startRightAfterThursdayBoxing() {
    clock.moveTo(AfterThursdayBoxing.NOW);
  }

  @Test
  void saysWhatIsMissingWhatTodayHoldsAndWhatIsNext() {
    String home = home();

    assertThat(JsonPath.<Map<String, Object>>read(home, "$"))
        .containsOnlyKeys("now", "recent", "missing", "pending", "today", "next");
    assertThat(JsonPath.<String>read(home, "$.now")).isEqualTo("2026-12-17T10:30");
    Map<String, Object> boxing = open("thu-boxing", "2026-12-17", "09:00", 60, "Boxeo");
    Map<String, Object> fullBody =
        open("thu-full-body", "2026-12-17", "17:00", 75, "Gimnasio · Torso y pierna");
    assertThat(list(home, "$.missing")).containsExactly(boxing);
    assertThat(list(home, "$.pending")).isEmpty();
    assertThat(list(home, "$.today")).containsExactly(boxing, fullBody);
    assertThat(JsonPath.<Map<String, Object>>read(home, "$.next")).isEqualTo(fullBody);
  }

  @Test
  void theNextSessionIsTheFirstNotSkippedEvenOnAnotherDay() {
    post("/api/sessions/thu-full-body/2026-12-17/skip", "");

    String home = home();

    assertThat(JsonPath.<Map<String, Object>>read(home, "$.next"))
        .isEqualTo(open("fri-boxing", "2026-12-18", "09:00", 60, "Boxeo"));
    assertThat(JsonPath.<String>read(home, "$.today[1].status")).isEqualTo("skipped");
  }

  @Test
  void saysHowTheLoggedSessionWasAndWhichSessionWaitsForADecision() {
    logThursdayBoxing();

    String home = home();

    Map<String, Object> boxing = open("thu-boxing", "2026-12-17", "09:00", 60, "Boxeo");
    boxing.put("title", "Boxeo · Acondicionamiento");
    boxing.put("status", "logged");
    boxing.put("effort", 8);
    assertThat(list(home, "$.today")).first().isEqualTo(boxing);
    assertThat(list(home, "$.missing")).isEmpty();
    // Two proposals change Thursday full body; it waits once.
    assertThat(list(home, "$.pending"))
        .containsExactly(
            open("thu-full-body", "2026-12-17", "17:00", 75, "Gimnasio · Torso y pierna"));
  }

  @Test
  void theMinutesOfALoggedSessionAreTheOnesLogged() {
    post(
        "/api/sessions/thu-boxing/2026-12-17/log",
        "{\"effort\": 3, \"minutes\": 45, \"sessionType\": \"Técnica\"}");

    assertThat(JsonPath.<Integer>read(home(), "$.today[0].minutes")).isEqualTo(45);
  }

  @Test
  void showsTheStrongestLoadOfTheLastThreeDaysAndTheSessionBehindIt() {
    assertThat(JsonPath.<List<Map<String, Object>>>read(home(), "$.recent"))
        .extracting("axis", "level", "session")
        .containsExactly(
            tuple("UPPER_BODY_IMPACT", "", null),
            tuple("SYSTEMIC", "", null),
            tuple("LOWER_BODY", "", null));

    // Monday is a fourth day back: it does not count. Tuesday does.
    log("mon-boxing/2026-12-14", 9, "Acondicionamiento");
    log("tue-boxing/2026-12-15", 8, "Sparring");
    log("thu-boxing/2026-12-17", 5, "Acondicionamiento");

    assertThat(JsonPath.<List<Map<String, Object>>>read(home(), "$.recent"))
        .extracting("axis", "level", "session")
        .containsExactly(
            tuple(
                "UPPER_BODY_IMPACT",
                "hard",
                Map.of("date", "2026-12-15", "title", "Boxeo · Sparring")),
            tuple("SYSTEMIC", "hard", Map.of("date", "2026-12-15", "title", "Boxeo · Sparring")),
            tuple(
                "LOWER_BODY",
                "moderate",
                Map.of("date", "2026-12-17", "title", "Boxeo · Acondicionamiento")));
  }

  @Test
  void theLastThreeDaysReachIntoLastWeek() {
    clock.moveTo(Instant.parse("2026-12-21T07:00:00Z"));
    log("sat-upper/2026-12-19", 8, null);

    assertThat(JsonPath.<Map<String, Object>>read(home(), "$.recent[0]"))
        .containsEntry("level", "hard")
        .containsEntry("session", Map.of("date", "2026-12-19", "title", "Gimnasio · Torso"));
  }

  @Test
  void listsTheUnplannedSessionsOfTodayAmongTheOthers() {
    post(
        "/api/sessions/unplanned",
        """
        {"date": "2026-12-17", "time": "08:00", "minutes": 90, "effort": 8,
         "sessionType": "Boxeo:Sparring"}\
        """);

    Map<String, Object> sparring = open(null, "2026-12-17", "08:00", 90, "Boxeo · Sparring");
    sparring.put("status", "logged");
    sparring.put("effort", 8);
    assertThat(list(home(), "$.today")).hasSize(3).first().isEqualTo(sparring);
  }

  @Test
  void signedOutItAnswers401() {
    assertThat(mvc.get().uri("/api/home")).hasStatus(HttpStatus.UNAUTHORIZED);
  }

  /** A Session nothing was logged for yet. */
  private static Map<String, Object> open(
      @Nullable String sessionId, String date, String time, int minutes, String title) {
    Map<String, Object> session = new HashMap<>();
    session.put("sessionId", sessionId);
    session.put("date", date);
    session.put("time", time);
    session.put("minutes", minutes);
    session.put("title", title);
    session.put("status", "open");
    session.put("effort", null);
    return session;
  }

  private static List<Map<String, Object>> list(String home, String path) {
    return JsonPath.read(home, path);
  }

  private void logThursdayBoxing() {
    log("thu-boxing/2026-12-17", 8, "Acondicionamiento");
  }

  private void log(String occurrence, int effort, @Nullable String type) {
    post(
        "/api/sessions/" + occurrence + "/log",
        "{\"effort\": %d, \"minutes\": 60%s}"
            .formatted(effort, type == null ? "" : ", \"sessionType\": \"" + type + "\""));
  }

  private void post(String uri, String json) {
    assertThat(
            mvc.post()
                .uri(uri)
                .with(user("athlete"))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
        .hasStatusOk();
  }

  private String home() {
    MvcTestResult result = mvc.get().uri("/api/home").with(user("athlete")).exchange();
    assertThat(result).hasStatusOk().hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }
}
