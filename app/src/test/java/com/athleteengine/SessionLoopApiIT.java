package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * The JSON API of one Session occurrence, as docs/api/session-loop.md defines it, on the seeded
 * week, on Thursday 17 December 2026 at 10:30 in Madrid.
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
@Sql(scripts = "/clean-week.sql", executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
class SessionLoopApiIT {

  private static final String THU_BOXING = "/api/sessions/thu-boxing/2026-12-17";
  private static final String THU_FULL_BODY = "/api/sessions/thu-full-body/2026-12-17";
  private static final String NOWHERE = "/api/sessions/thu-boxing/2026-12-18";
  private static final String UNREADABLE = "The request body could not be read.";
  private static final String NO_LONGER_PROPOSED = "This Adjustment is no longer proposed";
  private static final List<String> BOXING_TYPES = List.of("Conditioning", "Sparring", "Technique");
  private static final List<String> WRITES =
      List.of(
          "log",
          "correct",
          "not-done",
          "skip",
          "undo-skip",
          "remove-set",
          "adjustments/accept",
          "adjustments/reject");
  private static final String SOME_DECISION =
      """
      {"rule": "R3_SYSTEMIC", "lever": "CUT_INTENSITY",
       "occurrences": [{"sessionId": "thu-full-body", "date": "2026-12-17"}]}\
      """;

  @Autowired MockMvcTester mvc;
  @Autowired MovableClock clock;

  @BeforeEach
  void startRightAfterThursdayBoxing() {
    clock.moveTo(AfterThursdayBoxing.NOW);
  }

  @Test
  void showsAnOpenStartedFixedOccurrence() {
    String body = body(THU_BOXING);

    assertThat(JsonPath.<Map<String, Object>>read(body, "$"))
        .containsOnlyKeys(
            "sessionId",
            "date",
            "day",
            "time",
            "minutes",
            "title",
            "badge",
            "fixed",
            "exercises",
            "status",
            "logged",
            "canLog",
            "canSkip",
            "change",
            "reduced",
            "adjustmentsNotShown",
            "sessionTypes",
            "demand",
            "types",
            "log",
            "prescription",
            "exchangedFrom",
            "eased",
            "removeSetChoices",
            "accumulation",
            "missingLogs",
            "adjustments")
        .containsEntry("sessionId", "thu-boxing")
        .containsEntry("date", "2026-12-17")
        .containsEntry("day", "Thu 17 Dec")
        .containsEntry("time", "09:00")
        .containsEntry("minutes", 60)
        .containsEntry("title", "Boxing")
        .containsEntry("badge", "BO")
        .containsEntry("fixed", true)
        .containsEntry("exercises", List.of())
        .containsEntry("status", "open")
        .containsEntry("logged", null)
        .containsEntry("canLog", true)
        .containsEntry("canSkip", true)
        .containsEntry("change", null)
        .containsEntry("reduced", false)
        .containsEntry("adjustmentsNotShown", false)
        .containsEntry("sessionTypes", BOXING_TYPES)
        .containsEntry("removeSetChoices", List.of())
        .containsEntry("accumulation", List.of());
  }

  @Test
  void showsWhatToLogFirstAndTheSetsThatCanBeRemovedBeforeItStarts() {
    String body = body(THU_FULL_BODY);

    assertThat(read(body, "$.title")).isEqualTo("Gym · Full Body");
    assertThat(read(body, "$.canLog")).isEqualTo(false);
    assertThat(read(body, "$.sessionTypes")).isEqualTo(List.of());
    assertThat(read(body, "$.exercises[0]"))
        .isEqualTo(Map.of("name", "Back squat", "dose", "4 × 80% 1RM"));
    assertThat(read(body, "$.removeSetChoices[0].name")).isEqualTo("Back squat");
    assertThat(read(body, "$.removeSetChoices[0].dose")).isEqualTo("4 × 80% 1RM");
    assertThat(JsonPath.<String>read(body, "$.removeSetChoices[0].exercise")).isNotBlank();
    assertThat(read(body, "$.missingLogs[?(@.sessionId == 'thu-boxing')]"))
        .isEqualTo(
            List.of(
                Map.of(
                    "day", "Thu 17 Dec",
                    "time", "09:00",
                    "discipline", "Boxing",
                    "what", "effort and Session type",
                    "sessionId", "thu-boxing",
                    "date", "2026-12-17")));
    assertThat(read(body, "$.adjustments"))
        .isEqualTo(Map.of("forThis", List.of(), "other", List.of()));
  }

  @Test
  void showsTheProposalsThatChangeTheOccurrenceAndTheOthers() {
    logThursdayBoxing("Conditioning", 8);

    String body = body(THU_FULL_BODY);

    Map<String, Object> cut = proposal(body, "Cut intensity");
    assertThat(cut)
        .containsOnlyKeys(
            "key",
            "label",
            "occurrences",
            "reason",
            "proposed",
            "comparison",
            "sessions",
            "from",
            "to")
        .containsEntry("occurrences", List.of("Thu 17 Dec Gym · Full Body"));
    assertThat(cut.get("key"))
        .asInstanceOf(InstanceOfAssertFactories.MAP)
        .containsOnlyKeys("rule", "lever", "occurrences")
        .containsEntry("lever", "CUT_INTENSITY")
        .containsEntry(
            "occurrences", List.of(Map.of("sessionId", "thu-full-body", "date", "2026-12-17")));
    assertThat(cut.get("reason")).asString().contains("systemically hard");
    assertThat(read(body, "$.adjustments.forThis[?(@.label == 'Cut intensity')].proposed[0]"))
        .isEqualTo(List.of(Map.of("name", "Back squat", "dose", "4 × 72% 1RM")));
    assertThat(read(body, "$.adjustments.forThis[?(@.label == 'Cut intensity')].comparison[0]"))
        .isEqualTo(
            List.of(
                Map.of("name", "Back squat", "planned", "4 × 80% 1RM", "proposed", "4 × 72% 1RM")));

    String boxing = body(THU_BOXING);
    assertThat(read(boxing, "$.adjustments.forThis")).isEqualTo(List.of());
    assertThat(JsonPath.<List<String>>read(boxing, "$.adjustments.other[*].label"))
        .containsExactlyInAnyOrder("Exchange", "Cut intensity");
    assertThat(read(boxing, "$.adjustments.other[?(@.label == 'Cut intensity')].comparison[*]"))
        .isEqualTo(List.of());
  }

  @Test
  void givesTheDemandOfWhatCanBeLoggedAndWhatWasLogged() {
    String open = body(THU_BOXING);
    assertThat(read(open, "$.demand")).isNull();
    assertThat(read(open, "$.log")).isNull();
    assertThat(read(open, "$.types[*].name")).isEqualTo(BOXING_TYPES);
    assertThat(read(open, "$.types[1].demand"))
        .isEqualTo(Map.of("upperBodyImpact", "HIGH", "lowerBody", "MEDIUM", "systemic", "HIGH"));

    logThursdayBoxing("Sparring", 5);

    assertThat(read(body(THU_BOXING), "$.log"))
        .isEqualTo(Map.of("effort", 5, "minutes", 60, "sessionType", "Sparring"));
  }

  @Test
  void givesThePrescriptionAsNumbers() {
    String body = body(THU_FULL_BODY);

    assertThat(read(body, "$.demand"))
        .isEqualTo(Map.of("upperBodyImpact", "MEDIUM", "lowerBody", "HIGH", "systemic", "MEDIUM"));
    Map<String, Object> squat = exercise("Back squat", 4, 80.0, null);
    Map<String, Object> deadlift = exercise("Romanian deadlift", 3, null, 2);
    assertThat(JsonPath.<List<Object>>read(body, "$.prescription")).startsWith(squat, deadlift);
    assertThat(read(body, "$.removeSetChoices[0].sets")).isEqualTo(4);
    assertThat(read(body, "$.exchangedFrom")).isNull();
    assertThat(read(body, "$.eased")).isEqualTo(false);
  }

  @Test
  void givesWhatEachProposalWouldChange() {
    logThursdayBoxing("Conditioning", 8);

    // The same facts wherever the proposal is read from.
    for (String proposals :
        List.of(
            JsonPath.parse(body(THU_FULL_BODY)).read("$.adjustments.forThis").toString(),
            JsonPath.parse(body(THU_BOXING)).read("$.adjustments.other").toString())) {
      Map<String, Object> cut = lever(proposals, "CUT_INTENSITY");
      assertThat(cut.get("sessions"))
          .isEqualTo(List.of(session("thu-full-body", "2026-12-17", "17:00", "Gym · Full Body")));
      assertThat(cut.get("from"))
          .asInstanceOf(InstanceOfAssertFactories.LIST)
          .startsWith(exercise("Back squat", 4, 80.0, null));
      assertThat(cut.get("to"))
          .asInstanceOf(InstanceOfAssertFactories.LIST)
          .startsWith(exercise("Back squat", 4, 72.0, null));
      Map<String, Object> exchange = lever(proposals, "EXCHANGE");
      assertThat(exchange.get("sessions"))
          .isEqualTo(
              List.of(
                  session("thu-full-body", "2026-12-17", "17:00", "Gym · Full Body"),
                  session("sat-upper", "2026-12-19", "10:00", "Gym · Upper")));
      assertThat(exchange.get("from")).isEqualTo(List.of());
    }
  }

  @Test
  void saysWhatAnAcceptedProposalChanged() {
    logThursdayBoxing("Conditioning", 8);
    assertThat(post(THU_FULL_BODY + "/adjustments/accept", decision("Cut intensity", null)))
        .hasStatusOk();
    assertThat(read(body(THU_FULL_BODY), "$.eased")).isEqualTo(true);
    assertThat(read(body(THU_FULL_BODY), "$.exchangedFrom")).isNull();
  }

  @Test
  void saysWhatAnExchangedSessionWasPlannedAs() {
    logThursdayBoxing("Conditioning", 8);
    assertThat(post(THU_FULL_BODY + "/adjustments/accept", decision("Exchange", null)))
        .hasStatusOk();

    String exchanged = body(THU_FULL_BODY);
    assertThat(read(exchanged, "$.exchangedFrom")).isEqualTo("Gym · Full Body");
    assertThat(read(exchanged, "$.eased")).isEqualTo(false);
    assertThat(read(exchanged, "$.demand.upperBodyImpact")).isEqualTo("HIGH");
  }

  private static Map<String, Object> exercise(
      String name, int sets, @Nullable Double percent, @Nullable Integer reserve) {
    Map<String, Object> exercise = new HashMap<>();
    exercise.put("name", name);
    exercise.put("sets", sets);
    exercise.put("percent", percent);
    exercise.put("reserve", reserve);
    return exercise;
  }

  private static Map<String, Object> session(
      String sessionId, String date, String time, String title) {
    return Map.of("sessionId", sessionId, "date", date, "time", time, "title", title);
  }

  private static Map<String, Object> lever(String proposals, String lever) {
    List<Map<String, Object>> found =
        JsonPath.read(proposals, "$[?(@.key.lever == '" + lever + "')]");
    assertThat(found).hasSize(1);
    return found.getFirst();
  }

  @Test
  void showsTheAccumulationBeforeAnOccurrenceThatHasNotStarted() {
    assertThat(log("/api/sessions/tue-boxing/2026-12-15", effort(8, "Sparring"))).hasStatusOk();
    logThursdayBoxing("Sparring", 8);

    assertThat(
            read(
                body("/api/sessions/sat-upper/2026-12-19"),
                "$.accumulation[?(@.axis == 'UPPER_BODY_IMPACT')]"))
        .isEqualTo(
            List.of(
                Map.of(
                    "axis",
                    "UPPER_BODY_IMPACT",
                    "label",
                    "Upper body / impact",
                    "recent",
                    2,
                    "previous",
                    0,
                    "sustained",
                    false)));
  }

  @Test
  void saysAdjustmentsAreNotShownForAnOccurrenceTwoWeeksBack() {
    clock.moveTo(Instant.parse("2026-12-31T09:30:00Z"));

    assertThat(read(body(THU_FULL_BODY), "$.adjustmentsNotShown")).isEqualTo(true);
  }

  @Test
  void anUnknownOccurrenceIsNotFoundByEveryEndpoint() {
    String detail = "thu-boxing has no occurrence on 2026-12-18";
    assertProblem(get(NOWHERE), HttpStatus.NOT_FOUND, "Not Found", detail, NOWHERE);
    Map<String, String> requests =
        Map.of(
            "log",
            effort(8, "Sparring"),
            "correct",
            effort(8, "Sparring"),
            "not-done",
            "",
            "skip",
            "",
            "undo-skip",
            "",
            "remove-set",
            "{\"exercise\": \"x\"}",
            "adjustments/accept",
            "{\"key\": " + SOME_DECISION + "}",
            "adjustments/reject",
            "{\"key\": " + SOME_DECISION + "}");
    requests.forEach((write, request) ->
        assertProblem(
            post(NOWHERE + "/" + write, request),
            HttpStatus.NOT_FOUND,
            "Not Found",
            detail,
            NOWHERE + "/" + write));
  }

  @Test
  void loggingAnswersTheLoggedOccurrence() {
    MvcTestResult result = logThursdayBoxing("Conditioning", 8);

    assertThat(result).hasStatusOk();
    assertThat(read(text(result), "$.status")).isEqualTo("logged");
    assertThat(read(text(result), "$.logged"))
        .isEqualTo("effort 8, 60 min, Boxing · Conditioning · load 480");
    assertThat(read(text(result), "$.canLog")).isEqualTo(false);
    assertThat(read(text(result), "$.canSkip")).isEqualTo(false);
    assertThat(read(body(THU_BOXING), "$.status")).isEqualTo("logged");
  }

  @Test
  void correctingAnswersTheOccurrenceWithItsNewLogAndWithoutTheOldProposals() {
    logThursdayBoxing("Conditioning", 8);
    assertThat(JsonPath.<List<Object>>read(body(THU_FULL_BODY), "$.adjustments.forThis"))
        .isNotEmpty();

    MvcTestResult result =
        post(
            THU_BOXING + "/correct",
            "{\"effort\": 3, \"minutes\": 45, \"sessionType\": \"Technique\"}");

    assertThat(result).hasStatusOk();
    assertThat(read(text(result), "$.logged"))
        .isEqualTo("effort 3, 45 min, Boxing · Technique · load 135");
    assertThat(read(body(THU_BOXING), "$.logged")).isEqualTo(read(text(result), "$.logged"));
    assertThat(JsonPath.<List<Object>>read(body(THU_FULL_BODY), "$.adjustments.forThis")).isEmpty();
  }

  @Test
  @Transactional
  void correctingMayDefineANewSessionType() {
    logThursdayBoxing("Sparring", 5);

    MvcTestResult result =
        post(
            THU_BOXING + "/correct",
            """
            {"effort": 5, "minutes": 60,
             "newSessionType": {"name": "Pads", "systemic": "HIGH", "lowerBody": "MEDIUM",
                                "upperBodyImpact": "HIGH"}}\
            """);

    assertThat(result).hasStatusOk();
    assertThat(read(text(result), "$.logged"))
        .isEqualTo("effort 5, 60 min, Boxing · Pads · load 300");
  }

  @Test
  void anInvalidCorrectionIsRefusedAndKeepsTheLog() {
    logThursdayBoxing("Sparring", 5);

    assertProblem(
        post(THU_BOXING + "/correct", "{\"effort\": 5, \"minutes\": 60}"),
        HttpStatus.BAD_REQUEST,
        "Bad Request",
        "thu-boxing on 2026-12-17 is a Fixed session: log its Session type",
        THU_BOXING + "/correct");
    assertProblem(
        post(THU_BOXING + "/correct", effort(11, "Sparring")),
        HttpStatus.BAD_REQUEST,
        "Bad Request",
        "effort must be on the CR-10 scale: 11",
        THU_BOXING + "/correct");
    assertThat(read(body(THU_BOXING), "$.logged"))
        .isEqualTo("effort 5, 60 min, Boxing · Sparring · load 300");
  }

  @Test
  void anOpenOccurrenceCannotBeCorrectedAndDefinesNoType() {
    assertConflict(
        post(
            THU_BOXING + "/correct",
            """
            {"effort": 5, "minutes": 60,
             "newSessionType": {"name": "Ghost", "systemic": "LOW", "lowerBody": "LOW",
                                "upperBodyImpact": "LOW"}}\
            """),
        "thu-boxing on 2026-12-17 is not logged, so it cannot be corrected",
        THU_BOXING + "/correct");
    assertThat(read(body(THU_BOXING), "$.status")).isEqualTo("open");
    assertThat(read(body(THU_BOXING), "$.sessionTypes")).isEqualTo(BOXING_TYPES);
  }

  @Test
  void aLoggedOccurrenceThatWasNotDoneIsSkippedAndCanBeOpenedAgain() {
    logThursdayBoxing("Conditioning", 8);

    MvcTestResult notDone = post(THU_BOXING + "/not-done", "");
    assertThat(notDone).hasStatusOk();
    assertThat(read(text(notDone), "$.status")).isEqualTo("skipped");
    assertThat(read(text(notDone), "$.logged")).isNull();

    MvcTestResult undone = post(THU_BOXING + "/undo-skip", "");
    assertThat(undone).hasStatusOk();
    assertThat(read(text(undone), "$.status")).isEqualTo("open");
    assertThat(read(text(undone), "$.canLog")).isEqualTo(true);
    assertThat(logThursdayBoxing("Sparring", 5)).hasStatusOk();
  }

  @Test
  @Transactional
  void loggingWithANewSessionTypeDefinesItAndABlankListedOneCountsAsAbsent() {
    MvcTestResult result =
        log(
            THU_BOXING,
            """
            {"effort": 5, "minutes": 60, "sessionType": " ",
             "newSessionType": {"name": "Pads", "systemic": "HIGH", "lowerBody": "MEDIUM",
                                "upperBodyImpact": "HIGH"}}\
            """);

    assertThat(result).hasStatusOk();
    assertThat(read(text(result), "$.logged"))
        .isEqualTo("effort 5, 60 min, Boxing · Pads · load 300");
    assertThat(JsonPath.<List<String>>read(text(result), "$.sessionTypes")).contains("Pads");
  }

  @Test
  void aBlankNewSessionTypeCountsAsAbsent() {
    assertThat(
            log(
                THU_BOXING,
                """
                {"effort": 5, "minutes": 60, "sessionType": "Sparring",
                 "newSessionType": {"name": "", "systemic": null}}\
                """))
        .hasStatusOk();
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = ';',
      quoteCharacter = '`',
      textBlock =
          """
          {}; Choose an effort on the CR-10 scale, from 0 to 10.
          {"effort": null, "minutes": null}; Choose an effort on the CR-10 scale, from 0 to 10.
          {"effort": 8, "sessionType": "Pads", "newSessionType": {"name": "X"}}; Enter the minutes as a whole number.
          {"effort": 8, "minutes": 60, "sessionType": "Pads", "newSessionType": {"name": "X"}}; Choose a listed Session type or define a new one, not both.
          {"effort": 11, "minutes": 60, "sessionType": "Pads"}; Unknown Session type: Pads
          {"effort": 8, "minutes": 60, "newSessionType": {"name": " ", "systemic": "LOW", "lowerBody": "LOW", "upperBodyImpact": "LOW"}}; Name the Session type
          {"effort": 11, "minutes": 60, "newSessionType": {"name": "Pads", "systemic": "LOW", "lowerBody": "LOW"}}; Choose the Demand profile: low, medium or high on each axis.
          {"effort": 8, "minutes": 60, "newSessionType": {"name": "Pads", "systemic": "MAX", "lowerBody": "LOW", "upperBodyImpact": "LOW"}}; Choose the Demand profile: low, medium or high on each axis.
          {"effort": 11, "minutes": 60, "sessionType": "Sparring"}; effort must be on the CR-10 scale: 11
          {"effort": 8, "minutes": 0, "sessionType": "Sparring"}; minutes must be at least 1: 0
          {"effort": 8, "minutes": 60}; thu-boxing on 2026-12-17 is a Fixed session: log its Session type
          {"effort": 8, "minutes":; The request body could not be read.
          {"effort": "8", "minutes": 60, "sessionType": "Sparring"}; The request body could not be read.
          {"effort": 8.5, "minutes": 60, "sessionType": "Sparring"}; The request body could not be read.
          {"effort": 8, "minutes": "an hour"}; The request body could not be read.
          null; The request body could not be read.
          """)
  void anInvalidLogIsRefusedAndStoresNothing(String request, String detail) {
    assertRefusedLog(request, detail);
  }

  @ParameterizedTest
  @CsvSource({
    "11, 60, effort must be on the CR-10 scale: 11",
    "8, 0, minutes must be at least 1: 0"
  })
  void aRefusedLogWithANewSessionTypeDefinesNoType(int effort, int minutes, String detail) {
    assertRefusedLog(
        """
        {"effort": %d, "minutes": %d,
         "newSessionType": {"name": "Intervals", "systemic": "LOW", "lowerBody": "LOW",
                            "upperBodyImpact": "LOW"}}\
        """
            .formatted(effort, minutes),
        detail);
  }

  private void assertRefusedLog(String request, String detail) {
    assertProblem(
        log(THU_BOXING, request),
        HttpStatus.BAD_REQUEST,
        "Bad Request",
        detail,
        THU_BOXING + "/log");
    String after = body(THU_BOXING);
    assertThat(read(after, "$.status")).isEqualTo("open");
    assertThat(read(after, "$.sessionTypes")).isEqualTo(BOXING_TYPES);
  }

  @Test
  void onlyAFixedSessionCanDefineANewSessionType() {
    assertProblem(
        log(
            THU_FULL_BODY,
            "{\"effort\": 8, \"minutes\": 60, \"newSessionType\": {\"name\": \"X\"}}"),
        HttpStatus.BAD_REQUEST,
        "Bad Request",
        "Only a Fixed session can define a new Session type here.",
        THU_FULL_BODY + "/log");
    assertThat(read(body(THU_FULL_BODY), "$.status")).isEqualTo("open");
  }

  @Test
  void anOccurrenceThatHasNotStartedCannotBeLogged() {
    assertConflict(
        log(THU_FULL_BODY, "{\"effort\": 6, \"minutes\": 60}"),
        "thu-full-body on 2026-12-17 has not started yet",
        THU_FULL_BODY + "/log");
    assertThat(read(body(THU_FULL_BODY), "$.status")).isEqualTo("open");
  }

  @Test
  void aSkippedOccurrenceCannotBeLogged() {
    MvcTestResult skipped = post(THU_BOXING + "/skip", "");
    assertThat(skipped).hasStatusOk();
    assertThat(read(text(skipped), "$.status")).isEqualTo("skipped");
    assertThat(read(text(skipped), "$.canSkip")).isEqualTo(false);

    assertConflict(
        logThursdayBoxing("Sparring", 5),
        "thu-boxing on 2026-12-17 is skipped, so it cannot be logged",
        THU_BOXING + "/log");
    assertThat(read(body(THU_BOXING), "$.status")).isEqualTo("skipped");
  }

  @Test
  void aLoggedOccurrenceCannotBeLoggedAgainNorSkipped() {
    assertThat(logThursdayBoxing("Sparring", 5)).hasStatusOk();

    assertConflict(
        logThursdayBoxing("Conditioning", 8),
        "thu-boxing on 2026-12-17 is already logged",
        THU_BOXING + "/log");
    assertConflict(
        post(THU_BOXING + "/skip", ""),
        "thu-boxing on 2026-12-17 is logged, so it cannot be skipped",
        THU_BOXING + "/skip");
    assertThat(read(body(THU_BOXING), "$.logged"))
        .isEqualTo("effort 5, 60 min, Boxing · Sparring · load 300");
  }

  @Test
  void removingASetLowersThatExercisesDose() {
    String choice = JsonPath.read(body(THU_FULL_BODY), "$.removeSetChoices[0].exercise");
    String request = "{\"exercise\": \"" + choice + "\"}";

    MvcTestResult result = post(THU_FULL_BODY + "/remove-set", request);

    assertThat(result).hasStatusOk();
    assertThat(read(text(result), "$.reduced")).isEqualTo(true);
    assertThat(read(text(result), "$.exercises[0].dose")).isEqualTo("3 × 80% 1RM");
    assertThat(read(text(result), "$.removeSetChoices")).isEqualTo(List.of());

    assertConflict(
        post(THU_FULL_BODY + "/remove-set", request),
        "You can no longer remove a set from that exercise.",
        THU_FULL_BODY + "/remove-set");
    assertThat(read(body(THU_FULL_BODY), "$.exercises[0].dose")).isEqualTo("3 × 80% 1RM");
  }

  @Test
  void anExerciseThatIsNoChoiceCannotBeRemovedFrom() {
    assertConflict(
        post(THU_FULL_BODY + "/remove-set", "{\"exercise\": \"Back squat\"}"),
        "You can no longer remove a set from that exercise.",
        THU_FULL_BODY + "/remove-set");
    assertThat(read(body(THU_FULL_BODY), "$.reduced")).isEqualTo(false);
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"exercise\": null}", "{\"exercise\": \" \"}"})
  void removingASetNeedsAnExercise(String request) {
    assertProblem(
        post(THU_FULL_BODY + "/remove-set", request),
        HttpStatus.BAD_REQUEST,
        "Bad Request",
        "Choose one exercise for this Session only.",
        THU_FULL_BODY + "/remove-set");
    assertThat(read(body(THU_FULL_BODY), "$.reduced")).isEqualTo(false);
  }

  @Test
  void acceptingAProposalAnswersTheChangedOccurrence() {
    logThursdayBoxing("Conditioning", 8);
    String request = decision("Cut intensity", null);

    MvcTestResult result = post(THU_FULL_BODY + "/adjustments/accept", request);

    assertThat(result).hasStatusOk();
    assertThat(read(text(result), "$.change"))
        .isEqualTo("Adjusted: an accepted Adjustment changed the planned Prescription");
    assertThat(read(text(result), "$.exercises[0].dose")).isEqualTo("4 × 72% 1RM");
    assertThat(read(text(result), "$.adjustments.forThis[?(@.label == 'Cut intensity')]"))
        .isEqualTo(List.of());

    assertConflict(
        post(THU_FULL_BODY + "/adjustments/accept", request),
        NO_LONGER_PROPOSED,
        THU_FULL_BODY + "/adjustments/accept");
  }

  @Test
  void rejectingAProposalRemovesIt() {
    logThursdayBoxing("Conditioning", 8);
    String request = decision("Exchange", "I want to squat today");

    MvcTestResult result = post(THU_FULL_BODY + "/adjustments/reject", request);

    assertThat(result).hasStatusOk();
    assertThat(JsonPath.<List<String>>read(text(result), "$.adjustments.forThis[*].label"))
        .contains("Cut volume", "Cut intensity")
        .doesNotContain("Exchange");

    assertConflict(
        post(THU_FULL_BODY + "/adjustments/reject", request),
        NO_LONGER_PROPOSED,
        THU_FULL_BODY + "/adjustments/reject");
  }

  @ParameterizedTest
  @ValueSource(strings = {"accept", "reject"})
  void aDecisionThatNamesNoAdjustmentIsRefusedAndStoresNothing(String decision) {
    logThursdayBoxing("Conditioning", 8);
    Object proposals = read(body(THU_FULL_BODY), "$.adjustments");
    String uri = THU_FULL_BODY + "/adjustments/" + decision;
    String unpaired = "each occurrence needs a planned Session id and a date";
    String empty = "an Adjustment changes at least its target";
    String shape = "{\"key\": {\"rule\": \"R3_SYSTEMIC\", \"lever\": \"CUT_INTENSITY\"%s}}";
    String some = "{\"key\": " + SOME_DECISION + "}";

    Map<String, String> refused =
        Map.of(
            shape.formatted(", \"occurrences\": [{\"sessionId\": \"thu-full-body\"}]"),
            unpaired,
            shape.formatted(", \"occurrences\": [{\"date\": \"2026-12-17\"}]"),
            unpaired,
            shape.formatted(", \"occurrences\": [null]"),
            unpaired,
            shape.formatted(", \"occurrences\": []"),
            empty,
            shape.formatted(""),
            empty,
            some.replace("R3_SYSTEMIC", "R9"),
            UNREADABLE,
            some.replace("CUT_INTENSITY", "DROP"),
            UNREADABLE,
            some.replace("\"R3_SYSTEMIC\"", "2"),
            UNREADABLE,
            some.replace("\"R3_SYSTEMIC\"", "null"),
            UNREADABLE,
            "{}",
            UNREADABLE);

    refused.forEach((request, detail) ->
        assertProblem(post(uri, request), HttpStatus.BAD_REQUEST, "Bad Request", detail, uri));
    assertThat(read(body(THU_FULL_BODY), "$.adjustments")).isEqualTo(proposals);
  }

  @Test
  void signedOutEveryEndpointAnswers401() {
    assertThat(mvc.get().uri(THU_BOXING)).hasStatus(HttpStatus.UNAUTHORIZED);
    for (String write : WRITES) {
      assertThat(mvc.post().uri(THU_BOXING + "/" + write).with(csrf()))
          .hasStatus(HttpStatus.UNAUTHORIZED);
    }
  }

  @Test
  void aWriteWithoutTheCsrfTokenIsForbidden() {
    for (String write : WRITES) {
      assertThat(mvc.post().uri(THU_BOXING + "/" + write).with(user("athlete")))
          .hasStatus(HttpStatus.FORBIDDEN);
    }
    assertThat(read(body(THU_BOXING), "$.status")).isEqualTo("open");
  }

  private Map<String, Object> proposal(String body, String label) {
    List<Map<String, Object>> found =
        JsonPath.read(body, "$.adjustments.forThis[?(@.label == '" + label + "')]");
    assertThat(found).hasSize(1);
    return found.getFirst();
  }

  @Test
  void aConflictWithANewSessionTypeDefinesNoTypeAndBeatsMinutesZero() {
    assertThat(logThursdayBoxing("Sparring", 5)).hasStatusOk();
    assertConflict(
        log(
            THU_BOXING,
            """
            {"effort": 5, "minutes": 60,
             "newSessionType": {"name": "Ghost", "systemic": "LOW", "lowerBody": "LOW", "upperBodyImpact": "LOW"}}\
            """),
        "thu-boxing on 2026-12-17 is already logged",
        THU_BOXING + "/log");
    assertConflict(
        log(THU_BOXING, "{\"effort\": 11, \"minutes\": 0, \"sessionType\": \"Sparring\"}"),
        "thu-boxing on 2026-12-17 is already logged",
        THU_BOXING + "/log");
    assertThat(JsonPath.<List<String>>read(body(THU_BOXING), "$.sessionTypes"))
        .doesNotContain("Ghost");
  }

  @Test
  void aSecondDecisionIsRefusedAndChangesNothing() {
    logThursdayBoxing("Conditioning", 8);
    String request = decision("Cut intensity", null);
    assertThat(post(THU_FULL_BODY + "/adjustments/accept", request)).hasStatusOk();
    String before = body(THU_FULL_BODY);
    assertConflict(
        post(THU_FULL_BODY + "/adjustments/accept", request),
        NO_LONGER_PROPOSED,
        THU_FULL_BODY + "/adjustments/accept");
    assertThat(body(THU_FULL_BODY)).isEqualTo(before);
  }

  /** The request deciding the proposal labelled {@code label} on Thursday full body. */
  private String decision(String label, String reason) {
    Object name = proposal(body(THU_FULL_BODY), label).get("key");
    Map<String, Object> request =
        reason == null ? Map.of("key", name) : Map.of("key", name, "reason", reason);
    return Configuration.defaultConfiguration().jsonProvider().toJson(request);
  }

  private void assertConflict(MvcTestResult result, String detail, String instance) {
    assertProblem(result, HttpStatus.CONFLICT, "Conflict", detail, instance);
  }

  private void assertProblem(
      MvcTestResult result, HttpStatus status, String title, String detail, String instance) {
    assertThat(result)
        .hasStatus(status)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(read(text(result), "$"))
        .isEqualTo(
            Map.of(
                "type", "about:blank",
                "title", title,
                "status", status.value(),
                "detail", detail,
                "instance", instance));
  }

  private MvcTestResult get(String uri) {
    return mvc.get().uri(uri).with(user("athlete")).exchange();
  }

  private String body(String uri) {
    MvcTestResult result = get(uri);
    assertThat(result).hasStatusOk();
    return text(result);
  }

  private MvcTestResult post(String uri, String json) {
    return mvc.post()
        .uri(uri)
        .with(user("athlete"))
        .with(csrf())
        .contentType(MediaType.APPLICATION_JSON)
        .content(json)
        .exchange();
  }

  private MvcTestResult log(String occurrence, String json) {
    return post(occurrence + "/log", json);
  }

  private MvcTestResult logThursdayBoxing(String type, int effort) {
    return log(THU_BOXING, effort(effort, type));
  }

  private static String effort(int effort, String type) {
    return "{\"effort\": %d, \"minutes\": 60, \"sessionType\": \"%s\"}".formatted(effort, type);
  }

  private static String text(MvcTestResult result) {
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  private static Object read(String json, String path) {
    return JsonPath.read(json, path);
  }
}
