package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

/** How decisions, logs and time show on the Session occurrences of the seeded week. */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AfterThursdayBoxing.class})
@Transactional
class OccurrenceRulesApiIT {

  private static final String MON_BOXING = "/api/sessions/mon-boxing/2026-12-14";
  private static final String THU_BOXING = "/api/sessions/thu-boxing/2026-12-17";
  private static final String THU_FULL_BODY = "/api/sessions/thu-full-body/2026-12-17";
  private static final String SAT_UPPER = "/api/sessions/sat-upper/2026-12-19";
  private static final Instant A_WEEK_LATER = Instant.parse("2026-12-24T09:30:00Z");
  private static final Instant TWO_WEEKS_LATER = Instant.parse("2026-12-31T09:30:00Z");

  @Autowired MovableClock clock;
  @Autowired JdbcClient jdbc;

  private ApiClient api;

  @BeforeEach
  void startRightAfterThursdayBoxing(@Autowired MockMvcTester mvc) {
    clock.moveTo(AfterThursdayBoxing.NOW);
    api = new ApiClient(mvc);
  }

  @Test
  void eachProposalShowsOnceForTheOccurrencesItChangesAndAsAnotherElsewhere() {
    logConditioning();

    assertThat(levers(THU_FULL_BODY, "forThis"))
        .containsExactlyInAnyOrder("EXCHANGE", "CUT_INTENSITY");
    assertThat(levers(THU_FULL_BODY, "other")).isEmpty();
    assertThat(levers(SAT_UPPER, "forThis")).containsExactly("EXCHANGE");
    assertThat(levers(SAT_UPPER, "other")).containsExactly("CUT_INTENSITY");
    assertThat(levers(THU_BOXING, "forThis")).isEmpty();
    assertThat(levers(THU_BOXING, "other")).containsExactlyInAnyOrder("EXCHANGE", "CUT_INTENSITY");
  }

  @Test
  void viewingStoresNoAdjustment() {
    logConditioning();

    assertThat(levers(THU_FULL_BODY, "forThis")).isNotEmpty();
    api.get(SAT_UPPER);
    api.get("/api/home");

    assertThat(jdbc.sql("select count(*) from adjustment").query(Long.class).single()).isZero();
  }

  @Test
  void skippingWhatWasToLogFirstReEvaluatesTheOthers() {
    assertThat(JsonPath.<List<Object>>read(api.get(THU_FULL_BODY), "$.missingLogs")).isNotEmpty();

    assertThat(api.skip(THU_BOXING)).hasStatusOk();

    assertThat(JsonPath.<List<Object>>read(api.get(THU_FULL_BODY), "$.missingLogs")).isEmpty();
    assertThat(levers(THU_FULL_BODY, "forThis")).isEmpty();
    assertThat(levers(THU_FULL_BODY, "other")).isEmpty();
  }

  @Test
  void acceptingTheExchangeSwapsTheContentOfBothOccurrences() {
    logConditioning();

    api.accept(THU_FULL_BODY, "EXCHANGE");

    String thursday = api.get(THU_FULL_BODY);
    assertThat(JsonPath.<String>read(thursday, "$.title")).isEqualTo("Gimnasio · Torso");
    assertThat(JsonPath.<String>read(thursday, "$.exchangedFrom"))
        .isEqualTo("Gimnasio · Torso y pierna");
    assertThat(dose(THU_FULL_BODY, "Bench press")).isEqualTo("4 × 80%");
    assertThat(JsonPath.<String>read(api.get(SAT_UPPER), "$.title"))
        .isEqualTo("Gimnasio · Torso y pierna");
  }

