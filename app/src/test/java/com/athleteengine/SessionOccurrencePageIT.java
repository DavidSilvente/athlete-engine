package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.io.UnsupportedEncodingException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * The core loop on the founder's seeded week, on Thursday 17 December 2026 at 10:30 in Madrid,
 * right after the Fixed boxing Session: log or skip a Session occurrence, then see the Adjustments
 * or what to log first.
 */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SessionOccurrencePageIT.AfterThursdayBoxing.class})
@Sql(
    statements = {
      "delete from logged_session",
      "delete from skipped_session",
      "delete from adjustment"
    })
class SessionOccurrencePageIT {

  private static final String THU_BOXING = "/sessions/thu-boxing/2026-12-17";
  private static final String THU_FULL_BODY = "/sessions/thu-full-body/2026-12-17";
  private static final String SAT_UPPER = "/sessions/sat-upper/2026-12-19";
  private static final String FOR_THIS_SESSION = "For this Session";
  private static final String OTHER_ADJUSTMENTS = "Other Adjustments in the next 24 h";
  private static final String NOT_SHOWN =
      "Adjustments are not shown for occurrences before last week";

  @Autowired MockMvcTester mvc;
  @Autowired JdbcClient jdbc;
  @Autowired MovableClock clock;

  @BeforeEach
  void startRightAfterThursdayBoxing() {
    clock.moveTo(AfterThursdayBoxing.NOW);
  }

