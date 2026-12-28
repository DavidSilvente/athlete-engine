package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.ManualReductionRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;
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
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SessionOccurrencePageIT.AfterThursdayBoxing.class})
@Transactional
class ManualReductionPageIT {

  @Autowired MockMvcTester mvc;
  @Autowired SessionOccurrencePageIT.MovableClock clock;
  @Autowired ManualReductionRepository reductions;
  @Autowired AthleteRepository athletes;

  private static final String PAGE = "/sessions/thu-full-body/2026-12-17";
  private static final String ACTION = "/remove-set";

  @BeforeEach
  void beforeTraining() {
    clock.moveTo(SessionOccurrencePageIT.AfterThursdayBoxing.NOW);
  }

  @Test
  void removesOneSetJustOnceWithoutAProposalOrChangingThePlan() {
    String page = body(PAGE);
    assertThat(page).contains(PAGE + ACTION, "Remove one set", "Back squat", "Log first");
    String squat = choice(page, 0);
    assertThat(remove(squat)).hasRedirectedUrl(PAGE);
    assertThat(remove(squat)).hasStatus(HttpStatus.CONFLICT);
    assertThat(remove(choice(page, 1))).hasStatus(HttpStatus.CONFLICT);
    assertThat(body(PAGE))
        .contains("You removed one set", "3 × 80% 1RM", "3 × RIR 2", "3 × 75% 1RM")
        .doesNotContain(ACTION, "accepted Adjustment", "4 × 80% 1RM", "2 × RIR 2");
    assertThat(body("/plan")).contains("3 × 80% 1RM");
    assertThat(body("/sessions/thu-full-body/2026-12-24")).contains("4 × 80% 1RM");
  }

  @Test
  void rejectsAStaleChoiceAndOffersOnlyExercisesWithSetsToSpare() {
    String stale = choice(body(PAGE), 0);
    editExercises("Row", "UPPER_BODY", "1", "2");
    assertThat(remove(stale)).hasStatus(HttpStatus.CONFLICT);
    String page = body(PAGE);
    assertThat(page).contains("2 × RIR 3", "1 × RIR 2").containsOnlyOnce("name=\"exercise\"");
    assertThat(remove(choice(page, 0))).hasRedirectedUrl(PAGE);
    assertThat(body(PAGE)).contains("1 × RIR 3", "1 × RIR 2").doesNotContain(ACTION);
  }

  @Test
  void refusesAStartedSessionAndNeverOffersFixedSessions() {
    String squat = choice(body(PAGE), 0);
    assertThat(body("/sessions/fri-boxing/2026-12-18")).doesNotContain(ACTION);
    clock.moveTo(Instant.parse("2026-12-17T16:00:00Z"));
    assertThat(remove(squat)).hasStatus(HttpStatus.CONFLICT);
    assertThat(body(PAGE)).contains("4 × 80% 1RM").doesNotContain(ACTION);
  }