  @ParameterizedTest
  @CsvSource({"CUT_INTENSITY, EXCHANGE", "EXCHANGE, CUT_INTENSITY"})
  void acceptingTheExchangeAndTheIntensityCutInEitherOrderGivesTheSameWeek(
      String first, String second) {
    logConditioning();
    Object firstKey = api.key(THU_FULL_BODY, first);
    Object secondKey = api.key(THU_FULL_BODY, second);

    assertThat(api.accept(THU_FULL_BODY, firstKey)).hasStatusOk();
    assertThat(api.accept(THU_FULL_BODY, secondKey)).hasStatusOk();

    assertThat(JsonPath.<String>read(api.get(THU_FULL_BODY), "$.title"))
        .isEqualTo("Gimnasio · Torso");
    assertThat(dose(THU_FULL_BODY, "Bench press")).isEqualTo("4 × 72%");
    assertThat(levers(THU_FULL_BODY, "forThis")).doesNotContain("EXCHANGE", "CUT_INTENSITY");
    assertThat(JsonPath.<String>read(api.get(SAT_UPPER), "$.title"))
        .isEqualTo("Gimnasio · Torso y pierna");
    assertThat(dose(SAT_UPPER, "Back squat")).isEqualTo("4 × 80%");
  }

  @Test
  void aVolumeCutAfterAnExchangeNamesTheSessionAsExchanged() {
    logConditioning();
    api.accept(THU_FULL_BODY, "EXCHANGE");
    clock.moveTo(Instant.parse("2026-12-18T20:00:00Z"));
    assertThat(api.skip("/api/sessions/fri-boxing/2026-12-18")).hasStatusOk();
    assertThat(
            api.post(
                "/api/sessions/unplanned",
                Map.of(
                    "date", "2026-12-18",
                    "time", "19:00",
                    "minutes", 60,
                    "effort", 8,
                    "sessionType", "Boxeo:Acondicionamiento")))
        .hasStatusOk();

    List<Map<String, Object>> cuts =
        JsonPath.read(api.get(SAT_UPPER), "$.adjustments.forThis[?(@.key.lever == 'CUT_VOLUME')]");
    assertThat(cuts).hasSize(1);
    assertThat(JsonPath.<String>read(cuts, "$[0].key.rule")).isEqualTo("R1_LOWER_BODY_CLASH");
    assertThat(JsonPath.<List<String>>read(cuts, "$[0].sessions[*].title"))
        .containsExactly("Gimnasio · Torso y pierna");
    assertThat(JsonPath.<List<String>>read(cuts, "$[0].to[*].name"))
        .contains("Back squat", "Romanian deadlift");
  }

  @Test
  void aProposalWhoseTargetWasSkippedMeanwhileCannotBeDecided() {
    logConditioning();
    Object key = api.key(THU_FULL_BODY, "CUT_INTENSITY");
    assertThat(api.skip(THU_FULL_BODY)).hasStatusOk();

    MvcTestResult result = api.accept(THU_FULL_BODY, key);

    assertThat(result).hasStatus(HttpStatus.CONFLICT);
    assertThat(JsonPath.<String>read(ApiClient.text(result), "$.detail"))
        .isEqualTo("This Adjustment is no longer proposed");
  }

  @Test
  void anOccurrenceOfLastWeekKeepsItsAcceptedCut() {
    logConditioning();
    api.accept(THU_FULL_BODY, "CUT_INTENSITY");

    clock.moveTo(A_WEEK_LATER);

    assertThat(dose(THU_FULL_BODY, "Back squat")).isEqualTo("4 × 72%");
    assertThat(JsonPath.<Boolean>read(api.get(THU_FULL_BODY), "$.eased")).isTrue();
    assertThat(JsonPath.<Boolean>read(api.get(THU_FULL_BODY), "$.adjustmentsNotShown")).isFalse();
  }

  @Test
  void anOccurrenceTwoWeeksBackShowsThePlansPrescriptionAndCanStillBeLogged() {
    logConditioning();
    api.accept(THU_FULL_BODY, "CUT_INTENSITY");

    clock.moveTo(TWO_WEEKS_LATER);

    assertThat(dose(THU_FULL_BODY, "Back squat")).isEqualTo("4 × 80%");
    assertThat(JsonPath.<Boolean>read(api.get(THU_FULL_BODY), "$.eased")).isFalse();
    assertThat(JsonPath.<Boolean>read(api.get(THU_FULL_BODY), "$.adjustmentsNotShown")).isTrue();
    assertThat(JsonPath.<Boolean>read(api.get(THU_FULL_BODY), "$.canLog")).isTrue();
  }

