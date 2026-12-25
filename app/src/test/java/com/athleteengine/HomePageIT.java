package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The today-first home page, on Thursday 17 December 2026 at 10:30 in Madrid. */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, HomePageIT.ThursdayMorning.class})
@Sql(
    statements = {
      "delete from logged_session",
      "delete from skipped_session",
      "delete from adjustment"
    })
class HomePageIT {

  @Autowired MockMvcTester mvc;

  @Test
  void requiresLogin() {
    assertThat(mvc.get().uri("/").accept(MediaType.TEXT_HTML))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void greetsWithTodaysDate() {
    assertThat(home()).contains("Thursday 17 December");
  }

  @Test
  void headlinesTheNextOccurrenceLinkingToItsPage() {
    assertThat(home())
        .containsPattern(
            "(?s)<h1>\\s*<a href=\"/sessions/thu-full-body/2026-12-17\"[^>]*>Today: Gym · Full Body at 17:00</a>");
  }

  @Test
  void asksForTheMissingLogFirst() {
    assertThat(decision(home()))
        .contains("Log first", "before the engine proposes anything")
        .contains("href=\"/sessions/thu-boxing/2026-12-17\"");
  }

  @Test
  void offersTheAdjustmentsToDecideOnceNothingIsMissing() {
    logThursdayBoxing();

    String body = home();
    assertThat(body).doesNotContain("Log first");
    assertThat(decision(body))
        .contains("2 Adjustments to decide", "Exchange: Thu 17 Dec Gym · Full Body", "Review")
        .contains("href=\"/sessions/thu-full-body/2026-12-17\"");
  }

  @Test
  void linksEachDayOfTheWeekMarkingToday() {
    String body = home();
    for (int day = 14; day <= 20; day++) {
      assertThat(body).contains("href=\"/plan#2026-12-" + day + "\"");
    }
    assertThat(body)
        .containsPattern("href=\"/plan#2026-12-17\"[^>]*aria-current=\"date\"")
        .containsOnlyOnce("aria-current=\"date\"")
        .contains("Boxing, Fixed, not logged");
    assertThat(mvc.get().uri("/plan").with(user("athlete")))
        .bodyText()
        .contains("id=\"2026-12-14\"", "id=\"2026-12-20\"");
  }

  @Test
  void listsTodaysSessionsWithTheirPrescription() {
    assertThat(section(home(), "today"))
        .containsPattern("(?s)Boxing.*Gym · Full Body.*Back squat.*4 × 80% 1RM");
  }

  @Test
  void showsWhatWasLoggedToday() {
    logThursdayBoxing();

    assertThat(section(home(), "today"))
        .containsPattern("(?s)Boxing.*effort 8, 60 min.*load 480.*Logged");
  }

  @Test
  void listsTheRestOfTheWeekAsComingUp() {
    assertThat(section(home(), "coming"))
        .contains("Sat 19 Dec", "Gym · Upper", "Sun 20 Dec", "Gym · Lower")
        .doesNotContain("Thu 17 Dec", "Gym · Full Body");
  }

  @Test
  void endsWithTheWeeksAdherenceAndLinks() {
    assertThat(home())
        .contains("adherence 0 of 4")
        .contains(
            "href=\"/plan\"",
            "href=\"/sessions/unplanned\"",
            "href=\"/stats\"",
            "href=\"/plan/edit\"",
            "href=\"/priority\"")
        .contains("hx-get=\"/status\"");
  }

  private String home() {
    var result = mvc.get().uri("/").with(user("athlete")).exchange();
    assertThat(result).hasStatusOk();
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String decision(String body) {
    return section(body, "decision");
  }

  /** The section of class {@code name}; fails if absent. */
  private static String section(String body, String name) {
    Matcher section =
        Pattern.compile("(?s)<section class=\"" + name + "\"[^>]*>(.*?)</section>").matcher(body);
    assertThat(section.find()).as("a %s section", name).isTrue();
    return section.group(1);
  }

  private void logThursdayBoxing() {
    assertThat(
            mvc.post()
                .uri("/sessions/thu-boxing/2026-12-17/log")
                .with(user("athlete"))
                .with(csrf())
                .param("effort", "8")
                .param("minutes", "60")
                .param("sessionType", "Conditioning"))
        .hasStatus3xxRedirection();
  }

  /** Thursday 17 December 2026, 10:30 in Madrid. */
  @TestConfiguration(proxyBeanMethods = false)
  static class ThursdayMorning {
    @Bean
    @Primary
    Clock thursdayMorning() {
      return Clock.fixed(Instant.parse("2026-12-17T09:30:00Z"), ZoneId.of("Europe/Madrid"));
    }
  }
}
