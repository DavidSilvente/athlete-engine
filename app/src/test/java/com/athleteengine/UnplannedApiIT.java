package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The JSON API of logging an Unplanned session, as docs/api/unplanned.md defines it, on the
 * founder's seeded week, on Sunday 20 December 2026 at 09:45 in Madrid, before Sunday's Lower at
 * 10:00.
 */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, UnplannedApiIT.SundayMorning.class})
@Sql(
    executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD,
    statements = {
      "delete from logged_session",
      "delete from skipped_session",
      "delete from adjustment",
      "delete from manual_reduction",
      "delete from session_type where name in ('Match', 'C', 'B · C')",
      "delete from discipline where name in ('Football', 'Padel', 'A', 'A · B')"
    })
@Sql(
    executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD,
    statements = {
      "delete from logged_session",
      "delete from skipped_session",
      "delete from adjustment",
      "delete from manual_reduction",
      "delete from session_type where name in ('Match', 'C', 'B · C')",
      "delete from discipline where name in ('Football', 'Padel', 'A', 'A · B')"
    })
class UnplannedApiIT {

  private static final String UNPLANNED = "/api/sessions/unplanned";
  private static final String MATCH = UNPLANNED + "/2026-12-20/08:00";
  private static final String SUN_LOWER = "/api/sessions/sun-lower/2026-12-20";
  private static final String BOTH = "Choose a listed Session type or define a new one, not both.";

  @Autowired MockMvcTester mvc;
  @Autowired JdbcClient jdbc;

  @Test
  void signedOutItAnswers401AndStoresNothing() {
    assertThat(mvc.get().uri(UNPLANNED)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(
            mvc.post()
                .uri(UNPLANNED)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(footballMatch())))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(logged()).isZero();
  }

