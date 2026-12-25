package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.athleteengine.SessionOccurrencePageIT.AfterThursdayBoxing;
import com.athleteengine.SessionOccurrencePageIT.MovableClock;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.PlanRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
@Import({TestcontainersConfiguration.class, AfterThursdayBoxing.class})
@Transactional
class PlanEditorPageIT {

  private static final String EDIT = "/plan/edit";
  private static final String FULL_BODY = "/sessions/thu-full-body/2026-12-17";
  private static final String BOXING = "/sessions/thu-boxing/2026-12-17";
  private static final String FIXED = "fixed:Boxing";
  private static final String PRESCRIBED = "type:3:Gym:Full Body";
  private static final Pattern BASE = Pattern.compile("name=\"base\" value=\"([^\"]*)\"");
  private static final Pattern SESSION_LINK =
      Pattern.compile("href=\"/plan/edit\\?session=([0-9a-f-]{36})\"");

  @Autowired MockMvcTester mvc;
  @Autowired MovableClock clock;
  @Autowired PlanRepository plans;
  @Autowired AthleteRepository athletes;

  @BeforeEach
  void startAfterThursdayBoxing() {
    clock.moveTo(AfterThursdayBoxing.NOW);
  }

  @Test
  void requiresLoginAndCsrfWithoutWriting() {
    assertThat(mvc.get().uri(EDIT).accept(MediaType.TEXT_HTML)).hasRedirectedUrl("/login");
    assertThat(mvc.post().uri(EDIT).with(csrf()).accept(MediaType.TEXT_HTML))
        .hasRedirectedUrl("/login");
    assertThat(mvc.post().uri(EDIT).with(user("athlete")).param("action", "save"))
        .hasStatus(HttpStatus.FORBIDDEN);
    assertVersions(1);
  }

  @Test
  void theDatedWeekLinksToASeparateRecurringEditor() {
    assertThat(page("/plan"))
        .hasStatusOk()
        .bodyText()
        .contains("href=\"/plan/edit\"", "Mon 14 Dec", "Sun 20 Dec", FULL_BODY, "4 × 80% 1RM")
        .doesNotContain("Mon 21 Dec", "Remove Session");
    assertThat(page(EDIT))
        .hasStatusOk()
        .bodyText()
        .contains(
            "Recurring Plan",
            "take effect immediately",
            "already started",
            "Add Session",
            "href=\"/plan/edit?session=thu-full-body\"",
            "hx-boost=\"true\" hx-select=\"main\" hx-target=\"main\" hx-swap=\"outerHTML show:none\"",
            "name=\"_csrf\"")
        .doesNotContain(FULL_BODY, "Mon 14 Dec");
    assertVersions(1);
  }

  @Test
  void addsFixedThenConvertsInBothDirectionsAndRemovesTheSameSession() {
    assertThat(friday("save", base(EDIT), "", FIXED, "42")).hasRedirectedUrl(EDIT);
    var link = SESSION_LINK.matcher(body(page(EDIT)));
    assertThat(link.find()).isTrue();
    String id = link.group(1);
    String url = EDIT + "?session=" + id;
    assertThat(page(url))
        .hasStatusOk()
        .bodyText()
        .contains("value=\"42\"", "value=\"fixed:Boxing\" selected")
        .containsPattern("<section id=\"prescription\"[^>]* hidden");
    assertThat(page("/plan")).bodyText().contains("/sessions/" + id + "/2026-12-18", "42 min");

    tick(1);
    assertThat(
            friday("save", base(url), id, PRESCRIBED, "51")
                .param("name", "Squat, pause", "Row")
                .param("region", "LOWER_BODY", "UPPER_BODY")
                .param("sets", "5", "3")
                .param("intensityKind", "PERCENT", "RIR")
                .param("intensity", "82.5", "2"))
        .hasRedirectedUrl(EDIT);
    assertThat(page(url))
        .hasStatusOk()
        .bodyText()
        .contains(
            "value=\"51\"",
            "value=\"82.5\"",
            "value=\"PERCENT\" selected",
            "value=\"RIR\" selected")
        .containsPattern("(?s)value=\"Squat, pause\".*value=\"Row\"")
        .doesNotContainPattern("<section id=\"prescription\"[^>]* hidden");
    assertThat(page("/sessions/" + id + "/2026-12-18"))
        .hasStatusOk()
        .bodyText()
        .containsPattern("(?s)Squat, pause.*5 × 82.5% 1RM.*Row.*3 × RIR 2");

    tick(2);
    assertThat(friday("save", base(url), id, FIXED, "52")).hasRedirectedUrl(EDIT);
    assertThat(page(url))
        .hasStatusOk()
        .bodyText()
        .contains("value=\"52\"")
        .doesNotContain("Squat, pause");
    tick(3);
    assertThat(friday("remove", base(url), id, FIXED, "52")).hasRedirectedUrl(EDIT);
    assertThat(page(EDIT)).bodyText().doesNotContain(id);
    assertThat(page("/plan")).bodyText().doesNotContain(id);
    assertVersions(5);
  }

