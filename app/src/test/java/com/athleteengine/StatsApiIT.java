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
  void withNothingLoggedTheWeekIsEmptyAndCountsWhatWasPlannedSoFar() {
    String stats = stats();

    assertThat(JsonPath.<Map<String, Object>>read(stats, "$"))
        .containsOnlyKeys("missing", "week", "weeks");
    assertThat(JsonPath.<Map<String, Object>>read(stats, "$.week"))
        .containsOnlyKeys("monday", "today", "areas", "sessions")
        .containsEntry("monday", "2026-12-14")
        .containsEntry("today", "2026-12-17")
        .containsEntry("sessions", List.of());
    for (int area = 0; area < 3; area++) {
      assertThat(levels(stats, area)).containsExactly("", "", "", "", "", "", "");
    }
    // Started so far: Monday, Tuesday (×2) and Thursday boxing; none logged.
    assertThat(weeks(stats)).containsExactly(week("2026-12-14", 0, 0, 4, 0, 0));
  }

  @Test
  void countsTheSessionsDoneAndTheAdjustmentsAccepted() {
    log("thu-boxing/2026-12-17", 8, "Acondicionamiento");
    post("/api/sessions/mon-boxing/2026-12-14/skip", "");
    decide("EXCHANGE", "reject");
    decide("CUT_INTENSITY", "accept");

    assertThat(weeks(stats())).containsExactly(week("2026-12-14", 60, 1, 4, 1, 2));
  }

  @Test
  void listsTheSessionsStillToLog() {
    assertThat(JsonPath.<List<Map<String, Object>>>read(stats(), "$.missing"))
        .singleElement()
        .satisfies(missing ->
            assertThat(missing)
                .containsEntry("sessionId", "thu-boxing")
                .containsEntry("date", "2026-12-17")
                .containsEntry("status", "open"));
  }

  @Test
  void nothingIsMissingBeforeAnythingStarted() {
    clock.moveTo(Instant.parse("2026-12-14T07:00:00Z"));

    assertThat(JsonPath.<List<Object>>read(stats(), "$.missing")).isEmpty();
  }

  @Test
  void showsWhereTheWeekHit() {
    logTheWeek();

    String stats = stats();

    assertThat(JsonPath.<List<String>>read(stats, "$.week.areas[*].axis"))
        .containsExactly("UPPER_BODY_IMPACT", "SYSTEMIC", "LOWER_BODY");
    assertThat(levels(stats, 0)).containsExactly("hard", "hard", "", "moderate", "", "", "");
    assertThat(levels(stats, 1)).containsExactly("hard", "moderate", "", "hard", "", "", "");
    assertThat(levels(stats, 2)).containsExactly("moderate", "", "", "hard", "", "", "");
  }

  @Test
  void listsTheSessionsDoneThisWeekOnly() {
    logTheWeek();

    assertThat(JsonPath.<List<Object>>read(stats(), "$.week.sessions"))
        .containsExactly(
            done("mon-boxing", "2026-12-14", "09:00", "Boxeo · Sparring", 60, 9),
            done("tue-boxing", "2026-12-15", "09:00", "Boxeo · Sparring", 60, 6),
            done(
                "tue-upper-aesthetic", "2026-12-15", "17:00", "Gimnasio · Torso (estético)", 75, 7),
            done("thu-boxing", "2026-12-17", "09:00", "Boxeo · Acondicionamiento", 60, 8));

    clock.moveTo(NEXT_THURSDAY);
    assertThat(JsonPath.<List<Object>>read(stats(), "$.week.sessions")).isEmpty();
  }

  @Test
  void addsUpTheMinutesOfEachWeekNewestFirst() {
    logTheWeek();
    clock.moveTo(NEXT_THURSDAY);
    log("thu-boxing/2026-12-24", 4, "Acondicionamiento");

    assertThat(weeks(stats()))
        .containsExactly(week("2026-12-21", 60, 1, 4, 0, 0), week("2026-12-14", 255, 4, 8, 0, 0));
  }

  @Test
  void anUnplannedSessionOfAnyDisciplineAddsItsMinutesButWasNotPlanned() {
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

    String stats = stats();

    assertThat(JsonPath.<List<Object>>read(stats, "$.week.sessions"))
        .containsExactly(done(null, "2026-12-16", "19:00", "Football · Match", 90, 5));
    assertThat(weeks(stats)).containsExactly(week("2026-12-14", 90, 0, 4, 0, 0));
  }

  @Test
  void theWeeksGoBackToTheFirstPlan() {
    clock.moveTo(Instant.parse("2027-02-04T09:30:00Z"));

    assertThat(JsonPath.<List<String>>read(stats(), "$.weeks[*].monday"))
        .hasSize(8)
        .startsWith("2027-02-01")
        .endsWith("2026-12-14");
  }

  @Test
  void withNothingEverPlannedThereIsNoWeek() {
    clock.moveTo(Instant.parse("2026-12-07T09:30:00Z"));

    String stats = stats();

    assertThat(JsonPath.<Object>read(stats, "$.week")).isNull();
    assertThat(weeks(stats)).isEmpty();
  }

  private static Map<String, Object> week(
      String monday, int minutes, int completed, int planned, int accepted, int decided) {
    return Map.of(
        "monday", monday,
        "minutes", minutes,
        "completed", completed,
        "planned", planned,
        "accepted", accepted,
        "decided", decided);
  }

  private static Map<String, Object> done(
      @Nullable String sessionId, String date, String time, String title, int minutes, int effort) {
    Map<String, Object> done = new HashMap<>();
    done.put("sessionId", sessionId);
    done.put("date", date);
    done.put("time", time);
    done.put("title", title);
    done.put("minutes", minutes);
    done.put("effort", effort);
    return done;
  }

  /** Monday to Thursday: two hard boxing Sessions, an easy one and a hard gym one. */
  private void logTheWeek() {
    log("mon-boxing/2026-12-14", 9, "Sparring");
    log("tue-boxing/2026-12-15", 6, "Sparring");
    post("/api/sessions/tue-upper-aesthetic/2026-12-15/log", "{\"effort\": 7, \"minutes\": 75}");
    log("thu-boxing/2026-12-17", 8, "Acondicionamiento");
  }

  private void log(String occurrence, int effort, String sessionType) {
    post(
        "/api/sessions/" + occurrence + "/log",
        "{\"effort\": %d, \"minutes\": 60, \"sessionType\": \"%s\"}"
            .formatted(effort, sessionType));
  }

  /** Accepts or rejects the proposal with {@code lever} on Thursday full body. */
  private void decide(String lever, String decision) {
    List<Object> keys =
        JsonPath.read(
            get(THU_FULL_BODY), "$.adjustments.forThis[?(@.key.lever == '" + lever + "')].key");
    assertThat(keys).hasSize(1);
    post(
        THU_FULL_BODY + "/adjustments/" + decision,
        Configuration.defaultConfiguration().jsonProvider().toJson(Map.of("key", keys.getFirst())));
  }

  private String stats() {
    return get("/api/stats");
  }

  private static List<Map<String, Object>> weeks(String stats) {
    return JsonPath.read(stats, "$.weeks");
  }

  /** How much each day loaded an area, Monday to Sunday. */
  private static List<String> levels(String stats, int area) {
    return JsonPath.read(stats, "$.week.areas[" + area + "].levels");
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