  @Test
  void aWriteWithoutTheCsrfTokenIsForbidden() {
    assertThat(
            mvc.post()
                .uri(UNPLANNED)
                .with(user("athlete"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(footballMatch())))
        .hasStatus(HttpStatus.FORBIDDEN);
    assertThat(logged()).isZero();
  }

  @Test
  void showsTheStartNowTheListedSessionTypesAndTheDisciplines() {
    String form = body(UNPLANNED);

    assertThat(JsonPath.<Map<String, Object>>read(form, "$"))
        .containsOnlyKeys("date", "time", "sessionTypes", "disciplines")
        .containsEntry("date", "2026-12-20")
        .containsEntry("time", "09:45")
        .containsEntry("disciplines", List.of("Boxing", "Gym"));
    assertThat(JsonPath.<List<Object>>read(form, "$.sessionTypes"))
        .contains(
            Map.of(
                "value",
                "Boxing:Sparring",
                "label",
                "Boxing · Sparring",
                "discipline",
                "Boxing",
                "name",
                "Sparring",
                "demand",
                Map.of("upperBodyImpact", "HIGH", "lowerBody", "MEDIUM", "systemic", "HIGH")));
  }

  @Test
  void showsOneByItsStart() {
    logUnplanned(footballMatch());

    assertThat(JsonPath.<Map<String, Object>>read(body(MATCH), "$"))
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "date", "2026-12-20",
                "time", "08:00",
                "minutes", 90,
                "effort", 8,
                "sessionType", "Football:Match",
                "title", "Football · Match",
                "demand",
                    Map.of("upperBodyImpact", "LOW", "lowerBody", "HIGH", "systemic", "MEDIUM")));
  }

  @Test
  void correctingOneReplacesItAndAnswersItInItsNewStart() {
    logUnplanned(footballMatch());
    Map<String, Object> sparring = withChosen(option("Boxing · Sparring", 0));
    sparring.put("time", "07:30");
    sparring.put("minutes", 45);
    sparring.put("effort", 5);

    MvcTestResult result = post(MATCH + "/correct", json(sparring));

    assertThat(result).hasStatusOk();
    assertThat(JsonPath.<Map<String, Object>>read(text(result), "$"))
        .containsEntry("time", "07:30")
        .containsEntry("title", "Boxing · Sparring");
    assertThat(today())
        .singleElement()
        .satisfies(session ->
            assertThat(session)
                .containsEntry("time", "07:30")
                .containsEntry("title", "Boxing · Sparring")
                .containsEntry("minutes", 45)
                .containsEntry("effort", 5));
  }

  @Test
  void aCorrectionIsRefusedLikeALog() {
    logUnplanned(footballMatch());
    Map<String, Object> noEffort = footballMatch();
    noEffort.remove("effort");
    Map<String, Object> tonight = footballMatch();
    tonight.put("time", "20:00");

    assertRefused(
        MATCH + "/correct",
        json(noEffort),
        HttpStatus.BAD_REQUEST,
        "Choose an effort on the CR-10 scale, from 0 to 10.");
    assertRefused(
        MATCH + "/correct",
        json(tonight),
        HttpStatus.CONFLICT,
        "Football · Match on 2026-12-20 at 20:00 has not started yet");
    assertThat(titlesToday()).containsExactly("Football · Match");
  }

  @Test
  void removingOneAnswersWhatItWasSoThatItCanBeLoggedAgain() {
    logUnplanned(footballMatch());

    MvcTestResult result = post(MATCH + "/remove", "");

    assertThat(result).hasStatusOk();
    assertThat(logged()).isZero();
    Map<String, Object> removed = JsonPath.read(text(result), "$");
    removed.keySet().retainAll(Set.of("date", "time", "minutes", "effort", "sessionType"));
    assertThat(logUnplanned(removed)).hasStatusOk();
    assertThat(titlesToday()).containsExactly("Football · Match");
  }

  @Test
  void oneThatIsNotLoggedIsNotFound() {
    String detail = "No Unplanned session starts at Sun 20 Dec 08:00";

    assertThat(mvc.get().uri(MATCH).with(user("athlete"))).hasStatus(HttpStatus.NOT_FOUND);
    assertRefused(MATCH + "/correct", json(footballMatch()), HttpStatus.NOT_FOUND, detail);
    assertRefused(MATCH + "/remove", "", HttpStatus.NOT_FOUND, detail);
    assertNothingStored();
  }

  @Test
  void aYearNoSessionCanStartInIsNotFound() {
    for (String start : List.of("/+999999999-12-31/23:59", "/+300000-01-01/08:00")) {
      assertThat(mvc.get().uri(UNPLANNED + start).with(user("athlete")))
          .hasStatus(HttpStatus.NOT_FOUND);
      assertThat(post(UNPLANNED + start + "/remove", "")).hasStatus(HttpStatus.NOT_FOUND);
    }
  }

  @Test
  void theSecondsOfAStartAreDropped() {
    Map<String, Object> match = footballMatch();
    match.put("time", "08:00:30");

    assertThat(logUnplanned(match)).hasStatusOk();

    assertThat(today())
        .singleElement()
        .satisfies(it -> assertThat(it).containsEntry("time", "08:00"));
  }

  @Test
  void aSundayMorningFootballMatchAtEightCutsTheLowerBodySetsOfSundayLower() {
    skip("/api/sessions/sat-upper/2026-12-19");

    assertThat(logUnplanned(footballMatch())).hasStatusOk();

    String lower = body(SUN_LOWER);
    assertThat(JsonPath.<List<String>>read(lower, "$.adjustments.forThis[*].label"))
        .contains("Cut volume")
        .doesNotContain("Exchange");
    assertThat(JsonPath.<List<String>>read(lower, "$.adjustments.other[*].label"))
        .doesNotContain("Exchange");
    assertThat(JsonPath.<List<String>>read(lower, "$.adjustments.forThis[*].reason"))
        .anySatisfy(reason ->
            assertThat(reason)
                .contains("Football · Match at effort 8 on Sun 08:00 loaded the lower body"));
    assertThat(
            JsonPath.<List<Object>>read(
                lower,
                "$.adjustments.forThis[?(@.label == 'Cut volume')].proposed[?(@.name == 'Back squat')].dose"))
        .containsExactly("2 × 80% 1RM");
  }

  @Test
  void itIsListedOnItsDay() {
    logUnplanned(footballMatch());

    assertThat(today())
        .singleElement()
        .satisfies(match ->
            assertThat(match)
                .containsEntry("time", "08:00")
                .containsEntry("title", "Football · Match")
                .containsEntry("minutes", 90)
                .containsEntry("status", "logged")
                .containsEntry("effort", 8));
  }

  @Test
  void aSessionTypeDefinedWhileLoggingCanBeChosenNextTime() {
    MvcTestResult result = logUnplanned(footballMatch());

    assertThat(options(text(result), "Football · Match")).hasSize(1);
    assertThat(options(body(UNPLANNED), "Football · Match")).hasSize(1);
    assertThat(JsonPath.<List<String>>read(body(UNPLANNED), "$.disciplines")).contains("Football");
  }

  @Test
  void anUnplannedSessionCanTakeAnExistingSessionType() {
    assertThat(logUnplanned(withChosen(option("Boxing · Sparring", 0)))).hasStatusOk();

    assertThat(titlesToday()).containsExactly("Boxing · Sparring");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = ';',
      textBlock =
          """
          {}; Enter the date and time it started.
          {"date": "20/12/2026", "time": "08:00"}; Enter the date and time it started.
          {"date": "2026-12-20", "time": " "}; Enter the date and time it started.
          {"date": "2026-12-20", "time": "08:00"}; Choose an effort on the CR-10 scale, from 0 to 10.
          {"date": "2026-12-20", "time": "08:00", "effort": 8}; Enter the minutes as a whole number.
          {"date": "2026-12-20", "time": "08:00", "effort": 8, "minutes": 90, "sessionType": "Pads", "newSessionType": {"name": "X"}}; Choose a listed Session type or define a new one, not both.
          {"date": "2026-12-20", "time": "08:00", "effort": 8, "minutes": 90, "sessionType": "Boxing · Sparring"}; Unknown Session type: Boxing · Sparring
          {"date": "2026-12-20", "time": "08:00", "effort": 8, "minutes": 90}; Name the Discipline
          {"date": "2026-12-20", "time": "08:00", "effort": 8, "minutes": 90, "newSessionType": {"discipline": "Football", "name": "Match", "systemic": "LOW"}}; Choose the Demand profile: low, medium or high on each axis.
          {"date": "2026-12-20", "time": "08:00", "effort": 8, "minutes": 90, "newSessionType": {"name": "Match", "systemic": "LOW", "lowerBody": "LOW", "upperBodyImpact": "LOW"}}; Name the Discipline
          {"date": "2026-12-20", "time": "08:00", "effort": 8, "minutes": 90, "newSessionType": {"discipline": "Football", "name": "", "systemic": "LOW", "lowerBody": "LOW", "upperBodyImpact": "LOW"}}; Name the Session type
          {"date": "2026-12-20", "time": "08:00", "effort": 11, "minutes": 90, "newSessionType": {"discipline": "Football", "name": "Match", "systemic": "LOW", "lowerBody": "LOW", "upperBodyImpact": "LOW"}}; effort must be on the CR-10 scale: 11
          {"date": "2026-12-20", "time": "08:00", "effort": 8, "minutes": 0, "newSessionType": {"discipline": "Football", "name": "Match", "systemic": "LOW", "lowerBody": "LOW", "upperBodyImpact": "LOW"}}; minutes must be at least 1: 0
          {"date": "2026-12-20", "time": "08:00", "effort": "8", "minutes": 90}; The request body could not be read.
          """)
  void anInvalidUnplannedSessionIsRefusedStoringNothing(String request, String detail) {
    assertRefused(request, HttpStatus.BAD_REQUEST, detail);
    assertNothingStored();
  }

  @Test
  void anUnplannedSessionThatHasNotStartedIsAConflictStoringNothing() {
    Map<String, Object> tonight = footballMatch();
    tonight.put("time", "20:00");

    assertRefused(
        json(tonight),
        HttpStatus.CONFLICT,
        "Football · Match on 2026-12-20 at 20:00 has not started yet");
    assertNothingStored();
  }

  @Test
  void theSameUnplannedSessionSubmittedTwiceIsLoggedOnce() {
    assertThat(logUnplanned(footballMatch())).hasStatusOk();
    assertThat(logUnplanned(footballMatch())).hasStatusOk();

    assertThat(titlesToday()).containsExactly("Football · Match");
    assertThat(logged()).isOne();
  }

  @Test
  void anotherUnplannedSessionStartingAtTheSameTimeIsRefusedStoringNothing() {
    logUnplanned(footballMatch());
    Map<String, Object> padel = footballMatch();
    newType(padel).put("discipline", "Padel");

    assertRefused(
        json(padel),
        HttpStatus.BAD_REQUEST,
        "An Unplanned session starting at Sun 20 Dec 08:00 is already logged");

    assertThat(titlesToday()).containsExactly("Football · Match");
    assertThat(JsonPath.<List<String>>read(body(UNPLANNED), "$.disciplines"))
        .doesNotContain("Padel");
  }

  @Test
  void aNewSessionTypeNamedAsAnExistingOneInAnotherCaseIsTheExistingOne() {
    logUnplanned(footballMatch());
    Map<String, Object> lowerCase = footballMatch();
    lowerCase.put("time", "09:00");
    lowerCase.put("minutes", 30);
    newType(lowerCase).put("discipline", "football");
    newType(lowerCase).put("name", "match");

    assertThat(logUnplanned(lowerCase)).hasStatusOk();

    assertThat(titlesToday()).containsExactly("Football · Match", "Football · Match");
    assertThat(today().get(1)).containsEntry("time", "09:00").containsEntry("minutes", 30);
    assertThat(body(UNPLANNED)).doesNotContain("football");
  }

  @Test
  void aNewSessionTypeNamedAsAnExistingOneInAnotherCaseWithAnotherDemandProfileIsRefused() {
    logUnplanned(footballMatch());
    Map<String, Object> lighter = footballMatch();
    lighter.put("time", "09:00");
    newType(lighter).put("discipline", "football");
    newType(lighter).put("name", "match");
    newType(lighter).put("lowerBody", "LOW");

    assertRefused(
        json(lighter),
        HttpStatus.BAD_REQUEST,
        "Football · Match is already defined, with another Demand profile");
    assertThat(logged()).isOne();
  }

  @Test
  void ofTwoSessionTypesSharingADisplayNameTheOneChosenIsLogged() {
    defineLastWeek("2026-12-14", "A", "B · C", "HIGH");
    defineLastWeek("2026-12-15", "A · B", "C", "LOW");
    skip("/api/sessions/sat-upper/2026-12-19");

    assertThat(logUnplanned(withChosen(option("A · B · C", 0)))).hasStatusOk();

    assertThat(JsonPath.<List<String>>read(body(SUN_LOWER), "$.adjustments.forThis[*].reason"))
        .anySatisfy(reason ->
            assertThat(reason)
                .contains("A · B · C at effort 8 on Sun 08:00 loaded the lower body"));
  }

  @Test
  void ofTwoSessionTypesSharingADisplayNameTheOtherOneChosenIsLogged() {
    defineLastWeek("2026-12-14", "A", "B · C", "HIGH");
    defineLastWeek("2026-12-15", "A · B", "C", "LOW");
    skip("/api/sessions/sat-upper/2026-12-19");

    assertThat(logUnplanned(withChosen(option("A · B · C", 1)))).hasStatusOk();

    assertThat(body(SUN_LOWER)).doesNotContain("loaded the lower body");
    assertThat(titlesToday()).containsExactly("A · B · C");
  }

  @Test
  void choosingAListedSessionTypeAndFillingInANewOneIsRefusedStoringNothing() {
    Map<String, Object> both = footballMatch();
    both.put("sessionType", option("Boxing · Sparring", 0));

    assertRefused(json(both), HttpStatus.BAD_REQUEST, BOTH);
    assertNothingStored();
  }

  /** A football match of a new Session type, at 08:00 today, effort 8, 90 min. */
  private static Map<String, Object> footballMatch() {
    Map<String, Object> type = new LinkedHashMap<>();
    type.put("discipline", "Football");
    type.put("name", "Match");
    type.put("systemic", "MEDIUM");
    type.put("lowerBody", "HIGH");
    type.put("upperBodyImpact", "LOW");
    Map<String, Object> request = new LinkedHashMap<>();
    request.put("date", "2026-12-20");
    request.put("time", "08:00");
    request.put("minutes", 90);
    request.put("effort", 8);
    request.put("newSessionType", type);
    return request;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> newType(Map<String, Object> request) {
    return (Map<String, Object>) request.get("newSessionType");
  }

  /** The football match, with the listed Session type {@code value} and no new one. */
  private static Map<String, Object> withChosen(String value) {
    Map<String, Object> request = footballMatch();
    request.remove("newSessionType");
    request.put("sessionType", value);
    return request;
  }

  /**
   * Defines the Session type by logging a light Unplanned session of it on {@code date} last week,
   * out of this week's look-back, with only its lower-body demand above low.
   */
  private void defineLastWeek(String date, String discipline, String name, String lowerBody) {
    Map<String, Object> request = footballMatch();
    request.put("date", date);
    request.put("effort", 1);
    request.put("minutes", 30);
    newType(request).put("discipline", discipline);
    newType(request).put("name", name);
    newType(request).put("systemic", "LOW");
    newType(request).put("lowerBody", lowerBody);
    assertThat(logUnplanned(request)).hasStatusOk();
  }

  private static List<String> options(String form, String label) {
    return JsonPath.read(form, "$.sessionTypes[?(@.label == '" + label + "')].value");
  }

  private String option(String label, int index) {
    return options(body(UNPLANNED), label).get(index);
  }

  /** Today's Unplanned sessions, the ones without a planned Session. */
  private List<Map<String, Object>> today() {
    return JsonPath.read(body("/api/home"), "$.today[?(@.sessionId == null)]");
  }

  private List<String> titlesToday() {
    return today().stream().map(session -> (String) session.get("title")).toList();
  }

  private long logged() {
    return jdbc.sql("select count(*) from logged_session").query(Long.class).single();
  }

  private void assertNothingStored() {
    assertThat(logged()).isZero();
    assertThat(body(UNPLANNED)).doesNotContain("Football", "Pads");
  }

  private void assertRefused(String request, HttpStatus status, String detail) {
    assertRefused(UNPLANNED, request, status, detail);
  }

  private void assertRefused(String uri, String request, HttpStatus status, String detail) {
    MvcTestResult result = post(uri, request);
    assertThat(result)
        .hasStatus(status)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(JsonPath.<String>read(text(result), "$.detail")).isEqualTo(detail);
  }

  private static String json(Map<String, Object> request) {
    return Configuration.defaultConfiguration().jsonProvider().toJson(request);
  }

  private MvcTestResult logUnplanned(Map<String, Object> request) {
    return post(UNPLANNED, json(request));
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

  private void skip(String occurrence) {
    assertThat(post(occurrence + "/skip", "")).hasStatusOk();
  }

  private String body(String uri) {
    MvcTestResult result = mvc.get().uri(uri).with(user("athlete")).exchange();
    assertThat(result).hasStatusOk();
    return text(result);
  }

  private static String text(MvcTestResult result) {
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Sunday 20 December 2026, 09:45 in Madrid. */
  @TestConfiguration(proxyBeanMethods = false)
  static class SundayMorning {
    @Bean
    @Primary
    Clock sundayMorning() {
      return Clock.fixed(Instant.parse("2026-12-20T08:45:00Z"), ZoneId.of("Europe/Madrid"));
    }
  }
}