  @Test
  void addsAndRemovesRowsWithoutSavingOrDiscardingInput() {
    String base = base(EDIT);
    assertThat(
            friday("add-exercise", base, "", PRESCRIBED, "wrong")
                .param("name", "Deadlift, pause")
                .param("region", "LOWER_BODY")
                .param("sets", "4")
                .param("intensityKind", "RIR")
                .param("intensity", "2"))
        .hasStatusOk()
        .bodyText()
        .contains(
            "value=\"wrong\"",
            "value=\"Deadlift, pause\"",
            "value=\"LOWER_BODY\" selected",
            "value=\"type:3:Gym:Full Body\" selected",
            "Exercise 2",
            "value=\"2\"",
            "hx-select=\"#prescription\" hx-target=\"this\" hx-swap=\"outerHTML show:none\"")
        .containsPattern("<script src=\"/webjars/htmx\\.org/[^\"]+/htmx\\.min\\.js\"")
        .containsPattern("(?s)(<button [^>]*hx-post=\"/plan/edit\"[^>]*>.*){3}")
        .doesNotContain("formaction");
    assertThat(
            friday("remove-exercise:0", base, "", PRESCRIBED, "wrong")
                .param("name", "Deadlift, pause", "Bench")
                .param("region", "LOWER_BODY", "UPPER_BODY")
                .param("sets", "4", "5")
                .param("intensityKind", "RIR", "PERCENT")
                .param("intensity", "2", "80"))
        .hasStatusOk()
        .bodyText()
        .contains(
            "value=\"wrong\"",
            "value=\"Bench\"",
            "value=\"UPPER_BODY\" selected",
            "value=\"5\"",
            "value=\"PERCENT\" selected",
            "value=\"80\"")
        .doesNotContain("Deadlift, pause", "Exercise 2");
    assertVersions(1);
  }

  @Test
  void invalidWritesKeepTheEnteredValuesAndDoNotAppend() {
    String base = base(EDIT);
    assertThat(friday("save", base, "", PRESCRIBED, "45"))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("A non-fixed Session needs at least one exercise", "value=\"45\"");
    assertThat(friday("save", base, "", "fixed:Unlisted", "46"))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains(
            "Choose an existing Discipline", "value=\"fixed:Unlisted\" selected", "value=\"46\"");
    assertThat(
            friday("save", base, "", PRESCRIBED, "48")
                .param("name", "Bench & pause")
                .param("region", "UPPER_BODY")
                .param("sets", "2.5")
                .param("intensityKind", "RIR")
                .param("intensity", "3"))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains(
            "Enter sets as a whole number",
            "value=\"Bench &amp; pause\"",
            "value=\"2.5\"",
            "value=\"UPPER_BODY\" selected",
            "value=\"RIR\" selected",
            "value=\"3\"");
    assertVersions(1);
  }

