package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.io.UnsupportedEncodingException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Acceptance rate and adherence per week on the founder's seeded data, on Thursday 17 December 2026
 * at 10:30 in Madrid. The seeded Plan applies from Monday 14 December, so there is one week.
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
class StatsPageIT {

  private static final String THU_FULL_BODY = "/sessions/thu-full-body/2026-12-17";

  @Autowired MockMvcTester mvc;

  @Test
  void requiresLogin() {
    assertThat(mvc.get().uri("/stats").accept(MediaType.TEXT_HTML))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void withNothingDecidedTheWeekShowsItsAdherenceAndNoAcceptanceRate() {
    // Started so far: Monday, Tuesday (×2) and Thursday boxing; none logged.
    assertThat(mvc.get().uri("/stats").with(user("athlete")))
        .hasStatusOk()
        .bodyText()
        .containsPattern("(?s)Mon 14 Dec.*0 of 4 completed \\(0%\\).*No Adjustments decided");
  }

  @Test
  void showsTheAcceptanceRateAndAdherenceOfTheWeek() {
    post(
        "/sessions/thu-boxing/2026-12-17/log",
        "effort",
        "8",
        "minutes",
        "60",
        "sessionType",
        "Conditioning");
    post("/sessions/mon-boxing/2026-12-14/skip");
    post(decisionPath("Exchange", "reject"));
    post(decisionPath("Cut intensity", "accept"));

    assertThat(mvc.get().uri("/stats").with(user("athlete")))
        .bodyText()
        .containsPattern("(?s)Mon 14 Dec.*1 of 4 completed \\(25%\\).*1 of 2 accepted \\(50%\\)");
  }

  @Test
  void theHomePageLinksToTheStats() {
    assertThat(mvc.get().uri("/").with(user("athlete"))).bodyText().contains("href=\"/stats\"");
  }

  private String decisionPath(String lever, String decision) {
    String body;
    try {
      body =
          mvc.get()
              .uri(THU_FULL_BODY)
              .with(user("athlete"))
              .exchange()
              .getResponse()
              .getContentAsString();
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
    Matcher form =
        Pattern.compile(
                "(?s)<h3>"
                    + Pattern.quote(lever)
                    + "</h3>.*?action=\"([^\"]*/adjustments/\\d+/"
                    + decision
                    + ")\"")
            .matcher(body);
    assertThat(form.find()).isTrue();
    return form.group(1);
  }

  private void post(String uri, String... params) {
    var request = mvc.post().uri(uri).with(user("athlete")).with(csrf());
    for (int i = 0; i < params.length; i += 2) {
      request = request.param(params[i], params[i + 1]);
    }
    assertThat(request).hasStatus3xxRedirection();
  }
}
