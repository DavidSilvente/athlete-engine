package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.ManualReductionRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

/** Removing one set, with what is accepted or edited around it, on the seeded week. */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AfterThursdayBoxing.class})
@Transactional
class ManualReductionApiIT {

  private static final String FULL_BODY = "/api/sessions/thu-full-body/2026-12-17";

  private static final String EDIT = "/api/plan/edit";

  @Autowired MovableClock clock;
  @Autowired AthleteRepository athletes;
  @Autowired ManualReductionRepository reductions;

  private ApiClient api;

  @BeforeEach
  void beforeTraining(@Autowired MockMvcTester mvc) {
    clock.moveTo(AfterThursdayBoxing.NOW);
    api = new ApiClient(mvc);
  }

  @Test
  void removesOneSetJustOnceForThisOccurrenceOnly() {
    String squat = choice(0);
    String other = choice(1);

    assertThat(remove(squat)).hasStatusOk();

    assertThat(remove(squat)).hasStatus(HttpStatus.CONFLICT);
    assertThat(remove(other)).hasStatus(HttpStatus.CONFLICT);
    assertThat(doses(FULL_BODY))
        .containsExactly("3 × 80% 1RM", "3 × RIR 2", "3 × 75% 1RM", "3 × RIR 2");
    assertReduced(true);
    assertThat(JsonPath.<String>read(api.get(FULL_BODY), "$.change")).isNull();
    assertThat(doses("/api/sessions/thu-full-body/2026-12-24")).contains("4 × 80% 1RM");
  }

  @Test
  void refusesAStartedSession() {
    String squat = choice(0);
    clock.moveTo(Instant.parse("2026-12-17T16:00:00Z"));

    assertThat(remove(squat)).hasStatus(HttpStatus.CONFLICT);

    assertThat(choices(FULL_BODY)).isEmpty();
    assertThat(doses(FULL_BODY)).contains("4 × 80% 1RM");
  }

  @Test
  void refusesASkippedSession() {
    String squat = choice(0);
    assertThat(api.skip(FULL_BODY)).hasStatusOk();

    assertThat(remove(squat)).hasStatus(HttpStatus.CONFLICT);

    assertThat(choices(FULL_BODY)).isEmpty();
    assertThat(doses(FULL_BODY)).contains("4 × 80% 1RM");
  }