  @Test
  void aFixedSessionTwoWeeksBackSaysNothingAboutAdjustments() {
    clock.moveTo(TWO_WEEKS_LATER);

    assertThat(JsonPath.<Boolean>read(api.get(THU_BOXING), "$.adjustmentsNotShown")).isFalse();
  }

  @Test
  void aNewSessionTypeDrivesTheAdjustmentsWithItsDemandProfile() {
    assertThat(logNewType("Footwork", 8)).hasStatusOk();

    assertThat(levers(THU_FULL_BODY, "forThis")).containsExactly("EXCHANGE");
    assertThat(
            JsonPath.<List<String>>read(
                api.get(THU_FULL_BODY), "$.adjustments.forThis[*].key.rule"))
        .containsExactly("R1_LOWER_BODY_CLASH");
    assertThat(
            JsonPath.<List<String>>read(
                api.get("/api/sessions/tue-boxing/2026-12-15"), "$.types[*].name"))
        .contains("Footwork");
  }

  @Test
  void aFixedSessionCanBeLoggedWhenItsDisciplineHasNoTypes() {
    jdbc.sql(
            "delete from session_type where discipline_id ="
                + " (select id from discipline where name = 'Boxeo')")
        .update();
    assertThat(JsonPath.<List<String>>read(api.get(THU_BOXING), "$.types")).isEmpty();

    assertThat(logNewType("Drills", 5)).hasStatusOk();

    assertThat(JsonPath.<Map<String, Object>>read(api.get(THU_BOXING), "$.log"))
        .isEqualTo(Map.of("effort", 5, "minutes", 60, "sessionType", "Drills"));
  }

  @Test
  void countsTheHardSessionsLoggedBeforeAnUpcomingOne() {
    assertThat(api.log(THU_BOXING, "Acondicionamiento", 7)).hasStatusOk();
    assertThat(JsonPath.<List<Object>>read(api.get(THU_FULL_BODY), "$.accumulation")).isEmpty();

    assertThat(api.log(MON_BOXING, "Acondicionamiento", 7)).hasStatusOk();
    assertThat(
            JsonPath.<List<Integer>>read(
                api.get(THU_FULL_BODY), "$.accumulation[?(@.axis == 'LOWER_BODY')].recent"))
        .containsExactly(2);

    clock.moveTo(Instant.parse("2026-12-17T16:00:00Z"));
    assertThat(JsonPath.<Boolean>read(api.get(THU_FULL_BODY), "$.canLog")).isTrue();
    assertThat(JsonPath.<List<Object>>read(api.get(THU_FULL_BODY), "$.accumulation")).isEmpty();
  }

  private void logConditioning() {
    assertThat(api.log(THU_BOXING, "Acondicionamiento", 8)).hasStatusOk();
  }

  /** Logs Thursday boxing as a new type that only loads the lower body. */
  private MvcTestResult logNewType(String name, int effort) {
    return api.post(
        THU_BOXING + "/log",
        Map.of(
            "effort",
            effort,
            "minutes",
            60,
            "newSessionType",
            Map.of(
                "name", name, "systemic", "LOW", "lowerBody", "HIGH", "upperBodyImpact", "LOW")));
  }

  private List<String> levers(String occurrence, String group) {
    return JsonPath.read(api.get(occurrence), "$.adjustments." + group + "[*].key.lever");
  }

  private String dose(String occurrence, String exercise) {
    return ApiClient.exercises(api.get(occurrence)).stream()
        .filter(dosed -> dosed.startsWith(exercise + ": "))
        .map(dosed -> dosed.substring(exercise.length() + 2))
        .findFirst()
        .orElseThrow();
  }
}