  @Test
  void aStaleEditCannotOverwriteAndOffersAFreshForm() {
    String url = EDIT + "?session=fri-boxing";
    String stale = base(url);
    assertThat(friday("save", stale, "fri-boxing", FIXED, "44")).hasRedirectedUrl(EDIT);
    tick(1);
    assertThat(friday("save", stale, "fri-boxing", FIXED, "43"))
        .hasStatus(HttpStatus.CONFLICT)
        .bodyText()
        .contains(
            "The Plan has changed. Reload it before saving.",
            "value=\"43\"",
            "name=\"base\" value=\"" + stale + "\"",
            "href=\"" + url + "\">Reload current Session");
    assertThat(page(url))
        .hasStatusOk()
        .bodyText()
        .contains("value=\"44\"")
        .doesNotContain("value=\"43\"");
    assertVersions(2);
  }

  @Test
  void rawTemplateStaysUnadjustedAndAnAcceptedCutAppliesToTheEditedPrescription() {
    assertThat(
            mvc.post()
                .uri(BOXING + "/log")
                .with(user("athlete"))
                .with(csrf())
                .param("effort", "8")
                .param("minutes", "60")
                .param("sessionType", "Conditioning"))
        .hasRedirectedUrl(BOXING);
    var decision = DecisionForm.on(body(page(FULL_BODY)), "Cut intensity", "accept");
    var accept = mvc.post().uri(decision.action()).with(user("athlete")).with(csrf());
    for (String[] param : decision.params()) {
      accept.param(param[0], param[1]);
    }
    assertThat(accept).hasRedirectedUrl(FULL_BODY);
    assertThat(page(FULL_BODY)).bodyText().contains("Adjusted", "4 × 72% 1RM");
    String url = EDIT + "?session=thu-full-body";
    assertThat(page(url))
        .hasStatusOk()
        .bodyText()
        .contains("value=\"Back squat\"", "value=\"80.0\"")
        .doesNotContain("value=\"72.0\"", "Adjusted");

    assertThat(
            form("save", base(url), "thu-full-body", PRESCRIBED, "70")
                .param("day", "THURSDAY")
                .param("time", "17:00")
                .param("name", "New squat")
                .param("region", "LOWER_BODY")
                .param("sets", "5")
                .param("intensityKind", "PERCENT")
                .param("intensity", "90"))
        .hasRedirectedUrl(EDIT);
    assertThat(page(FULL_BODY)).bodyText().contains("Adjusted", "New squat", "5 × 81% 1RM");

    clock.moveTo(Instant.parse("2026-12-17T17:00:00Z"));
    assertThat(friday("remove", base(url), "thu-full-body", "", "")).hasRedirectedUrl(EDIT);
    assertThat(page(EDIT)).bodyText().doesNotContain("thu-full-body");
    assertThat(page(FULL_BODY))
        .hasStatusOk()
        .bodyText()
        .contains("Adjusted", "New squat", "5 × 81% 1RM");
    assertThat(page("/plan")).bodyText().contains(FULL_BODY, "5 × 81% 1RM", "Logged");
    assertThat(page("/sessions/thu-full-body/2026-12-24")).hasStatus(HttpStatus.NOT_FOUND);
    assertVersions(3);
  }

  private MvcTestResult page(String url) {
    return mvc.get().uri(url).with(user("athlete")).exchange();
  }

  private String base(String url) {
    var matcher = BASE.matcher(body(page(url)));
    assertThat(matcher.find()).as("base version on %s", url).isTrue();
    return matcher.group(1);
  }

  private static String body(MvcTestResult page) {
    assertThat(page).hasStatusOk();
    return new String(page.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
  }

  private MockMvcRequestBuilder friday(
      String action, String base, String session, String choice, String minutes) {
    return form(action, base, session, choice, minutes)
        .param("day", "FRIDAY")
        .param("time", "13:15");
  }

  private MockMvcRequestBuilder form(
      String action, String base, String session, String choice, String minutes) {
    return mvc.post()
        .uri(EDIT)
        .with(user("athlete"))
        .with(csrf())
        .param("action", action)
        .param("base", base)
        .param("session", session)
        .param("choice", choice)
        .param("minutes", minutes);
  }

  private void tick(long seconds) {
    clock.moveTo(AfterThursdayBoxing.NOW.plusSeconds(seconds));
  }

  private void assertVersions(int count) {
    assertThat(plans.history(athletes.soleAthlete()).versions()).hasSize(count);
  }
}