  @Test
  void refusesASkippedSession() {
    String squat = choice(body(PAGE), 0);
    assertThat(mvc.post().uri(PAGE + "/skip").with(user("athlete")).with(csrf()))
        .hasRedirectedUrl(PAGE);
    assertThat(remove(squat)).hasStatus(HttpStatus.CONFLICT);
    assertThat(body(PAGE)).contains("4 × 80% 1RM", "Skipped").doesNotContain(ACTION);
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void composesWithASeparatelyAcceptedCutInEitherOrder(boolean manualFirst) {
    logConditioning();
    String squat = choice(body(PAGE), 0);
    if (manualFirst) {
      assertThat(remove(squat)).hasRedirectedUrl(PAGE);
      assertThat(body(PAGE)).contains("3 × 80% 1RM", "3 × 72% 1RM");
    }
    accept("Cut intensity");
    if (!manualFirst) {
      assertThat(remove(squat)).hasStatus(HttpStatus.CONFLICT);
      assertThat(body(PAGE)).contains("4 × 72% 1RM");
      assertThat(remove(choice(body(PAGE), 0))).hasRedirectedUrl(PAGE);
    }
    assertThat(body(PAGE))
        .contains("3 × 72% 1RM", "You removed one set", "an accepted Adjustment changed")
        .doesNotContain(ACTION);
  }

  @Test
  void aLaterCutDoesNotReviveAReductionThatLapsedAfterAPlanEdit() {
    assertThat(remove(choice(body(PAGE), 1))).hasRedirectedUrl(PAGE);
    assertThat(body(PAGE)).contains("2 × RIR 2", "You removed one set");
    editExercises("Romanian deadlift", "LOWER_BODY", "3", "0");
    assertThat(body(PAGE)).contains("3 × RIR 0").doesNotContain("You removed one set");
    logConditioning();
    assertThat(body(PAGE)).contains("<h3>Cut intensity</h3>", "3 × RIR 2");
    accept("Cut intensity");
    assertThat(body(PAGE))
        .contains("3 × RIR 2", "an accepted Adjustment changed")
        .doesNotContain("2 × RIR 2", "You removed one set");
  }

  @Test
  void removingASetAfterAnExchangeKeepsItsExplanationAndThePartnersPrescription() {
    logConditioning();
    String stale = choice(body(PAGE), 0);
    accept("Exchange");
    assertThat(remove(stale)).hasStatus(HttpStatus.CONFLICT);
    String exchanged = body(PAGE);
    assertThat(exchanged).contains("Exchanged: planned as Gym · Full Body", "4 × 80% 1RM");
    assertThat(remove(choice(exchanged, 0))).hasRedirectedUrl(PAGE);
    assertThat(body("/sessions/sat-upper/2026-12-19"))
        .contains("Back squat", "4 × 80% 1RM")
        .doesNotContain("You removed one set");
    assertThat(body(PAGE))
        .contains(
            "Bench press",
            "3 × 80% 1RM",
            "You removed one set",
            "Exchanged: planned as Gym · Full Body")
        .doesNotContain(ACTION);
  }

  @Test
  void aCutReplacingALapsedExchangeDoesNotReviveItsManualReduction() {
    logConditioning();
    accept("Exchange");
    String row = choice(body(PAGE), 1);
    assertThat(remove(row)).hasRedirectedUrl(PAGE);
    assertThat(body(PAGE)).contains("Barbell row", "3 × RIR 2", "You removed one set");

    clock.moveTo(SessionOccurrencePageIT.AfterThursdayBoxing.NOW.plusSeconds(1));
    assertThat(planForm("remove", "sat-upper")).hasRedirectedUrl("/plan/edit");
    assertThat(body(PAGE)).doesNotContain("You removed one set", "Exchanged: planned as");
    clock.moveTo(SessionOccurrencePageIT.AfterThursdayBoxing.NOW.plusSeconds(2));
    assertThat(
            planForm("save", "thu-full-body")
                .param("choice", "type:3:Gym:Upper")
                .param("minutes", "75")
                .param("day", "THURSDAY")
                .param("time", "17:00")
                .param("name", "Bench press", "Barbell row")
                .param("region", "UPPER_BODY", "UPPER_BODY")
                .param("sets", "4", "4")
                .param("intensityKind", "PERCENT", "RIR")
                .param("intensity", "80", "0"))
        .hasRedirectedUrl("/plan/edit");
    assertThat(body(PAGE)).contains("4 × RIR 0", "<h3>Cut intensity</h3>", "4 × RIR 2");
    accept("Cut intensity");
    assertThat(body(PAGE))
        .contains("4 × RIR 2", "an accepted Adjustment changed")
        .doesNotContain("3 × RIR 2", "You removed one set");
    assertThat(remove(row)).hasStatus(HttpStatus.CONFLICT);
    assertThat(body(PAGE)).contains("4 × RIR 2").doesNotContain("You removed one set");
  }

  @Test
  void aSubmissionWithoutAnExerciseIsABadRequestAndStoresNothing() {
    assertThat(mvc.post().uri(PAGE + ACTION).with(user("athlete")).with(csrf()))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertNothingStored();
  }

  @Test
  void refusesAChoiceThatIsNotTheOneRenderedAndStoresNothing() {
    String squat = choice(body(PAGE), 0);
    for (String invalid :
        List.of("", "not Base64!", squat.substring(0, squat.length() - 4), squat + "x")) {
      assertThat(remove(invalid)).as(invalid).hasStatus(HttpStatus.CONFLICT);
    }
    assertNothingStored();
  }

  @ParameterizedTest
  @CsvSource({
    "/sessions/no-such-session/2026-12-17, 404",
    "/sessions/thu-full-body/2026-12-18, 404",
    "/sessions/thu-full-body/2027-01-07, 409",
    "/sessions/thu-full-body/not-a-date, 400"
  })
  void refusesAnOccurrenceItCannotReduceAndStoresNothing(String path, int status) {
    String squat = choice(body(PAGE), 0);
    assertThat(
            mvc.post()
                .uri(path + ACTION)
                .with(user("athlete"))
                .with(csrf())
                .param("exercise", squat))
        .hasStatus(status);
    assertNothingStored();
  }

  private void assertNothingStored() {
    assertThat(
            reductions.datedBetween(
                athletes.soleAthlete(), LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1)))
        .isEmpty();
  }

