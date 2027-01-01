package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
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
  void showsTodayTheComingDaysAndWhatToLogFirst() {
    String home = home();

    assertThat(JsonPath.<Map<String, Object>>read(home, "$"))
        .containsOnlyKeys("greeting", "next", "decision", "week", "today", "coming");
    assertThat(JsonPath.<String>read(home, "$.greeting")).isEqualTo("Thursday 17 December");
    assertThat(JsonPath.<Map<String, Object>>read(home, "$.decision"))
        .containsOnlyKeys("title", "line", "action", "sessionId", "date")
        .containsEntry("title", "Log first")
        .containsEntry("action", "Log it");
    assertThat(JsonPath.<String>read(home, "$.decision.line"))
        .endsWith("to log before the engine proposes anything");
    assertThat(JsonPath.<String>read(home, "$.today.date")).isEqualTo("2026-12-17");
    assertThat(JsonPath.<String>read(home, "$.today.label")).isEqualTo("Today");
    assertThat(JsonPath.<List<Object>>read(home, "$.today.unplanned")).isEmpty();
    assertThat(JsonPath.<Map<String, Object>>read(home, "$.today.sessions[0]"))
        .containsOnlyKeys(
            "sessionId",
            "date",
            "time",
            "minutes",
            "title",
            "badge",
            "fixed",
            "status",
            "chip",
            "logged",
            "exercises")
        .containsEntry("sessionId", "thu-boxing")
        .containsEntry("date", "2026-12-17")
        .containsEntry("time", "09:00")
        .containsEntry("minutes", 60)
        .containsEntry("title", "Boxing")
        .containsEntry("badge", "BO")
        .containsEntry("fixed", true)
        .containsEntry("status", "")
        .containsEntry("chip", "Planned")
        .containsEntry("logged", null)
        .containsEntry("exercises", List.of());
    assertThat(JsonPath.<List<String>>read(home, "$.coming[*].label")).startsWith("Fri 18 Dec");
    assertThat(JsonPath.<List<String>>read(home, "$.coming[0].sessions[*].date"))
        .containsOnly("2026-12-18");
  }

  @Test
  void headlinesTheNextOccurrenceThatIsNotSkipped() {
    assertThat(JsonPath.<Map<String, Object>>read(home(), "$.next"))
        .isEqualTo(
            Map.of(
                "headline", "Today: Gym · Full Body at 17:00",
                "sessionId", "thu-full-body",
                "date", "2026-12-17"));

    assertThat(
            mvc.post()
                .uri("/api/sessions/thu-full-body/2026-12-17/skip")
                .with(user("athlete"))
                .with(csrf()))
        .hasStatusOk();

    assertThat(JsonPath.<String>read(home(), "$.next.headline")).startsWith("Tomorrow: Boxing at ");
  }

  @Test
  void marksWhatEachDayOfTheWeekHoldsAndSaysTheAdherence() {
    String home = home();

    assertThat(JsonPath.<List<String>>read(home, "$.week.days[*].date"))
        .containsExactly(
            "2026-12-14",
            "2026-12-15",
            "2026-12-16",
            "2026-12-17",
            "2026-12-18",
            "2026-12-19",
            "2026-12-20");
    assertThat(JsonPath.<List<Map<String, Object>>>read(home, "$.week.days[?(@.today == true)]"))
        .containsExactly(
            Map.of(
                "date",
                "2026-12-17",
                "weekday",
                "Thu",
                "dayOfMonth",
                17,
                "today",
                true,
                "marks",
                List.of(
                    Map.of("title", "Boxing", "kind", "Fixed", "logged", false),
                    Map.of("title", "Gym · Full Body", "kind", "prescribed", "logged", false))));
    assertThat(JsonPath.<String>read(home, "$.week.adherence")).isEqualTo("adherence 0 of 4");

    logThursdayBoxing();

    home = home();
    assertThat(JsonPath.<List<Boolean>>read(home, "$.week.days[3].marks[*].logged"))
        .containsExactly(true, false);
    assertThat(JsonPath.<String>read(home, "$.week.adherence")).isEqualTo("adherence 1 of 4");
  }

  private void logThursdayBoxing() {
    assertThat(
            mvc.post()
                .uri("/api/sessions/thu-boxing/2026-12-17/log")
                .with(user("athlete"))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"effort\": 8, \"minutes\": 60, \"sessionType\": \"Conditioning\"}"))
        .hasStatusOk();
  }

  @Test
  void showsTheLoggedSessionAndTheProposalItBrings() {
    logThursdayBoxing();

    String home = home();

    assertThat(JsonPath.<String>read(home, "$.today.sessions[0].status")).isEqualTo("Logged");
    assertThat(JsonPath.<String>read(home, "$.today.sessions[0].chip")).isEqualTo("Logged");
    assertThat(JsonPath.<String>read(home, "$.today.sessions[0].logged"))
        .isEqualTo("effort 8, 60 min, Boxing · Conditioning · load 480");
    assertThat(JsonPath.<String>read(home, "$.today.sessions[1].chip")).isEqualTo("Proposal");
    assertThat(JsonPath.<Map<String, Object>>read(home, "$.decision"))
        .isEqualTo(
            Map.of(
                "title", "2 Adjustments to decide",
                "line", "Exchange: Thu 17 Dec Gym · Full Body",
                "action", "Review",
                "sessionId", "thu-full-body",
                "date", "2026-12-17"));
  }

  @Test
  void listsTheUnplannedSessionsOfTheDay() {
    assertThat(
            mvc.post()
                .uri("/api/sessions/unplanned")
                .with(user("athlete"))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"date": "2026-12-17", "time": "08:00", "minutes": 90, "effort": 8,
                     "sessionType": "Boxing:Sparring"}\
                    """))
        .hasStatusOk();

    assertThat(JsonPath.<List<Object>>read(home(), "$.today.unplanned"))
        .containsExactly(
            Map.of(
                "time", "08:00",
                "title", "Boxing · Sparring",
                "minutes", 90,
                "logged", "effort 8 · load 720"));
  }

  @Test
  void signedOutItAnswers401() {
    assertThat(mvc.get().uri("/api/home")).hasStatus(HttpStatus.UNAUTHORIZED);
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
