package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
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
      "delete from session_type where name in ('Match', 'C', 'B · C')",
      "delete from discipline where name in ('Football', 'Padel', 'A', 'A · B')"
    })
@Sql(
    executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD,
    statements = {
      "delete from logged_session",
      "delete from skipped_session",
      "delete from adjustment",
      "delete from session_type where name in ('Match', 'C', 'B · C')",
      "delete from discipline where name in ('Football', 'Padel', 'A', 'A · B')"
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
  void theNewTypeFieldsExplainWhatEachDemandAxisDoes() {
    assertThat(get(UNPLANNED))
        .bodyText()
        .contains(
            "class=\"new-type\"",
            "How hard this kind of Session is on each area.",
            "Whole-body fatigue.",
            "Legs.",
            "Arms, shoulders and blows taken.");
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
  void aSessionTypeDefinedWhileLoggingCanBeChosenNextTime() throws Exception {
    logUnplanned(footballMatch());

    assertThat(options("Football · Match")).hasSize(1);
    assertThat(get(UNPLANNED)).bodyText().contains("<option value=\"Football\">");
  }

  @Test
  void anUnplannedSessionCanTakeAnExistingSessionType() throws Exception {
    assertThat(logUnplanned(withChosen(options("Boxing · Sparring").getFirst())))
        .hasRedirectedUrl("/plan");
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

  @Test
  void theSameUnplannedSessionSubmittedTwiceIsLoggedOnce() {
    assertThat(logUnplanned(footballMatch())).hasRedirectedUrl("/plan");
    assertThat(logUnplanned(footballMatch())).hasRedirectedUrl("/plan");

    assertThat(get("/plan"))
        .bodyText()
        .containsOnlyOnce("<small class=\"status\">Unplanned</small>");
  }

  @Test
  void anotherUnplannedSessionStartingAtTheSameTimeIsRefusedKeepingWhatWasEntered() {
    logUnplanned(footballMatch());
    Map<String, String> padel = footballMatch();
    padel.put("discipline", "Padel");

    assertThat(logUnplanned(padel))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("An Unplanned session starting at Sun 20 Dec 08:00 is already logged")
        .contains("value=\"Padel\"", "value=\"Match\"", "value=\"90\"");
    assertThat(get("/plan")).bodyText().containsPattern("(?s)08:00.*Football · Match.*90 min");
    assertThat(get(UNPLANNED)).bodyText().doesNotContain("Padel");
  }

  @Test
  void aNewSessionTypeNamedAsAnExistingOneInAnotherCaseIsTheExistingOne() {
    logUnplanned(footballMatch());
    Map<String, String> lowerCase = footballMatch();
    lowerCase.put("time", "09:00");
    lowerCase.put("minutes", "30");
    lowerCase.put("discipline", "football");
    lowerCase.put("name", "match");

    assertThat(logUnplanned(lowerCase)).hasRedirectedUrl("/plan");

    assertThat(get("/plan"))
        .bodyText()
        .containsPattern("(?s)09:00.*Football · Match.*Unplanned.*30 min")
        .doesNotContain("football · match");
    assertThat(get(UNPLANNED)).bodyText().doesNotContain("football");
  }

  @Test
  void aNewSessionTypeNamedAsAnExistingOneInAnotherCaseWithAnotherDemandProfileIsRefused() {
    logUnplanned(footballMatch());
    Map<String, String> lighter = footballMatch();
    lighter.put("time", "09:00");
    lighter.put("discipline", "football");
    lighter.put("name", "match");
    lighter.put("lowerBody", "LOW");

    assertThat(logUnplanned(lighter))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Football · Match is already defined, with another Demand profile");
  }

  @Test
  void ofTwoSessionTypesSharingADisplayNameTheOneChosenIsLogged() throws Exception {
    defineLastWeek("2026-12-14", "A", "B · C", "HIGH");
    defineLastWeek("2026-12-15", "A · B", "C", "LOW");
    skip("/sessions/sat-upper/2026-12-19");

    assertThat(logUnplanned(withChosen(options("A · B · C").get(0)))).hasRedirectedUrl("/plan");

    assertThat(get(SUN_LOWER))
        .bodyText()
        .contains("A · B · C at effort 8 on Sun 08:00 loaded the lower body");
  }

  @Test
  void ofTwoSessionTypesSharingADisplayNameTheOtherOneChosenIsLogged() throws Exception {
    defineLastWeek("2026-12-14", "A", "B · C", "HIGH");
    defineLastWeek("2026-12-15", "A · B", "C", "LOW");
    skip("/sessions/sat-upper/2026-12-19");

    assertThat(logUnplanned(withChosen(options("A · B · C").get(1)))).hasRedirectedUrl("/plan");

    assertThat(get(SUN_LOWER)).bodyText().doesNotContain("loaded the lower body");
    assertThat(get("/plan")).bodyText().containsPattern("(?s)Sun 20 Dec.*08:00.*A · B · C");
  }

  @Test
  void choosingAListedSessionTypeAndFillingInANewOneIsRefusedKeepingWhatWasEntered()
      throws Exception {
    Map<String, String> both = withChosen(options("Boxing · Sparring").getFirst());
    both.put("upperBodyImpact", "HIGH");

    assertThat(logUnplanned(both))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Choose a listed Session type or define a new one, not both.")
        .containsPattern(
            "<option value=\"[^\"]*\" selected=\"selected\">Boxing · Sparring</option>")
        .containsPattern("<option value=\"HIGH\" selected=\"selected\">High</option>");
    assertThat(get("/plan")).bodyText().doesNotContain("<small class=\"status\">Unplanned</small>");
  }

  @Test
  void anUnknownSessionTypeIsRefused() {
    assertThat(logUnplanned(withChosen("Boxing · Sparring")))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Unknown Session type: Boxing · Sparring");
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

  /**
   * Defines the Session type by logging a light Unplanned session of it on {@code date} last week,
   * out of this week's look-back, with only its lower-body demand above low.
   */
  private void defineLastWeek(String date, String discipline, String name, String lowerBody) {
    Map<String, String> form = footballMatch();
    form.put("date", date);
    form.put("effort", "1");
    form.put("minutes", "30");
    form.put("discipline", discipline);
    form.put("name", name);
    form.put("systemic", "LOW");
    form.put("lowerBody", lowerBody);
    assertThat(logUnplanned(form)).hasRedirectedUrl("/plan");
  }

  /** The form's values of the Session type options shown as {@code label}, in the order shown. */
  private List<String> options(String label) throws UnsupportedEncodingException {
    String page = get(UNPLANNED).getResponse().getContentAsString(StandardCharsets.UTF_8);
    return Pattern.compile("<option value=\"([^\"]*)\">" + Pattern.quote(label) + "</option>")
        .matcher(page)
        .results()
        .map(match -> match.group(1))
        .toList();
  }

  /** The football match form, with the listed Session type {@code value} and no new one. */
  private static Map<String, String> withChosen(String value) {
    Map<String, String> form = footballMatch();
    form.put("sessionType", value);
    for (String field : List.of("discipline", "name", "systemic", "lowerBody", "upperBodyImpact")) {
      form.put(field, "");
    }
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
