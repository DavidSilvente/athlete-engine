package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.UnplannedSessionLog;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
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

/**
 * GET /api/stats, as docs/api/stats.md defines it, on the seeded week, on Thursday 17 December 2026
 * at 10:30 in Madrid unless a test moves the clock. The seeded Plan applies from Monday 14
 * December, so there is one week until the clock reaches the next one.
 */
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
@Sql(
    statements = {
      "delete from session_type where name = 'Match'",
      "delete from discipline where name = 'Football'"
    })
@Sql(scripts = "/clean-week.sql", executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
@Sql(
    statements = {
      "delete from session_type where name = 'Match'",
      "delete from discipline where name = 'Football'"
    },
    executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
class StatsApiIT {

  private static final String THU_FULL_BODY = "/api/sessions/thu-full-body/2026-12-17";

  private static final Instant NEXT_THURSDAY = Instant.parse("2026-12-24T09:30:00Z");

  @Autowired MockMvcTester mvc;
  @Autowired MovableClock clock;
  @Autowired Logbook logbook;
  @Autowired AthleteRepository athletes;

  @BeforeEach
  void startRightAfterThursdayBoxing() {
    clock.moveTo(AfterThursdayBoxing.NOW);
  }

  @Test
  void signedOutItAnswers401() {
    assertThat(mvc.get().uri("/api/stats")).hasStatus(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void withNothingDecidedTheWeekShowsItsAdherenceAndNoAcceptanceRate() {
    String stats = stats();

    assertThat(JsonPath.<Map<String, Object>>read(stats, "$"))
        .containsOnlyKeys("logFirst", "alerts", "week", "earlier");
    assertThat(JsonPath.<Map<String, Object>>read(stats, "$.week"))
        .containsOnlyKeys(
            "range",
            "monday",
            "today",
            "days",
            "areas",
            "sessions",
            "hardThreshold",
            "hardNote",
            "training")
        .containsEntry("range", "Week of Mon 14 Dec · up to Thu 17 Dec")
        .containsEntry("monday", "2026-12-14")
        .containsEntry("today", "2026-12-17")
        .containsEntry("sessions", List.of());
    // Started so far: Monday, Tuesday (×2) and Thursday boxing; none logged.
    assertThat(training(stats))
        .containsOnlyKeys(
            "load",
            "lastWeek",
            "trendLabel",
            "heights",
            "disciplines",
            "adherence",
            "adherencePercent",
            "acceptance",
            "acceptancePercent")
        .containsEntry("adherence", "0 of 4")
        .containsEntry("adherencePercent", "0%")
        .containsEntry("acceptance", null)
        .containsEntry("acceptancePercent", null);
  }

  @Test
  void showsTheAcceptanceRateAndAdherenceOfTheWeek() {
    log("thu-boxing/2026-12-17", 8, "Conditioning");
    post("/api/sessions/mon-boxing/2026-12-14/skip", "");
    decide("Exchange", "reject");
    decide("Cut intensity", "accept");

    assertThat(training(stats()))
        .containsEntry("adherence", "1 of 4")
        .containsEntry("adherencePercent", "25%")
        .containsEntry("acceptance", "1 of 2")
        .containsEntry("acceptancePercent", "50%");
  }

  @Test
  void opensAskingForTheMissingLogFirst() {
    Map<String, Object> logFirst = JsonPath.read(stats(), "$.logFirst");

    assertThat(logFirst)
        .containsOnlyKeys("title", "line", "action", "sessionId", "date")
        .containsEntry("title", "Log first")
        .containsEntry("action", "Log it")
        .containsEntry("sessionId", "thu-boxing")
        .containsEntry("date", "2026-12-17");
    assertThat((String) logFirst.get("line"))
        .endsWith("to log before the engine proposes anything");
  }

  @Test
  void opensWithThePendingAdjustmentsAndTheirReasons() {
    log("thu-boxing/2026-12-17", 8, "Conditioning");

    String stats = stats();

    assertThat(JsonPath.<Object>read(stats, "$.logFirst")).isNull();
    assertThat(JsonPath.<Map<String, Object>>read(stats, "$.alerts[0]"))
        .containsOnlyKeys("line", "reason", "sessionId", "date")
        .containsEntry("sessionId", "thu-full-body")
        .containsEntry("date", "2026-12-17");
    assertThat(JsonPath.<List<String>>read(stats, "$.alerts[*].line"))
        .contains(
            "Exchange: Thu 17 Dec Gym · Full Body", "Cut intensity: Thu 17 Dec Gym · Full Body");
    assertThat(String.join(" ", JsonPath.<List<String>>read(stats, "$.alerts[*].reason")))
        .contains(
            "Boxing · Conditioning at effort 8 on Thu 09:00 loaded the lower body",
            "was systemically hard: cut the intensity of Gym · Full Body.");
  }

  @Test
  void hasNothingToWatchOutForBeforeAnythingStarted() {
    clock.moveTo(Instant.parse("2026-12-14T07:00:00Z"));

    String stats = stats();

    assertThat(JsonPath.<Object>read(stats, "$.logFirst")).isNull();
    assertThat(JsonPath.<List<Object>>read(stats, "$.alerts")).isEmpty();
  }

  @Test
  void showsWhereTheWeekHit() {
    logTheWeek();

    String stats = stats();

    assertThat(JsonPath.<List<String>>read(stats, "$.week.days[*].letter"))
        .containsExactly("M", "T", "W", "T", "F", "S", "S");
    assertThat(JsonPath.<List<String>>read(stats, "$.week.days[*].name"))
        .startsWith("Monday")
        .endsWith("Sunday");
    assertThat(JsonPath.<List<String>>read(stats, "$.week.areas[*].name"))
        .containsExactly("Upper body / impact", "Systemic", "Lower body");
    assertThat(JsonPath.<List<String>>read(stats, "$.week.areas[*].axis"))
        .containsExactly("UPPER_BODY_IMPACT", "SYSTEMIC", "LOWER_BODY");
    assertThat(cells(stats, 0)).containsExactly("9 hard", "7 hard", "", "8 moderate", "", "", "");
    assertThat(cells(stats, 1)).containsExactly("9 hard", "6 moderate", "", "8 hard", "", "", "");
    assertThat(cells(stats, 2)).containsExactly("9 moderate", "", "", "8 hard", "", "", "");
    assertThat(JsonPath.<List<Integer>>read(stats, "$.week.areas[*].hard"))
        .containsExactly(2, 2, 1);
    assertThat(JsonPath.<List<Integer>>read(stats, "$.week.areas[*].moderate"))
        .containsExactly(2, 1, 1);
    assertThat(JsonPath.<Integer>read(stats, "$.week.hardThreshold")).isEqualTo(7);
    assertThat(JsonPath.<String>read(stats, "$.week.hardNote"))
        .isEqualTo("Hard = effort 7 or more on a Session type rated High on that area.");

    clock.moveTo(NEXT_THURSDAY);
    assertThat(JsonPath.<String>read(stats(), "$.week.hardNote"))
        .isEqualTo(
            "Hard = effort 7 or more on a Session type rated High on that area."
                + " Last week: upper 2, systemic 2, lower 1.");
  }

  @Test
  void listsTheSessionsDoneThisWeekOnly() {
    logTheWeek();

    assertThat(JsonPath.<List<Object>>read(stats(), "$.week.sessions"))
        .containsExactly(
            done("2026-12-14", "Boxing · Sparring", 60, 9),
            done("2026-12-15", "Boxing · Sparring", 60, 6),
            done("2026-12-15", "Gym · Upper (aesthetic)", 75, 7),
            done("2026-12-17", "Boxing · Conditioning", 60, 8));

    clock.moveTo(NEXT_THURSDAY);
    assertThat(JsonPath.<List<Object>>read(stats(), "$.week.sessions")).isEmpty();
  }

  @Test
  void showsHowMuchYouTrained() {
    logTheWeek();

    String stats = stats();

    assertThat(training(stats))
        .containsEntry("load", "1,905")
        .containsEntry("lastWeek", null)
        .containsEntry("trendLabel", "This week: 1905")
        .containsEntry("heights", List.of(100))
        .containsEntry("adherence", "4 of 4")
        .containsEntry("adherencePercent", "100%");
    assertThat(JsonPath.<List<Object>>read(stats, "$.week.training.disciplines"))
        .containsExactly(
            Map.of("name", "Boxing", "load", "1,380", "share", 72),
            Map.of("name", "Gym", "load", "525", "share", 28));

    clock.moveTo(NEXT_THURSDAY);
    log("thu-boxing/2026-12-24", 4, "Conditioning");
    String next = stats();
    assertThat(training(next))
        .containsEntry("load", "240")
        .containsEntry("lastWeek", "vs 1,905 last week")
        .containsEntry("trendLabel", "Last 2 weeks: 1905, 240")
        .containsEntry("heights", List.of(100, 13));
    assertThat(JsonPath.<List<String>>read(next, "$.week.training.disciplines[*].name"))
        .containsExactly("Boxing");
  }

  @Test
  void showsTheLoadOfEveryDisciplineWhateverItIs() {
    logbook.logUnplanned(
        athletes.soleAthlete(),
        new UnplannedSessionLog(
            LocalDateTime.parse("2026-12-16T19:00"),
            90,
            new SessionType(
                new Discipline("Football"),
                "Match",
                new DemandProfile(Level.HIGH, Level.HIGH, Level.LOW)),
            5),
        LocalDateTime.now(clock));

    assertThat(JsonPath.<List<Object>>read(stats(), "$.week.training.disciplines"))
        .containsExactly(Map.of("name", "Football", "load", "450", "share", 100));
  }

  @Test
  void theTrendShowsAtMostSixWeeks() {
    clock.moveTo(Instant.parse("2027-02-04T09:30:00Z"));

    assertThat(training(stats()))
        .containsEntry("trendLabel", "Last 6 weeks: 0, 0, 0, 0, 0, 0")
        .containsEntry("heights", Collections.nCopies(6, 0));
  }

  @Test
  void keepsEarlierWeeksReachableWithoutTheCurrentOne() {
    logTheWeek();
    assertThat(JsonPath.<List<Object>>read(stats(), "$.earlier")).isEmpty();

    clock.moveTo(NEXT_THURSDAY);

    Map<String, Object> week = new LinkedHashMap<>();
    week.put("monday", "Mon 14 Dec");
    week.put("adherence", "4 of 8 completed (50%)");
    week.put("acceptance", "No Adjustments decided");
    week.put("load", "1,905");
    assertThat(JsonPath.<List<Object>>read(stats(), "$.earlier")).containsExactly(week);
  }

  @Test
  void aWeekWithNothingLoggedShowsAnEmptyGridAndNoLoad() {
    String stats = stats();

    for (int area = 0; area < 3; area++) {
      assertThat(cells(stats, area)).containsExactly("", "", "", "", "", "", "");
    }
    assertThat(JsonPath.<List<Integer>>read(stats, "$.week.areas[*].hard"))
        .containsExactly(0, 0, 0);
    assertThat(JsonPath.<List<Integer>>read(stats, "$.week.areas[*].moderate"))
        .containsExactly(0, 0, 0);
    assertThat(training(stats)).containsEntry("load", "0");
  }

  @Test
  void withNothingEverPlannedThereIsNoWeek() {
    clock.moveTo(Instant.parse("2026-12-07T09:30:00Z"));

    String stats = stats();

    assertThat(JsonPath.<Object>read(stats, "$.week")).isNull();
    assertThat(JsonPath.<List<Object>>read(stats, "$.earlier")).isEmpty();
  }

  private static Map<String, Object> done(String date, String title, int minutes, int effort) {
    return Map.of("date", date, "title", title, "minutes", minutes, "effort", effort);
  }

  /** Monday to Thursday: two hard boxing Sessions, an easy one and a hard gym one. */
  private void logTheWeek() {
    log("mon-boxing/2026-12-14", 9, "Sparring");
    log("tue-boxing/2026-12-15", 6, "Sparring");
    post("/api/sessions/tue-upper-aesthetic/2026-12-15/log", "{\"effort\": 7, \"minutes\": 75}");
    log("thu-boxing/2026-12-17", 8, "Conditioning");
  }

  private void log(String occurrence, int effort, String sessionType) {
    post(
        "/api/sessions/" + occurrence + "/log",
        "{\"effort\": %d, \"minutes\": 60, \"sessionType\": \"%s\"}"
            .formatted(effort, sessionType));
  }

  /** Accepts or rejects the proposal labelled {@code label} on Thursday full body. */
  private void decide(String label, String decision) {
    List<Object> keys =
        JsonPath.read(
            get(THU_FULL_BODY), "$.adjustments.forThis[?(@.label == '" + label + "')].key");
    assertThat(keys).hasSize(1);
    post(
        THU_FULL_BODY + "/adjustments/" + decision,
        Configuration.defaultConfiguration().jsonProvider().toJson(Map.of("key", keys.getFirst())));
  }

  private String stats() {
    return get("/api/stats");
  }

  private static Map<String, Object> training(String stats) {
    return JsonPath.read(stats, "$.week.training");
  }

  /** The cells of a grid row, Monday to Sunday, as "effort level". */
  private static List<String> cells(String stats, int area) {
    List<Map<String, String>> cells = JsonPath.read(stats, "$.week.areas[" + area + "].cells");
    return cells.stream()
        .map(cell -> (cell.get("effort") + " " + cell.get("level")).strip())
        .toList();
  }

  private String get(String uri) {
    MvcTestResult result = mvc.get().uri(uri).with(user("athlete")).exchange();
    assertThat(result).hasStatusOk().hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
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
}