  private MockMvcRequestBuilder planForm(String action, String session) {
    var base = Pattern.compile("name=\"base\" value=\"([^\"]*)\"").matcher(body("/plan/edit"));
    assertThat(base.find()).isTrue();
    return mvc.post()
        .uri("/plan/edit")
        .with(user("athlete"))
        .with(csrf())
        .param("action", action)
        .param("base", base.group(1))
        .param("session", session);
  }

  private void editExercises(String name, String region, String sets, String intensity) {
    assertThat(
            planForm("save", "thu-full-body")
                .param("choice", "type:3:Gym:Full Body")
                .param("minutes", "75")
                .param("day", "THURSDAY")
                .param("time", "17:00")
                .param("name", "Lunge", name)
                .param("region", "LOWER_BODY", region)
                .param("sets", "2", sets)
                .param("intensityKind", "RIR", "RIR")
                .param("intensity", "3", intensity))
        .hasRedirectedUrl("/plan/edit");
  }

  private void logConditioning() {
    assertThat(
            mvc.post()
                .uri("/sessions/thu-boxing/2026-12-17/log")
                .with(user("athlete"))
                .with(csrf())
                .param("minutes", "60")
                .param("effort", "8")
                .param("sessionType", "Conditioning"))
        .hasStatus3xxRedirection();
  }

  private void accept(String lever) {
    DecisionForm form = DecisionForm.on(body(PAGE), lever, "accept");
    var request = mvc.post().uri(form.action()).with(user("athlete")).with(csrf());
    for (String[] param : form.params()) {
      request = request.param(param[0], param[1]);
    }
    assertThat(request).hasRedirectedUrl(PAGE);
  }

  private static String choice(String page, int index) {
    var choices = Pattern.compile("name=\"exercise\" value=\"([^\"]+)\"").matcher(page);
    for (int i = 0; i <= index; i++) {
      assertThat(choices.find()).as("exercise choice %s", i).isTrue();
    }
    return choices.group(1);
  }

  private MvcTestResult remove(String choice) {
    return mvc.post()
        .uri(PAGE + ACTION)
        .with(user("athlete"))
        .with(csrf())
        .param("exercise", choice)
        .exchange();
  }

  private String body(String path) {
    var page = mvc.get().uri(path).with(user("athlete")).exchange();
    assertThat(page).hasStatusOk();
    return new String(page.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
  }
}
