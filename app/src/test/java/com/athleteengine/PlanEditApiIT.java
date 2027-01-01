package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.PlanRepository;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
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
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * The JSON API of the recurring Plan editor, as docs/api/plan.md defines it, on the seeded week, on
 * Thursday 17 December 2026 at 10:30 in Madrid.
 */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AfterThursdayBoxing.class})
@Transactional
class PlanEditApiIT {

  private static final String EDIT = "/api/plan/edit";
  private static final String REMOVE = "/api/plan/edit/remove";
  private static final String FULL_BODY = "/api/sessions/thu-full-body/2026-12-17";
  private static final String FIXED = "fixed:Boxing";
  private static final String PRESCRIBED = "type:3:Gym:Full Body";

  @Autowired MockMvcTester mvc;
  @Autowired MovableClock clock;
  @Autowired PlanRepository plans;
  @Autowired AthleteRepository athletes;

  @BeforeEach
  void startRightAfterThursdayBoxing() {
    clock.moveTo(AfterThursdayBoxing.NOW);
  }

  @Test
  void signedOutEveryEndpointAnswers401() {
    assertThat(mvc.get().uri(EDIT)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(mvc.post().uri(EDIT).with(csrf())).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(mvc.post().uri(REMOVE).with(csrf())).hasStatus(HttpStatus.UNAUTHORIZED);
    assertVersions(1);
  }

  @Test
  void aWriteWithoutTheCsrfTokenIsForbidden() {
    for (String uri : List.of(EDIT, REMOVE)) {
      assertThat(mvc.post().uri(uri).with(user("athlete"))).hasStatus(HttpStatus.FORBIDDEN);
    }
    assertVersions(1);
  }

  @Test
  void opensAnEmptyFormWithThePlannedSessionsAndTheOptions() {
    String editor = body(EDIT);

    assertThat(JsonPath.<Map<String, Object>>read(editor, "$"))
        .containsOnlyKeys(
            "base", "sessions", "choices", "days", "regions", "intensityKinds", "form");
    assertThat(base(editor)).isNotEmpty();
    assertThat(JsonPath.<List<Object>>read(editor, "$.sessions"))
        .contains(
            Map.of("id", "thu-boxing", "label", "Thursday 09:00 · Boxing"),
            Map.of("id", "thu-full-body", "label", "Thursday 17:00 · Gym · Full Body"));
    assertThat(JsonPath.<List<Object>>read(editor, "$.choices"))
        .contains(
            Map.of("value", FIXED, "label", "Fixed · Boxing"),
            Map.of("value", PRESCRIBED, "label", "Non-fixed · Gym · Full Body"));
    assertThat(JsonPath.<List<Object>>read(editor, "$.days"))
        .hasSize(7)
        .startsWith(Map.of("value", "MONDAY", "label", "Monday"));
    assertThat(JsonPath.<List<Object>>read(editor, "$.regions"))
        .containsExactly(
            Map.of("value", "LOWER_BODY", "label", "Lower body"),
            Map.of("value", "UPPER_BODY", "label", "Upper body"));
    assertThat(JsonPath.<List<Object>>read(editor, "$.intensityKinds"))
        .containsExactly(
            Map.of("value", "RIR", "label", "RIR (reps in reserve)"),
            Map.of("value", "PERCENT", "label", "% 1RM"));
    assertThat(JsonPath.<Object>read(editor, "$.form"))
        .isEqualTo(
            Map.of(
                "session", "",
                "choice", "",
                "day", "",
                "time", "",
                "minutes", "",
                "exercises", List.of()));
    assertVersions(1);
  }

  @Test
  void opensThePlannedSessionAsItIsStored() {
    String form = body(EDIT + "?session=thu-full-body");

    assertThat(JsonPath.<String>read(form, "$.form.session")).isEqualTo("thu-full-body");
    assertThat(JsonPath.<String>read(form, "$.form.choice")).isEqualTo(PRESCRIBED);
    assertThat(JsonPath.<String>read(form, "$.form.day")).isEqualTo("THURSDAY");
    assertThat(JsonPath.<String>read(form, "$.form.time")).isEqualTo("17:00");
    assertThat(JsonPath.<String>read(form, "$.form.minutes")).isEqualTo("75");
    assertThat(JsonPath.<Object>read(form, "$.form.exercises[0]"))
        .isEqualTo(row("Back squat", "LOWER_BODY", "4", "PERCENT", "80.0"));
  }

  @Test
  void aSessionThatIsNotInThePlanIsNotFound() {
    assertProblem(
        get(EDIT + "?session=gone"),
        HttpStatus.NOT_FOUND,
        "Not Found",
        "This Session is not in the current recurring Plan.",
        EDIT);
  }

  @Test
  void addsFixedThenConvertsInBothDirectionsAndRemovesTheSameSession() {
    MvcTestResult added = save(friday(base(), "", FIXED, "42"));
    assertThat(added).hasStatusOk();
    assertThat(JsonPath.<String>read(text(added), "$.form.choice")).isEmpty();
    List<String> ids =
        JsonPath.read(text(added), "$.sessions[?(@.label == 'Friday 13:15 · Boxing')].id");
    assertThat(ids).hasSize(1);
    String id = ids.getFirst();
    String url = EDIT + "?session=" + id;
    assertThat(JsonPath.<String>read(body(url), "$.form.minutes")).isEqualTo("42");
    assertThat(JsonPath.<String>read(body(url), "$.form.choice")).isEqualTo(FIXED);
    assertThat(JsonPath.<List<Object>>read(body(url), "$.form.exercises")).isEmpty();
    assertThat(
            JsonPath.<List<Integer>>read(
                body("/api/plan"), "$.days[4].sessions[?(@.sessionId == '" + id + "')].minutes"))
        .containsExactly(42);

    tick(1);
    var squats = row("Squat, pause", "LOWER_BODY", "5", "PERCENT", "82.5");
    var rows = row("Row", "UPPER_BODY", "3", "RIR", "2");
    assertThat(save(friday(base(url), id, PRESCRIBED, "51", squats, rows))).hasStatusOk();
    assertThat(JsonPath.<String>read(body(url), "$.form.minutes")).isEqualTo("51");
    assertThat(JsonPath.<List<Object>>read(body(url), "$.form.exercises"))
        .containsExactly(squats, rows);
    assertThat(
            JsonPath.<List<Object>>read(body("/api/sessions/" + id + "/2026-12-18"), "$.exercises"))
        .containsExactly(
            Map.of("name", "Squat, pause", "dose", "5 × 82.5% 1RM"),
            Map.of("name", "Row", "dose", "3 × RIR 2"));

    tick(2);
    assertThat(save(friday(base(url), id, FIXED, "52"))).hasStatusOk();
    assertThat(JsonPath.<String>read(body(url), "$.form.minutes")).isEqualTo("52");
    assertThat(JsonPath.<List<Object>>read(body(url), "$.form.exercises")).isEmpty();

    tick(3);
    MvcTestResult removed = remove(base(url), id);
    assertThat(removed).hasStatusOk();
    assertThat(JsonPath.<List<String>>read(text(removed), "$.sessions[*].id")).doesNotContain(id);
    assertThat(body("/api/plan")).doesNotContain(id);
    assertVersions(5);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = ';',
      quoteCharacter = '`',
      textBlock =
          """
          day; ``; Choose a day of the week.
          time; nine; Enter a start time such as 09:00.
          minutes; 4.5; Enter the minutes as a whole number.
          minutes; 0; Duration must be a positive whole number of minutes
          choice; ``; Choose a Fixed Discipline or a non-fixed Session type.
          choice; fixed:Unlisted; Choose an existing Discipline
          choice; type:3:Gym:Unlisted; Choose an existing Session type
          choice; type:3:Gym:Full Body; A non-fixed Session needs at least one exercise
          session; gone; No such planned Session: gone
          base; yesterday; Invalid Plan version. Reload the editor before saving.
          """)
  void anInvalidSaveIsRefusedAndAppendsNothing(String field, String value, String detail) {
    Map<String, Object> request = friday(base(), "", FIXED, "45");
    request.put(field, value);

    assertInvalid(save(request), detail, EDIT);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = ';',
      quoteCharacter = '`',
      textBlock =
          """
          name; ` `; Name each exercise
          region; ``; Choose a body region.
          sets; 2.5; Enter sets as a whole number.
          intensityKind; ``; Choose RIR or % 1RM.
          intensity; 1.5; Enter RIR as a whole number.
          """)
  void anInvalidExerciseIsRefusedAndAppendsNothing(String field, String value, String detail) {
    var row = new HashMap<>(row("Bench & pause", "UPPER_BODY", "3", "RIR", "3"));
    row.put(field, value);

    assertInvalid(save(friday(base(), "", PRESCRIBED, "48", row)), detail, EDIT);
  }

  @Test
  void aPercentThatIsNoNumberIsRefused() {
    var row = row("Bench", "UPPER_BODY", "3", "PERCENT", "heavy");

    assertInvalid(
        save(friday(base(), "", PRESCRIBED, "48", row)), "Enter % 1RM as a number.", EDIT);
  }

  @Test
  void aRequestThatCannotBeReadIsRefused() {
    for (String request : List.of("{\"exercises\": 45}", "{\"minutes\":", "null")) {
      assertInvalid(post(EDIT, request), "The request body could not be read.", EDIT);
      assertInvalid(post(REMOVE, "null"), "The request body could not be read.", REMOVE);
    }
  }

  @Test
  void aStaleEditCannotOverwriteAndInvalidInputIsRefusedFirst() {
    String url = EDIT + "?session=fri-boxing";
    String stale = base(url);
    assertThat(save(friday(stale, "fri-boxing", FIXED, "44"))).hasStatusOk();
    tick(1);

    String changed = "The Plan has changed. Reload it before saving.";
    assertConflict(save(friday(stale, "fri-boxing", FIXED, "43")), changed, EDIT);
    assertConflict(remove(stale, "fri-boxing"), changed, REMOVE);
    assertProblem(
        save(friday(stale, "fri-boxing", FIXED, "x")),
        HttpStatus.BAD_REQUEST,
        "Bad Request",
        "Enter the minutes as a whole number.",
        EDIT);

    assertThat(JsonPath.<String>read(body(url), "$.form.minutes")).isEqualTo("44");
    assertVersions(2);
  }

  @Test
  void aSecondEditAtTheSameInstantIsAConflict() {
    assertThat(save(friday(base(), "fri-boxing", FIXED, "44"))).hasStatusOk();

    assertConflict(
        save(friday(base(), "fri-boxing", FIXED, "43")),
        "A Plan edit cannot start at this time. Try again later.",
        EDIT);
    assertVersions(2);
  }

  @Test
  void rawTemplateStaysUnadjustedAndAnAcceptedCutAppliesToTheEditedPrescription() {
    assertThat(
            post(
                "/api/sessions/thu-boxing/2026-12-17/log",
                "{\"effort\": 8, \"minutes\": 60, \"sessionType\": \"Conditioning\"}"))
        .hasStatusOk();
    List<Object> cut =
        JsonPath.read(body(FULL_BODY), "$.adjustments.forThis[?(@.label=='Cut intensity')].key");
    assertThat(post(FULL_BODY + "/adjustments/accept", json(Map.of("key", cut.getFirst()))))
        .hasStatusOk();
    assertThat(JsonPath.<String>read(body(FULL_BODY), "$.exercises[0].dose"))
        .isEqualTo("4 × 72% 1RM");
    String url = EDIT + "?session=thu-full-body";
    assertThat(JsonPath.<String>read(body(url), "$.form.exercises[0].intensity")).isEqualTo("80.0");

    var squat = row("New squat", "LOWER_BODY", "5", "PERCENT", "90");
    var edited = friday(base(url), "thu-full-body", PRESCRIBED, "70", squat);
    edited.put("day", "THURSDAY");
    edited.put("time", "17:00");
    assertThat(save(edited)).hasStatusOk();
    assertAdjustedSquat(body(FULL_BODY), "$");

    clock.moveTo(Instant.parse("2026-12-17T17:00:00Z"));
    MvcTestResult removed = remove(base(url), "thu-full-body");
    assertThat(removed).hasStatusOk();
    assertThat(JsonPath.<List<String>>read(text(removed), "$.sessions[*].id"))
        .doesNotContain("thu-full-body");
    assertAdjustedSquat(body(FULL_BODY), "$");
    assertAdjustedSquat(body("/api/plan"), "$.days[3].sessions[1]");
    assertThat(JsonPath.<String>read(body("/api/plan"), "$.days[3].sessions[0].status"))
        .isEqualTo("Logged");
    assertThat(get("/api/sessions/thu-full-body/2026-12-24")).hasStatus(HttpStatus.NOT_FOUND);
    assertVersions(3);
  }

  private static void assertAdjustedSquat(String body, String path) {
    assertThat(JsonPath.<Object>read(body, path + ".exercises[0]"))
        .isEqualTo(Map.of("name", "New squat", "dose", "5 × 81% 1RM"));
  }

  private static Map<String, Object> row(
      String name, String region, String sets, String intensityKind, String intensity) {
    return Map.of(
        "name", name,
        "region", region,
        "sets", sets,
        "intensityKind", intensityKind,
        "intensity", intensity);
  }

  private static Map<String, Object> friday(
      String base, String session, String choice, String minutes, Map<?, ?>... exercises) {
    return new HashMap<>(
        Map.of(
            "base", base,
            "session", session,
            "choice", choice,
            "day", "FRIDAY",
            "time", "13:15",
            "minutes", minutes,
            "exercises", List.of(exercises)));
  }

  private MvcTestResult save(Map<String, Object> request) {
    return post(EDIT, json(request));
  }

  private MvcTestResult remove(String base, String session) {
    return post(REMOVE, json(Map.of("base", base, "session", session)));
  }

  private static String json(Object value) {
    return Configuration.defaultConfiguration().jsonProvider().toJson(value);
  }

  private String base() {
    return base(body(EDIT));
  }

  /** The base version of the editor at {@code urlOrBody}. */
  private String base(String urlOrBody) {
    return JsonPath.read(urlOrBody.startsWith("/") ? body(urlOrBody) : urlOrBody, "$.base");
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

  private void assertInvalid(MvcTestResult result, String detail, String instance) {
    assertProblem(result, HttpStatus.BAD_REQUEST, "Bad Request", detail, instance);
    assertVersions(1);
  }

  private void assertConflict(MvcTestResult result, String detail, String instance) {
    assertProblem(result, HttpStatus.CONFLICT, "Conflict", detail, instance);
  }

  private void assertProblem(
      MvcTestResult result, HttpStatus status, String title, String detail, String instance) {
    assertThat(result)
        .hasStatus(status)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(JsonPath.<Map<String, Object>>read(text(result), "$"))
        .isEqualTo(
            Map.of(
                "type", "about:blank",
                "title", title,
                "status", status.value(),
                "detail", detail,
                "instance", instance));
  }

  private static String text(MvcTestResult result) {
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  private void tick(long seconds) {
    clock.moveTo(AfterThursdayBoxing.NOW.plusSeconds(seconds));
  }

  private void assertVersions(int count) {
    assertThat(plans.history(athletes.soleAthlete()).versions()).hasSize(count);
  }
}
