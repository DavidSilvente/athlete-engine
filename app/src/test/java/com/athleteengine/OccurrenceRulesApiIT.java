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

    assertThat(labels(THU_FULL_BODY, "forThis"))
        .containsExactlyInAnyOrder("Exchange", "Cut intensity");
    assertThat(labels(THU_FULL_BODY, "other")).isEmpty();
    assertThat(labels(SAT_UPPER, "forThis")).containsExactly("Exchange");
    assertThat(labels(SAT_UPPER, "other")).containsExactly("Cut intensity");
    assertThat(labels(THU_BOXING, "forThis")).isEmpty();
    assertThat(labels(THU_BOXING, "other")).containsExactlyInAnyOrder("Exchange", "Cut intensity");
  }

  @Test
  void viewingStoresNoAdjustment() {
    logConditioning();

    assertThat(labels(THU_FULL_BODY, "forThis")).isNotEmpty();
    api.get(SAT_UPPER);
    api.get("/api/home");

    assertThat(jdbc.sql("select count(*) from adjustment").query(Long.class).single()).isZero();
  }

  @Test
  void skippingWhatWasToLogFirstReEvaluatesTheOthers() {
    assertThat(JsonPath.<List<Object>>read(api.get(THU_FULL_BODY), "$.missingLogs")).isNotEmpty();

    assertThat(api.skip(THU_BOXING)).hasStatusOk();

    assertThat(JsonPath.<List<Object>>read(api.get(THU_FULL_BODY), "$.missingLogs")).isEmpty();
    assertThat(labels(THU_FULL_BODY, "forThis")).isEmpty();
    assertThat(labels(THU_FULL_BODY, "other")).isEmpty();
  }

  @Test
  void acceptingTheExchangeSwapsTheContentOfBothOccurrences() {
    logConditioning();

    api.accept(THU_FULL_BODY, "Exchange");

    String thursday = api.get(THU_FULL_BODY);
    assertThat(JsonPath.<String>read(thursday, "$.title")).isEqualTo("Gym · Upper");
    assertThat(JsonPath.<String>read(thursday, "$.change"))
        .startsWith("Exchanged: planned as Gym · Full Body");
    assertThat(dose(THU_FULL_BODY, "Bench press")).isEqualTo("4 × 80% 1RM");
    assertThat(JsonPath.<String>read(api.get(SAT_UPPER), "$.title")).isEqualTo("Gym · Full Body");
  }

  @ParameterizedTest
  @CsvSource({"Cut intensity, Exchange", "Exchange, Cut intensity"})
  void acceptingTheExchangeAndTheIntensityCutInEitherOrderGivesTheSameWeek(
      String first, String second) {
    logConditioning();
    Object firstKey = api.key(THU_FULL_BODY, first);
    Object secondKey = api.key(THU_FULL_BODY, second);

    assertThat(api.accept(THU_FULL_BODY, firstKey)).hasStatusOk();
    assertThat(api.accept(THU_FULL_BODY, secondKey)).hasStatusOk();

    assertThat(JsonPath.<String>read(api.get(THU_FULL_BODY), "$.title")).isEqualTo("Gym · Upper");
    assertThat(dose(THU_FULL_BODY, "Bench press")).isEqualTo("4 × 72% 1RM");
    assertThat(labels(THU_FULL_BODY, "forThis")).doesNotContain("Exchange", "Cut intensity");
    assertThat(JsonPath.<String>read(api.get(SAT_UPPER), "$.title")).isEqualTo("Gym · Full Body");
    assertThat(dose(SAT_UPPER, "Back squat")).isEqualTo("4 × 80% 1RM");
  }

  @Test
  void aVolumeCutAfterAnExchangeNamesTheSessionAsExchanged() {
    logConditioning();
    api.accept(THU_FULL_BODY, "Exchange");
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
                    "sessionType", "Boxing:Conditioning")))
        .hasStatusOk();

    List<Map<String, Object>> cuts =
        JsonPath.read(api.get(SAT_UPPER), "$.adjustments.forThis[?(@.label == 'Cut volume')]");
    assertThat(cuts).hasSize(1);
    assertThat(cuts.getFirst())
        .containsEntry("occurrences", List.of("Sat 19 Dec Gym · Full Body"))
        .extractingByKey("reason")
        .asString()
        .contains(
            "Boxing · Conditioning at effort 8 on Fri 19:00 loaded the lower body, and Gym · Full Body loads it too");
    assertThat(cuts.getFirst().get("comparison"))
        .asString()
        .contains("Back squat", "Romanian deadlift");
  }

  @Test
  void aProposalWhoseTargetWasSkippedMeanwhileCannotBeDecided() {
    logConditioning();
    Object key = api.key(THU_FULL_BODY, "Cut intensity");
    assertThat(api.skip(THU_FULL_BODY)).hasStatusOk();

    MvcTestResult result = api.accept(THU_FULL_BODY, key);

    assertThat(result).hasStatus(HttpStatus.CONFLICT);
    assertThat(JsonPath.<String>read(ApiClient.text(result), "$.detail"))
        .isEqualTo("This Adjustment is no longer proposed");
  }

  @Test
  void anOccurrenceOfLastWeekKeepsItsAcceptedCut() {
    logConditioning();
    api.accept(THU_FULL_BODY, "Cut intensity");

    clock.moveTo(A_WEEK_LATER);

    assertThat(dose(THU_FULL_BODY, "Back squat")).isEqualTo("4 × 72% 1RM");
    assertThat(JsonPath.<String>read(api.get(THU_FULL_BODY), "$.change")).startsWith("Adjusted");
    assertThat(JsonPath.<Boolean>read(api.get(THU_FULL_BODY), "$.adjustmentsNotShown")).isFalse();
  }

  @Test
  void anOccurrenceTwoWeeksBackShowsThePlansPrescriptionAndCanStillBeLogged() {
    logConditioning();
    api.accept(THU_FULL_BODY, "Cut intensity");

    clock.moveTo(TWO_WEEKS_LATER);

    assertThat(dose(THU_FULL_BODY, "Back squat")).isEqualTo("4 × 80% 1RM");
    assertThat(JsonPath.<String>read(api.get(THU_FULL_BODY), "$.change")).isNull();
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

    assertThat(labels(THU_FULL_BODY, "forThis")).containsExactly("Exchange");
    assertThat(
            JsonPath.<List<String>>read(api.get(THU_FULL_BODY), "$.adjustments.forThis[*].reason")
                .getFirst())
        .contains("Boxing · Footwork at effort 8 on Thu 09:00 loaded the lower body");
    assertThat(
            JsonPath.<List<String>>read(
                api.get("/api/sessions/tue-boxing/2026-12-15"), "$.sessionTypes"))
        .contains("Footwork");
  }

  @Test
  void aFixedSessionCanBeLoggedWhenItsDisciplineHasNoTypes() {
    jdbc.sql(
            "delete from session_type where discipline_id ="
                + " (select id from discipline where name = 'Boxing')")
        .update();
    assertThat(JsonPath.<List<String>>read(api.get(THU_BOXING), "$.sessionTypes")).isEmpty();

    assertThat(logNewType("Drills", 5)).hasStatusOk();

    assertThat(JsonPath.<String>read(api.get(THU_BOXING), "$.logged"))
        .startsWith("effort 5, 60 min, Boxing · Drills");
  }

  @Test
  void countsTheHardSessionsLoggedBeforeAnUpcomingOne() {
    assertThat(api.log(THU_BOXING, "Conditioning", 7)).hasStatusOk();
    assertThat(JsonPath.<List<Object>>read(api.get(THU_FULL_BODY), "$.accumulation")).isEmpty();

    assertThat(api.log(MON_BOXING, "Conditioning", 7)).hasStatusOk();
    assertThat(
            JsonPath.<List<Integer>>read(
                api.get(THU_FULL_BODY), "$.accumulation[?(@.label == 'Lower body')].recent"))
        .containsExactly(2);

    clock.moveTo(Instant.parse("2026-12-17T16:00:00Z"));
    assertThat(JsonPath.<Boolean>read(api.get(THU_FULL_BODY), "$.canLog")).isTrue();
    assertThat(JsonPath.<List<Object>>read(api.get(THU_FULL_BODY), "$.accumulation")).isEmpty();
  }

  private void logConditioning() {
    assertThat(api.log(THU_BOXING, "Conditioning", 8)).hasStatusOk();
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

  private List<String> labels(String occurrence, String group) {
    return JsonPath.read(api.get(occurrence), "$.adjustments." + group + "[*].label");
  }

  private String dose(String occurrence, String exercise) {
    List<String> doses =
        JsonPath.read(api.get(occurrence), "$.exercises[?(@.name == '" + exercise + "')].dose");
    assertThat(doses).as(exercise).hasSize(1);
    return doses.getFirst();
  }
}