  @Test
  void requiresLogin() {
    assertThat(mvc.get().uri(THU_FULL_BODY).accept(MediaType.TEXT_HTML))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void loggingThursdayConditioningAtEightShowsTheExchangeAndTheIntensityCutOnThursdayFullBody() {
    assertThat(logThursdayBoxing("Conditioning", 8)).hasRedirectedUrl(THU_BOXING);

    assertThat(page(THU_FULL_BODY))
        .hasStatusOk()
        .bodyText()
        .containsPattern("(?s)Exchange.*Thu 17 Dec.*Gym · Full Body.*Sat 19 Dec.*Gym · Upper")
        .contains("Boxing · Conditioning at effort 8 on Thu 09:00 loaded the lower body")
        .containsPattern("(?s)Cut intensity.*Thu 17 Dec.*Gym · Full Body")
        .contains("was systemically hard: cut the intensity of Gym · Full Body.")
        .containsPattern("(?s)Back squat.*4 × 72% 1RM");
  }

  @Test
  void theAdjustmentsShowOnTheScreenTheLogWasSavedFrom() {
    assertThat(logThursdayBoxing("Conditioning", 8)).hasRedirectedUrl(THU_BOXING);

    assertThat(page(THU_BOXING))
        .bodyText()
        .contains("Logged: effort 8, 60 min, Boxing · Conditioning")
        .doesNotContain("name=\"effort\"");
    assertThat(group(THU_BOXING, OTHER_ADJUSTMENTS)).contains("Exchange", "Cut intensity");
  }

  @Test
  void anExchangeShowsForBothOfItsOccurrencesAndAsAnotherAdjustmentElsewhere() {
    logThursdayBoxing("Conditioning", 8);

    assertThat(group(THU_FULL_BODY, FOR_THIS_SESSION)).contains("Exchange");
    assertThat(group(SAT_UPPER, FOR_THIS_SESSION)).contains("Exchange");
    assertThat(group(THU_BOXING, OTHER_ADJUSTMENTS)).contains("Exchange");
  }

  @Test
  void aCutShowsForItsTargetOnlyAndAsAnotherAdjustmentElsewhere() {
    logThursdayBoxing("Conditioning", 8);

    assertThat(group(THU_FULL_BODY, FOR_THIS_SESSION))
        .contains("Cut intensity")
        .containsPattern("(?s)Back squat.*4 × 72% 1RM");
    assertThat(group(SAT_UPPER, FOR_THIS_SESSION)).doesNotContain("Cut intensity");
    assertThat(group(SAT_UPPER, OTHER_ADJUSTMENTS)).contains("Cut intensity");
    assertThat(group(THU_BOXING, OTHER_ADJUSTMENTS)).contains("Cut intensity");
  }

  @Test
  void everyAdjustmentShowsExactlyOnceOnAnyOccurrencePage() {
    logThursdayBoxing("Conditioning", 8);

    for (String uri : new String[] {THU_FULL_BODY, SAT_UPPER, THU_BOXING}) {
      String body = body(uri);
      assertThat(occurrencesOf(body, "<h3>Exchange</h3>")).as(uri).isEqualTo(1);
      assertThat(occurrencesOf(body, "<h3>Cut intensity</h3>")).as(uri).isEqualTo(1);
    }
  }

  @Test
  void aGroupWithNoAdjustmentsIsOmitted() {
    logThursdayBoxing("Conditioning", 8);

    assertThat(body(THU_FULL_BODY)).doesNotContain(OTHER_ADJUSTMENTS);
    assertThat(body(THU_BOXING)).doesNotContain(FOR_THIS_SESSION);
  }

  @Test
  void withNoAdjustmentsThePageShowsTheEmptyStateAndNeitherGroup() {
    skipThursdayBoxing();

    assertThat(body(THU_FULL_BODY))
        .contains("No Adjustments for the next 24 h.")
        .doesNotContain(FOR_THIS_SESSION, OTHER_ADJUSTMENTS);
  }

  @Test
  void aFixedSessionIsLoggedWithItsSessionTypeAndItsPlannedMinutes() {
    assertThat(page(THU_BOXING))
        .bodyText()
        .contains("name=\"effort\"")
        .containsPattern("name=\"minutes\"[^>]*value=\"60\"")
        .contains(
            "<option value=\"Technique\">",
            "<option value=\"Sparring\">",
            "<option value=\"Conditioning\">")
        .doesNotContain("<option value=\"Full Body\">");
  }

  @Test
  @Transactional
  void aNewFixedSessionTypeDrivesTheAdjustmentWithItsDemandProfile() {
    assertThat(logNewType("Footwork", "8", "")).hasRedirectedUrl(THU_BOXING);
    assertThat(body(THU_BOXING)).contains("Logged: effort 8, 60 min, Boxing · Footwork");
    assertThat(group(THU_FULL_BODY, FOR_THIS_SESSION))
        .contains("Exchange", "Boxing · Footwork at effort 8 on Thu 09:00 loaded the lower body")
        .doesNotContain("Cut intensity");
    assertThat(body("/sessions/unplanned")).contains("Boxing · Footwork");
    assertThat(body("/sessions/tue-boxing/2026-12-15"))
        .contains(
            "name=\"name\"", "name=\"systemic\"", "name=\"lowerBody\"", "name=\"upperBodyImpact\"")
        .doesNotContain("name=\"discipline\"", "name=\"sessionType\" required");
  }

  @Test
  @Transactional
  void aFixedSessionCanBeLoggedWhenItsDisciplineHasNoTypes() {
    jdbc.sql(
            "delete from session_type where discipline_id = (select id from discipline where name = 'Boxing')")
        .update();
    assertThat(body(THU_BOXING))
        .contains("New Session type", "Demand profile")
        .doesNotContain("Sparring");
    assertThat(
            logThursday(
                new String[][] {
                  {"effort", "5"},
                  {"minutes", "60"},
                  {"sessionType", ""},
                  {"name", "Drills"},
                  {"systemic", "LOW"},
                  {"lowerBody", "HIGH"},
                  {"upperBodyImpact", "LOW"}
                }))
        .hasRedirectedUrl(THU_BOXING);
    assertThat(body(THU_BOXING)).contains("Logged: effort 5, 60 min, Boxing · Drills");
  }

  @Test
  void invalidEffortPreservesTheNewTypeFieldsWithoutDefiningTheType() {
    assertThat(logNewType("Intervals", "11", ""))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains(
            "effort must be on the CR-10 scale: 11",
            "value=\"Intervals\"",
            "value=\"HIGH\" selected",
            "<option value=\"\" selected=\"selected\">A new one, defined below</option>");
    assertThat(body("/sessions/unplanned")).doesNotContain("Boxing · Intervals");
    assertThat(body(THU_BOXING)).doesNotContain("Logged:");
  }

  @Test
  void theNewTypeFieldsExplainWhatEachDemandAxisDoes() {
    assertThat(body(THU_BOXING))
        .contains(
            "class=\"new-type\"",
            "How hard this kind of Session is on each area.",
            "Whole-body fatigue.",
            "Legs.",
            "Arms, shoulders and blows taken.");
  }

  @Test
  void aListedAndANewTypeCannotBothBeLogged() {
    assertThat(logNewType("Rounds", "6", "Sparring"))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Choose a listed Session type or define a new one, not both.");
    assertThat(body(THU_BOXING)).doesNotContain("Logged:", "Rounds");
  }

  private MvcTestResult logNewType(String name, String effort, String listed) {
    return logThursday(
        new String[][] {
          {"effort", effort}, {"minutes", "60"}, {"sessionType", listed}, {"discipline", "Gym"},
          {"name", name}, {"systemic", "LOW"}, {"lowerBody", "HIGH"}, {"upperBodyImpact", "LOW"}
        });
  }

  @Test
  void anUpcomingGymSessionCannotBeLoggedYetButCanBeSkipped() {
    assertThat(page(THU_FULL_BODY))
        .bodyText()
        .doesNotContain("name=\"effort\"")
        .contains("action=\"/sessions/thu-full-body/2026-12-17/skip\"");
  }

  @Test
  void withThursdayBoxingUnloggedTheGymSessionAsksForThatLogInsteadOfAProposal() {
    assertThat(page(THU_FULL_BODY))
        .bodyText()
        .containsPattern("(?s)Log first.*Thu 17 Dec.*09:00.*Boxing.*effort and Session type")
        .contains("href=\"/sessions/thu-boxing/2026-12-17\"")
        .contains("action=\"/sessions/thu-boxing/2026-12-17/skip\"")
        .contains("I didn't do it")
        .doesNotContain("Exchange", "Cut intensity", "No Adjustments");
  }

  @Test
  void skippingFromTheReminderGoesBackToThePageAndReEvaluatesIt() {
    assertThat(
            mvc.post()
                .uri(THU_BOXING + "/skip")
                .with(user("athlete"))
                .with(csrf())
                .param("back", THU_FULL_BODY))
        .hasRedirectedUrl(THU_FULL_BODY);

    assertThat(page(THU_FULL_BODY))
        .bodyText()
        .contains("No Adjustments for the next 24 h")
        .doesNotContain("Log first");
  }

  @Test
  void skippingNeverRedirectsOffTheApp() {
    assertThat(
            mvc.post()
                .uri(THU_BOXING + "/skip")
                .with(user("athlete"))
                .with(csrf())
                .param("back", "https://example.com/sessions/x/2026-12-17"))
        .hasRedirectedUrl(THU_BOXING);
  }

  @Test
  void aSkippedOccurrenceCannotBeLogged() {
    skipThursdayBoxing();

    assertThat(page(THU_BOXING))
        .bodyText()
        .contains("Skipped")
        .doesNotContain("name=\"effort\"", "/skip\"");
    assertThat(logThursdayBoxing("Conditioning", 8)).hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void aLoggedOccurrenceCannotBeSkipped() {
    logThursdayBoxing("Sparring", 5);

    assertThat(page(THU_BOXING)).bodyText().doesNotContain("/skip\"");
    assertThat(mvc.post().uri(THU_BOXING + "/skip").with(user("athlete")).with(csrf()))
        .hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void aSessionWithNoOccurrenceThatDayIsNotFound() {
    assertThat(page("/sessions/thu-boxing/2026-12-16"))
        .hasStatus(HttpStatus.NOT_FOUND)
        .hasContentTypeCompatibleWith(MediaType.TEXT_HTML)
        .bodyText()
        .contains("<h1>Not found</h1>");
  }

  @Test
  void anEffortOffTheScaleReRendersThePageWithTheMessageAndTheValuesEntered() {
    assertThat(logThursday(form("11", "45", "Sparring")))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("effort must be on the CR-10 scale: 11")
        .containsPattern("name=\"minutes\"[^>]*value=\"45\"")
        .containsPattern("<option value=\"Sparring\" selected")
        .contains("name=\"effort\"");
  }

  @Test
  void aFixedSessionLoggedWithoutItsSessionTypeReRendersThePageWithTheMessage() {
    assertThat(logThursday(form("6", "60", null)))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("is a Fixed session: log its Session type")
        .containsPattern("name=\"effort\" value=\"6\"[^>]*checked")
        .contains("<option value=\"\" disabled selected");
  }

  @Test
  void anUnknownSessionTypeReRendersThePageWithTheMessage() {
    assertThat(logThursday(form("6", "60", "Full Body")))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Unknown Session type: Full Body")
        .contains("name=\"effort\"");
  }

  @Test
  void nonNumericMinutesReRenderThePageWithTheMessage() {
    assertThat(logThursday(form("6", "an hour", "Sparring")))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Enter the minutes as a whole number.")
        .containsPattern("name=\"effort\" value=\"6\"[^>]*checked")
        .containsPattern("<option value=\"Sparring\" selected");
  }

  @Test
  void missingMinutesReRenderThePageWithTheMessage() {
    assertThat(logThursday(form("6", null, "Sparring")))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Enter the minutes as a whole number.");
  }

  @Test
  void aMissingEffortReRendersThePageWithTheMessage() {
    assertThat(logThursday(form(null, "60", "Sparring")))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Choose an effort on the CR-10 scale, from 0 to 10.")
        .containsPattern("name=\"minutes\"[^>]*value=\"60\"");
  }

  @Test
  void invalidInputFromAStalePageShowsTheMessageEvenWithoutTheLogForm() {
    logThursdayBoxing("Sparring", 5);

    assertThat(logThursday(form("6", "", "Sparring")))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Enter the minutes as a whole number.")
        .contains("Logged: effort 5, 60 min, Boxing · Sparring")
        .doesNotContain("name=\"effort\"");
  }

  @Test
  void loggingAnAlreadyLoggedOccurrenceShowsTheExistingLogAndTheNotice() {
    logThursdayBoxing("Sparring", 5);

    assertThat(logThursdayBoxing("Conditioning", 8))
        .hasStatus(HttpStatus.CONFLICT)
        .bodyText()
        .contains("is already logged")
        .contains("Logged: effort 5, 60 min, Boxing · Sparring")
        .doesNotContain("name=\"effort\"", "/skip\"");
  }

  @Test
  void skippingALoggedOccurrenceShowsItLoggedAndTheNotice() {
    logThursdayBoxing("Sparring", 5);

    assertThat(skipThursdayBoxing())
        .hasStatus(HttpStatus.CONFLICT)
        .bodyText()
        .contains("is logged, so it cannot be skipped")
        .contains("Logged: effort 5, 60 min, Boxing · Sparring")
        .doesNotContain("name=\"effort\"", "/skip\"");
  }

  @Test
  void loggingAnOccurrenceThatHasNotStartedShowsThePageAndTheNotice() {
    assertThat(
            mvc.post()
                .uri(THU_FULL_BODY + "/log")
                .with(user("athlete"))
                .with(csrf())
                .param("effort", "6")
                .param("minutes", "75"))
        .hasStatus(HttpStatus.CONFLICT)
        .bodyText()
        .contains("has not started yet")
        .contains("<h1>Gym · Full Body</h1>")
        .doesNotContain("name=\"effort\"")
        .contains("action=\"/sessions/thu-full-body/2026-12-17/skip\"");
  }

  @Test
  void acceptingTheIntensityCutShowsThursdayFullBodyWithItsAdjustedPrescription() {
    logThursdayBoxing("Conditioning", 8);

    assertThat(decide(THU_FULL_BODY, "Cut intensity", "accept")).hasRedirectedUrl(THU_FULL_BODY);

    assertThat(body(THU_FULL_BODY))
        .containsPattern(
            "(?s)<h1>Gym · Full Body</h1>.*Adjusted.*Back squat.*4 × 72% 1RM.*<h2>Adjustments</h2>")
        .doesNotContain("<h3>Cut intensity</h3>");
    assertThat(body("/plan")).containsPattern("(?s)Gym · Full Body.*Back squat.*4 × 72% 1RM");
  }

  @Test
  void acceptingTheExchangeGivesThursdayTheUpperSessionAndLeavesThePlanAsItWas() {
    logThursdayBoxing("Conditioning", 8);

    assertThat(decide(THU_FULL_BODY, "Exchange", "accept")).hasRedirectedUrl(THU_FULL_BODY);

    assertThat(body(THU_FULL_BODY))
        .contains("<h1>Gym · Upper</h1>", "Exchanged")
        .containsPattern("(?s)<h1>.*Bench press.*4 × 80% 1RM.*<h2>Adjustments</h2>");
    assertThat(body(SAT_UPPER)).contains("<h1>Gym · Full Body</h1>");
    assertThat(body("/plan"))
        .containsPattern("(?s)Thu 17 Dec.*17:00.*Gym · Upper.*Sat 19 Dec.*Gym · Full Body");
  }

  @ParameterizedTest
  @CsvSource({"Cut intensity, Exchange", "Exchange, Cut intensity"})
  void acceptingTheExchangeAndIntensityCutInEitherOrderGivesTheSameWeek(
      String first, String second) {
    assertThat(logThursdayBoxing("Conditioning", 8)).hasRedirectedUrl(THU_BOXING);
    String proposals = body(THU_FULL_BODY);
    DecisionForm acceptFirst = DecisionForm.on(proposals, first, "accept");
    DecisionForm acceptSecond = DecisionForm.on(proposals, second, "accept");

    assertThat(submit(acceptFirst)).hasRedirectedUrl(THU_FULL_BODY);
    assertThat(submit(acceptSecond)).hasRedirectedUrl(THU_FULL_BODY);

    assertThat(body(THU_FULL_BODY))
        .containsPattern("(?s)<h1>Gym · Upper</h1>.*Bench press.*4 × 72% 1RM")
        .doesNotContain("<h3>Exchange</h3>", "<h3>Cut intensity</h3>");
    assertThat(body(SAT_UPPER))
        .containsPattern("(?s)<h1>Gym · Full Body</h1>.*Back squat.*4 × 80% 1RM");
    assertThat(body("/plan"))
        .containsPattern("(?s)Thu 17 Dec.*17:00.*Gym · Upper.*Sat 19 Dec.*Gym · Full Body");
  }

  @Test
  void theVolumeCutAfterAnExchangeNamesSaturdayFullBody() {
    logThursdayBoxing("Conditioning", 8);
    assertThat(decide(THU_FULL_BODY, "Exchange", "accept")).hasRedirectedUrl(THU_FULL_BODY);

    clock.moveTo(Instant.parse("2026-12-18T20:00:00Z"));
    assertThat(skip("/sessions/fri-boxing/2026-12-18")).hasStatus3xxRedirection();
    Matcher conditioning =
        Pattern.compile("<option value=\"([^\"]+)\">Boxing · Conditioning</option>")
            .matcher(body("/sessions/unplanned"));
    assertThat(conditioning.find()).isTrue();
    assertThat(
            mvc.post()
                .uri("/sessions/unplanned")
                .with(user("athlete"))
                .with(csrf())
                .param("date", "2026-12-18")
                .param("time", "19:00")
                .param("minutes", "60")
                .param("effort", "8")
                .param("sessionType", conditioning.group(1)))
        .hasRedirectedUrl("/plan");

    Matcher cut =
        Pattern.compile("(?s)<h3>Cut volume</h3>(.*?)</article>")
            .matcher(group(SAT_UPPER, FOR_THIS_SESSION));
    assertThat(cut.find()).isTrue();
    assertThat(cut.group(1))
        .contains(
            "Boxing · Conditioning at effort 8 on Fri 19:00 loaded the lower body, and Gym · Full Body loads it too",
            "Back squat",
            "Romanian deadlift",
            "<p>Sat 19 Dec Gym · Full Body</p>");
  }

  @Test
  void rejectingTheExchangeWithAReasonProposesTheVolumeCutInstead() {
    logThursdayBoxing("Conditioning", 8);

    assertThat(decide(THU_FULL_BODY, "Exchange", "reject", "reason", "I want to squat today"))
        .hasRedirectedUrl(THU_FULL_BODY);

    assertThat(group(THU_FULL_BODY, FOR_THIS_SESSION))
        .contains("Cut volume", "Cut intensity")
        .doesNotContain("<h3>Exchange</h3>");
  }

  @Test
  void decidingAProposalTheEngineNoLongerMakesShowsThePageAndTheNotice() {
    logThursdayBoxing("Conditioning", 8);
    DecisionForm accept = DecisionForm.on(body(THU_FULL_BODY), "Cut intensity", "accept");
    skip(THU_FULL_BODY);

    assertThat(submit(accept))
        .hasStatus(HttpStatus.CONFLICT)
        .bodyText()
        .contains("This Adjustment is no longer proposed")
        .contains("<h1>Gym · Full Body</h1>");
  }

  @Test
  void decidingTheSameProposalTwiceShowsThePageAndTheNotice() {
    logThursdayBoxing("Conditioning", 8);
    DecisionForm reject = DecisionForm.on(body(THU_FULL_BODY), "Exchange", "reject");
    assertThat(submit(reject)).hasRedirectedUrl(THU_FULL_BODY);

    assertThat(submit(reject))
        .hasStatus(HttpStatus.CONFLICT)
        .bodyText()
        .contains("This Adjustment is no longer proposed");
  }

  @Test
  void aDecisionNamingNoAdjustmentIsABadRequest() {
    logThursdayBoxing("Conditioning", 8);

    assertThat(
            mvc.post()
                .uri(THU_FULL_BODY + "/adjustments/accept")
                .with(user("athlete"))
                .with(csrf())
                .param("rule", "R3_SYSTEMIC")
                .param("lever", "CUT_INTENSITY")
                .param("occurrenceSession", "thu-full-body")
                .exchange())
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void viewingThePagesStoresNoAdjustment() {
    logThursdayBoxing("Conditioning", 8);

    assertThat(group(THU_FULL_BODY, FOR_THIS_SESSION)).contains("Exchange", "Cut intensity");
    assertThat(body(SAT_UPPER)).contains("Exchange");
    assertThat(body("/plan")).contains("Gym · Full Body");
    assertThat(jdbc.sql("select count(*) from adjustment").query(Long.class).single()).isZero();
  }

  @Test
  void aLoggedSessionShowsItsSessionLoad() {
    logThursdayBoxing("Conditioning", 8);

    assertThat(body(THU_BOXING))
        .contains("Logged: effort 8, 60 min, Boxing · Conditioning · load 480");
  }

  @Test
  void thePlanLinksEachOccurrenceAndShowsWhatWasLogged() {
    logThursdayBoxing("Sparring", 5);

    assertThat(page("/plan"))
        .bodyText()
        .contains("href=\"/sessions/thu-full-body/2026-12-17\"")
        .containsPattern("(?s)href=\"/sessions/thu-boxing/2026-12-17\".*Logged");
  }

  @Test
  void anOccurrenceTwoWeeksBackShowsThePlansPrescriptionAndSaysAdjustmentsAreNotShown() {
    logThursdayBoxing("Conditioning", 8);
    assertThat(decide(THU_FULL_BODY, "Cut intensity", "accept")).hasRedirectedUrl(THU_FULL_BODY);

    clock.moveTo(Instant.parse("2026-12-31T09:30:00Z"));

    assertThat(body(THU_FULL_BODY))
        .containsPattern("(?s)<h1>Gym · Full Body</h1>.*" + NOT_SHOWN + ".*Back squat.*4 × 80% 1RM")
        .doesNotContain("Adjusted", "4 × 72% 1RM");
  }

  @Test
  void anOccurrenceOfLastWeekShowsItsAcceptedCutAndNoNotShownNotice() {
    logThursdayBoxing("Conditioning", 8);
    assertThat(decide(THU_FULL_BODY, "Cut intensity", "accept")).hasRedirectedUrl(THU_FULL_BODY);

    clock.moveTo(Instant.parse("2026-12-24T09:30:00Z"));

    assertThat(body(THU_FULL_BODY))
        .containsPattern("(?s)<h1>Gym · Full Body</h1>.*Adjusted.*Back squat.*4 × 72% 1RM")
        .doesNotContain(NOT_SHOWN);
  }

  @Test
  void aFixedSessionOccurrenceTwoWeeksBackSaysNothingAboutAdjustments() {
    clock.moveTo(Instant.parse("2026-12-31T09:30:00Z"));

    assertThat(body(THU_BOXING)).contains("<h1>Boxing</h1>").doesNotContain(NOT_SHOWN);
  }

  @Test
  void anOccurrenceTwoWeeksBackCanStillBeLogged() {
    clock.moveTo(Instant.parse("2026-12-31T09:30:00Z"));

    assertThat(body(THU_FULL_BODY)).contains(NOT_SHOWN, "name=\"effort\"");
  }

  private MvcTestResult page(String uri) {
    return mvc.get().uri(uri).with(user("athlete")).exchange();
  }

  private String body(String uri) {
    MvcTestResult result = page(uri);
    assertThat(result).hasStatusOk();
    try {
      return result.getResponse().getContentAsString();
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  /** The Adjustments group under {@code heading} on the page at {@code uri}; fails if absent. */
  private String group(String uri, String heading) {
    Matcher group =
        Pattern.compile("(?s)<h3>" + Pattern.quote(heading) + "</h3>(.*?)</section>")
            .matcher(body(uri));
    assertThat(group.find()).as("%s has a \"%s\" group", uri, heading).isTrue();
    return group.group(1);
  }

  /** Posts the {@code decision} form of the Adjustment headed {@code lever} on {@code uri}. */
  private MvcTestResult decide(String uri, String lever, String decision, String... params) {
    DecisionForm form = DecisionForm.on(body(uri), lever, decision);
    List<String[]> all = new ArrayList<>(form.params());
    for (int i = 0; i < params.length; i += 2) {
      all.add(new String[] {params[i], params[i + 1]});
    }
    return submit(new DecisionForm(form.action(), all));
  }

  private MvcTestResult submit(DecisionForm form) {
    var request = mvc.post().uri(form.action()).with(user("athlete")).with(csrf());
    for (String[] param : form.params()) {
      request = request.param(param[0], param[1]);
    }
    return request.exchange();
  }

  private MvcTestResult skip(String uri) {
    return mvc.post().uri(uri + "/skip").with(user("athlete")).with(csrf()).exchange();
  }

  private static int occurrencesOf(String text, String part) {
    return text.split(Pattern.quote(part), -1).length - 1;
  }

  private MvcTestResult skipThursdayBoxing() {
    return mvc.post().uri(THU_BOXING + "/skip").with(user("athlete")).with(csrf()).exchange();
  }

  private static String[][] form(String effort, String minutes, String sessionType) {
    return new String[][] {{"effort", effort}, {"minutes", minutes}, {"sessionType", sessionType}};
  }

  /** Posts the log form of Thursday boxing with {@code params}; a null value leaves it out. */
  private MvcTestResult logThursday(String[][] params) {
    var request = mvc.post().uri(THU_BOXING + "/log").with(user("athlete")).with(csrf());
    for (String[] param : params) {
      if (param[1] != null) {
        request = request.param(param[0], param[1]);
      }
    }
    return request.exchange();
  }

  private MvcTestResult logThursdayBoxing(String type, int effort) {
    return mvc.post()
        .uri(THU_BOXING + "/log")
        .with(user("athlete"))
        .with(csrf())
        .param("effort", String.valueOf(effort))
        .param("minutes", "60")
        .param("sessionType", type)
        .param("name", "")
        .param("systemic", "")
        .param("lowerBody", "")
        .param("upperBodyImpact", "")
        .exchange();
  }

  /** Thursday 17 December 2026, 10:30 in Madrid, unless a test moves the clock. */
  @TestConfiguration(proxyBeanMethods = false)
  static class AfterThursdayBoxing {
    static final Instant NOW = Instant.parse("2026-12-17T09:30:00Z");

    @Bean
    @Primary
    MovableClock afterThursdayBoxing() {
      return new MovableClock(NOW);
    }
  }

  /** A clock in Madrid that stands still at an instant until a test moves it. */
  static final class MovableClock extends Clock {
    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private volatile Instant instant;

    MovableClock(Instant instant) {
      this.instant = instant;
    }

    void moveTo(Instant instant) {
      this.instant = instant;
    }

    @Override
    public ZoneId getZone() {
      return MADRID;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return Clock.fixed(instant, zone);
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