  @Test
  void neverOffersItOnAFixedSession() {
    assertThat(choices("/api/sessions/fri-boxing/2026-12-18")).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void composesWithASeparatelyAcceptedCutInEitherOrder(boolean manualFirst) {
    logConditioning();
    String squat = choice(0);
    if (manualFirst) {
      assertThat(remove(squat)).hasStatusOk();
      api.accept(FULL_BODY, "Cut intensity");
    } else {
      api.accept(FULL_BODY, "Cut intensity");
      assertThat(remove(squat)).as("chosen before the cut").hasStatus(HttpStatus.CONFLICT);
      assertThat(remove(choice(0))).hasStatusOk();
    }

    assertThat(doses(FULL_BODY)).contains("3 × 72% 1RM");
    assertReduced(true);
    assertAdjusted();
    assertThat(choices(FULL_BODY)).isEmpty();
  }

  @Test
  void afterAnExchangeItKeepsTheExplanationAndThePartnersPrescription() {
    logConditioning();
    String stale = choice(0);
    api.accept(FULL_BODY, "Exchange");
    assertThat(remove(stale)).hasStatus(HttpStatus.CONFLICT);

    assertThat(remove(choice(0))).hasStatusOk();

    String exchanged = api.get(FULL_BODY);
    assertThat(JsonPath.<String>read(exchanged, "$.change"))
        .startsWith("Exchanged: planned as Gym · Full Body");
    assertThat(JsonPath.<Map<String, Object>>read(exchanged, "$.exercises[0]"))
        .isEqualTo(Map.of("name", "Bench press", "dose", "3 × 80% 1RM"));
    assertReduced(true);
    String partner = api.get("/api/sessions/sat-upper/2026-12-19");
    assertThat(JsonPath.<Map<String, Object>>read(partner, "$.exercises[0]"))
        .isEqualTo(Map.of("name", "Back squat", "dose", "4 × 80% 1RM"));
    assertThat(JsonPath.<Boolean>read(partner, "$.reduced")).isFalse();
  }

  @Test
  void afterAPlanEditItRefusesAStaleChoiceAndOffersOnlyExercisesWithSetsToSpare() {
    String stale = choice(0);
    editFullBody(List.of(rir("Lunge", "LOWER_BODY", 2, 3), rir("Row", "UPPER_BODY", 1, 2)));

    assertThat(remove(stale)).hasStatus(HttpStatus.CONFLICT);

    assertThat(doses(FULL_BODY)).containsExactly("2 × RIR 3", "1 × RIR 2");
    assertThat(choices(FULL_BODY)).hasSize(1);
    assertThat(remove(choice(0))).hasStatusOk();
    assertThat(doses(FULL_BODY)).containsExactly("1 × RIR 3", "1 × RIR 2");
    assertThat(choices(FULL_BODY)).isEmpty();
  }

  @Test
  void aLaterCutDoesNotReviveAReductionThatLapsedAfterAPlanEdit() {
    assertThat(remove(choice(1))).hasStatusOk();
    assertThat(doses(FULL_BODY)).contains("2 × RIR 2");

    editFullBody(
        List.of(rir("Lunge", "LOWER_BODY", 2, 3), rir("Romanian deadlift", "LOWER_BODY", 3, 0)));
    assertThat(doses(FULL_BODY)).contains("3 × RIR 0");
    assertReduced(false);

    logConditioning();
    api.accept(FULL_BODY, "Cut intensity");

    assertThat(doses(FULL_BODY)).contains("3 × RIR 2").doesNotContain("2 × RIR 2");
    assertReduced(false);
    assertAdjusted();
  }

  @Test
  void aCutReplacingALapsedExchangeDoesNotReviveItsReduction() {
    logConditioning();
    api.accept(FULL_BODY, "Exchange");
    String row = choice(1);
    assertThat(remove(row)).hasStatusOk();
    assertThat(doses(FULL_BODY)).contains("3 × RIR 2");
    assertReduced(true);

    clock.moveTo(AfterThursdayBoxing.NOW.plusSeconds(1));
    assertThat(api.post(EDIT + "/remove", Map.of("base", base(), "session", "sat-upper")))
        .hasStatusOk();
    assertReduced(false);
    assertThat(JsonPath.<String>read(api.get(FULL_BODY), "$.change")).isNull();
    clock.moveTo(AfterThursdayBoxing.NOW.plusSeconds(2));
    editFullBody(
        "type:3:Gym:Upper",
        List.of(
            exercise("Bench press", "UPPER_BODY", 4, "PERCENT", 80),
            rir("Barbell row", "UPPER_BODY", 4, 0)));
    assertThat(doses(FULL_BODY)).contains("4 × RIR 0");

    api.accept(FULL_BODY, "Cut intensity");

    assertAdjusted();
    assertThat(remove(row)).hasStatus(HttpStatus.CONFLICT);
    assertThat(doses(FULL_BODY)).contains("4 × RIR 2").doesNotContain("3 × RIR 2");
    assertReduced(false);
  }

  @Test
  void refusesAChoiceThatIsNotTheOneOfferedAndStoresNothing() {
    String squat = choice(0);
    for (String invalid :
        List.of("not Base64!", squat.substring(0, squat.length() - 4), squat + "x")) {
      assertThat(remove(invalid)).as(invalid).hasStatus(HttpStatus.CONFLICT);
    }
    assertNothingStored();
  }

  @ParameterizedTest
  @CsvSource({
    "no-such-session/2026-12-17, 404",
    "thu-full-body/2026-12-18, 404",
    "thu-full-body/2027-01-07, 409",
    "thu-full-body/not-a-date, 400"
  })
  void refusesAnOccurrenceItCannotReduceAndStoresNothing(String occurrence, int status) {
    assertThat(
            api.post("/api/sessions/" + occurrence + "/remove-set", Map.of("exercise", choice(0))))
        .hasStatus(status);
    assertNothingStored();
  }

  private void assertNothingStored() {
    assertThat(
            reductions.datedBetween(
                athletes.soleAthlete(), LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1)))
        .isEmpty();
  }

  private void assertReduced(boolean reduced) {
    assertThat(JsonPath.<Boolean>read(api.get(FULL_BODY), "$.reduced")).isEqualTo(reduced);
  }

  private void assertAdjusted() {
    assertThat(JsonPath.<String>read(api.get(FULL_BODY), "$.change"))
        .isEqualTo("Adjusted: an accepted Adjustment changed the planned Prescription");
  }

  private void editFullBody(List<Map<String, String>> exercises) {
    editFullBody("type:3:Gym:Full Body", exercises);
  }

  /** Saves Thursday 17:00 in the recurring Plan as the Session type {@code choice}. */
  private void editFullBody(String choice, List<Map<String, String>> exercises) {
    assertThat(
            api.post(
                EDIT,
                Map.of(
                    "base", base(),
                    "session", "thu-full-body",
                    "choice", choice,
                    "day", "THURSDAY",
                    "time", "17:00",
                    "minutes", "75",
                    "exercises", exercises)))
        .hasStatusOk();
  }

  private String base() {
    return JsonPath.read(api.get(EDIT), "$.base");
  }

  private static Map<String, String> rir(String name, String region, int sets, int reps) {
    return exercise(name, region, sets, "RIR", reps);
  }

  private static Map<String, String> exercise(
      String name, String region, int sets, String kind, int intensity) {
    return Map.of(
        "name", name,
        "region", region,
        "sets", String.valueOf(sets),
        "intensityKind", kind,
        "intensity", String.valueOf(intensity));
  }

  private void logConditioning() {
    assertThat(api.log("/api/sessions/thu-boxing/2026-12-17", "Conditioning", 8)).hasStatusOk();
  }

  private MvcTestResult remove(String choice) {
    return api.post(FULL_BODY + "/remove-set", Map.of("exercise", choice));
  }

  private String choice(int index) {
    return choices(FULL_BODY).get(index);
  }

  private List<String> choices(String occurrence) {
    return JsonPath.read(api.get(occurrence), "$.removeSetChoices[*].exercise");
  }

  private List<String> doses(String occurrence) {
    return JsonPath.read(api.get(occurrence), "$.exercises[*].dose");
  }
}
