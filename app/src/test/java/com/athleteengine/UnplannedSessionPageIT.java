package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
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
 * Logging an Unplanned session on the founder's seeded week, on Sunday 20 December 2026 at 09:45 in
 * Madrid, after a football match that morning and before Sunday's Lower at 10:00.
 */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, UnplannedSessionPageIT.SundayMorning.class})
@Sql(
    executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD,
    statements = {
      "delete from logged_session",
      "delete from skipped_session",
      "delete from adjustment",
      "delete from session_type where name = 'Match'",
      "delete from discipline where name = 'Football'"
    })
@Sql(
    executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD,
    statements = {
      "delete from logged_session",
      "delete from skipped_session",
      "delete from adjustment",
      "delete from session_type where name = 'Match'",
      "delete from discipline where name = 'Football'"
    })
class UnplannedSessionPageIT {

  private static final String UNPLANNED = "/sessions/unplanned";
  private static final String SUN_LOWER = "/sessions/sun-lower/2026-12-20";

  @Autowired MockMvcTester mvc;

  @Test
  void requiresLogin() {
    assertThat(mvc.get().uri(UNPLANNED).accept(MediaType.TEXT_HTML))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void aSundayMorningFootballMatchAtEightCutsTheLowerBodySetsOfSundayLower() {
    skip("/sessions/sat-upper/2026-12-19");

    assertThat(logUnplanned(footballMatch())).hasRedirectedUrl("/plan");

    assertThat(get(SUN_LOWER))
        .hasStatusOk()
        .bodyText()
        .contains("Cut volume")
        .contains("Football · Match at effort 8 on Sun 08:00 loaded the lower body")
        .containsPattern("(?s)Cut volume.*Back squat.*2 × 80% 1RM")
        .doesNotContain("Exchange");
  }

  @Test
  void theWeeksPlanShowsTheUnplannedSessionOnItsDay() {
    logUnplanned(footballMatch());

    assertThat(get("/plan"))
        .bodyText()
        .containsPattern("(?s)Sun 20 Dec.*08:00.*Football · Match.*Unplanned.*90 min.*effort 8");
  }

  @Test
  void aSessionTypeDefinedWhileLoggingCanBeChosenNextTime() {
    logUnplanned(footballMatch());

    assertThat(get(UNPLANNED))
        .bodyText()
        .contains("<option value=\"Football · Match\">Football · Match</option>")
        .contains("<option value=\"Football\">");
  }

  @Test
  void anUnplannedSessionCanTakeAnExistingSessionType() {
    Map<String, String> sparring = footballMatch();
    sparring.put("sessionType", "Boxing · Sparring");
    sparring.put("discipline", "");
    sparring.put("name", "");

    assertThat(logUnplanned(sparring)).hasRedirectedUrl("/plan");
    assertThat(get("/plan")).bodyText().containsPattern("(?s)Sun 20 Dec.*Boxing · Sparring");
  }

  @Test
  void anUnplannedSessionWithoutEffortIsRefusedKeepingWhatWasEntered() {
    Map<String, String> withoutEffort = footballMatch();
    withoutEffort.remove("effort");

    assertThat(logUnplanned(withoutEffort))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Choose an effort on the CR-10 scale, from 0 to 10.")
        .contains("value=\"Football\"", "value=\"Match\"", "value=\"90\"");
  }

  @Test
  void anUnplannedSessionWithoutASessionTypeIsRefused() {
    Map<String, String> untyped = footballMatch();
    untyped.put("name", "");

    assertThat(logUnplanned(untyped))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Name the Session type");
  }

  @Test
  void anUnplannedSessionThatHasNotStartedIsRefused() {
    Map<String, String> tonight = footballMatch();
    tonight.put("time", "20:00");

    assertThat(logUnplanned(tonight))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Football · Match on 2026-12-20 at 20:00 has not started yet");
    assertThat(get(UNPLANNED)).bodyText().doesNotContain("Football · Match");
  }

  /** The form for a football match of a new Session type, at 08:00 today, effort 8, 90 min. */
  private static Map<String, String> footballMatch() {
    Map<String, String> form = new LinkedHashMap<>();
    form.put("date", "2026-12-20");
    form.put("time", "08:00");
    form.put("minutes", "90");
    form.put("effort", "8");
    form.put("sessionType", "");
    form.put("discipline", "Football");
    form.put("name", "Match");
    form.put("systemic", "MEDIUM");
    form.put("lowerBody", "HIGH");
    form.put("upperBodyImpact", "LOW");
    return form;
  }

  private MvcTestResult logUnplanned(Map<String, String> params) {
    var request = mvc.post().uri(UNPLANNED).with(user("athlete")).with(csrf());
    for (Map.Entry<String, String> param : params.entrySet()) {
      request = request.param(param.getKey(), param.getValue());
    }
    return request.exchange();
  }

  private MvcTestResult get(String uri) {
    return mvc.get().uri(uri).with(user("athlete")).exchange();
  }

  private void skip(String uri) {
    assertThat(mvc.post().uri(uri + "/skip").with(user("athlete")).with(csrf()))
        .hasStatus3xxRedirection();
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
