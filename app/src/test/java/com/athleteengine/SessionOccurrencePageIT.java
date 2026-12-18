package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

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
@Sql(statements = {"delete from logged_session", "delete from skipped_session"})
class SessionOccurrencePageIT {

  private static final String THU_BOXING = "/sessions/thu-boxing/2026-12-17";
  private static final String THU_FULL_BODY = "/sessions/thu-full-body/2026-12-17";

  @Autowired MockMvcTester mvc;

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
    logThursdayBoxing("Conditioning", 8);

    assertThat(page(THU_BOXING))
        .bodyText()
        .contains("Logged: effort 8, 60 min, Boxing · Conditioning")
        .contains("Exchange", "Cut intensity")
        .doesNotContain("name=\"effort\"");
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
    mvc.post().uri(THU_BOXING + "/skip").with(user("athlete")).with(csrf()).exchange();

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
    assertThat(page("/sessions/thu-boxing/2026-12-16")).hasStatus(HttpStatus.NOT_FOUND);
  }

  @Test
  void anEffortOffTheScaleIsABadRequest() {
    assertThat(logThursdayBoxing("Sparring", 11)).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void thePlanLinksEachOccurrenceAndShowsWhatWasLogged() {
    logThursdayBoxing("Sparring", 5);

    assertThat(page("/plan"))
        .bodyText()
        .contains("href=\"/sessions/thu-full-body/2026-12-17\"")
        .containsPattern("(?s)href=\"/sessions/thu-boxing/2026-12-17\".*Logged");
  }

  private MvcTestResult page(String uri) {
    return mvc.get().uri(uri).with(user("athlete")).exchange();
  }

  private MvcTestResult logThursdayBoxing(String type, int effort) {
    return mvc.post()
        .uri(THU_BOXING + "/log")
        .with(user("athlete"))
        .with(csrf())
        .param("effort", String.valueOf(effort))
        .param("minutes", "60")
        .param("sessionType", type)
        .exchange();
  }

  /** Thursday 17 December 2026, 10:30 in Madrid. */
  @TestConfiguration(proxyBeanMethods = false)
  static class AfterThursdayBoxing {
    @Bean
    @Primary
    Clock afterThursdayBoxing() {
      return Clock.fixed(Instant.parse("2026-12-17T09:30:00Z"), ZoneId.of("Europe/Madrid"));
    }
  }
}
