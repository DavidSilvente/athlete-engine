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
 * Ranking the founder's Disciplines, on Thursday 17 December 2026 at 10:30 in Madrid, right after
 * the Fixed boxing Session and before Thursday's Full Body at 18:00.
 */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, DisciplinePriorityPageIT.AfterThursdayBoxing.class})
@Sql(
    executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD,
    statements = {
      "delete from logged_session",
      "delete from skipped_session",
      "delete from adjustment",
      "delete from session_type where name = 'Match'",
      "delete from discipline where name = 'Football'",
      "update discipline set priority_rank = null"
    })
@Sql(
    executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD,
    statements = {
      "delete from logged_session",
      "delete from skipped_session",
      "delete from adjustment",
      "delete from session_type where name = 'Match'",
      "delete from discipline where name = 'Football'",
      "update discipline set priority_rank = null"
    })
class DisciplinePriorityPageIT {

  private static final String PRIORITY = "/priority";
  private static final String THU_BOXING = "/sessions/thu-boxing/2026-12-17";
  private static final String THU_FULL_BODY = "/sessions/thu-full-body/2026-12-17";

  @Autowired MockMvcTester mvc;

  @Test
  void requiresLogin() {
    assertThat(mvc.get().uri(PRIORITY).accept(MediaType.TEXT_HTML))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void theFoundersDisciplinesStartUnranked() {
    assertThat(get(PRIORITY))
        .hasStatusOk()
        .bodyText()
        .containsPattern("(?s)Boxing.*Unranked.*Gym.*Unranked")
        .doesNotContain("selected=\"selected\">1<");
  }

  @Test
  void rankingGymAboveBoxingShowsThemInThatOrder() {
    assertThat(rank("Boxing", "2", "Gym", "1")).hasRedirectedUrl(PRIORITY);

    assertThat(get(PRIORITY))
        .bodyText()
        .containsPattern("(?s)Gym.*selected=\"selected\">1<.*Boxing.*selected=\"selected\">2<");
  }

  @Test
  void reorderingPutsBoxingFirst() {
    rank("Gym", "1", "Boxing", "2");

    assertThat(rank("Gym", "2", "Boxing", "1")).hasRedirectedUrl(PRIORITY);

    assertThat(get(PRIORITY))
        .bodyText()
        .containsPattern("(?s)Boxing.*selected=\"selected\">1<.*Gym.*selected=\"selected\">2<");
  }

  @Test
  void unrankingADisciplineLeavesTheOtherRankedFirst() {
    rank("Gym", "1", "Boxing", "2");

    assertThat(rank("Gym", "", "Boxing", "2")).hasRedirectedUrl(PRIORITY);

    assertThat(get(PRIORITY))
        .bodyText()
        .containsPattern(
            "(?s)Boxing.*selected=\"selected\">1<.*Gym.*<option value=\"\" selected=\"selected\">Unranked");
  }

  @Test
  void twoDisciplinesOfTheSameRankAreRefusedKeepingWhatWasEntered() {
    rank("Gym", "1");

    assertThat(rank("Boxing", "1", "Gym", "1"))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyText()
        .contains("Give each ranked Discipline its own rank.")
        .containsPattern("(?s)Boxing.*selected=\"selected\">1<.*Gym.*selected=\"selected\">1<");
    assertThat(get(PRIORITY))
        .bodyText()
        .containsPattern("(?s)Gym.*selected=\"selected\">1<.*Boxing.*Unranked");
  }

  @Test
  void aDisciplineDefinedWhileLoggingAnUnplannedSessionShowsUnrankedReadyToRank() {
    rank("Gym", "1", "Boxing", "2");
    assertThat(
            mvc.post()
                .uri("/sessions/unplanned")
                .with(user("athlete"))
                .with(csrf())
                .param("date", "2026-12-16")
                .param("time", "19:00")
                .param("minutes", "90")
                .param("effort", "6")
                .param("sessionType", "")
                .param("discipline", "Football")
                .param("name", "Match")
                .param("systemic", "MEDIUM")
                .param("lowerBody", "HIGH")
                .param("upperBodyImpact", "LOW"))
        .hasRedirectedUrl("/plan");

    assertThat(get(PRIORITY))
        .bodyText()
        .containsPattern(
            "(?s)Gym.*Boxing.*Football.*<option value=\"\" selected=\"selected\">Unranked");

    assertThat(rank("Gym", "1", "Boxing", "3", "Football", "2")).hasRedirectedUrl(PRIORITY);
    assertThat(get(PRIORITY))
        .bodyText()
        .containsPattern(
            "(?s)Gym.*selected=\"selected\">1<.*Football.*selected=\"selected\">2<"
                + ".*Boxing.*selected=\"selected\">3<");
  }

  @Test
  void withNoDisciplineRankedConditioningAtSevenIsHardForThursdayFullBody() {
    logThursdayConditioningAtSeven();

    assertThat(get(THU_FULL_BODY))
        .bodyText()
        .contains("Boxing · Conditioning at effort 7 on Thu 09:00 loaded the lower body");
  }

  @Test
  void withGymRankedAboveBoxingConditioningAtSevenIsNotHardForThursdayFullBody() {
    rank("Gym", "1", "Boxing", "2");

    logThursdayConditioningAtSeven();

    assertThat(get(THU_FULL_BODY))
        .bodyText()
        .contains("No Adjustments for the next 24 h.")
        .doesNotContain("loaded the lower body");
  }

  private void logThursdayConditioningAtSeven() {
    assertThat(
            mvc.post()
                .uri(THU_BOXING + "/log")
                .with(user("athlete"))
                .with(csrf())
                .param("effort", "7")
                .param("minutes", "60")
                .param("sessionType", "Conditioning"))
        .hasRedirectedUrl(THU_BOXING);
  }

  /** Posts the form with each Discipline followed by its rank, blank for unranked. */
  private MvcTestResult rank(String... disciplinesAndRanks) {
    var request = mvc.post().uri(PRIORITY).with(user("athlete")).with(csrf());
    for (int i = 0; i < disciplinesAndRanks.length; i += 2) {
      request =
          request
              .param("discipline", disciplinesAndRanks[i])
              .param("rank", disciplinesAndRanks[i + 1]);
    }
    return request.exchange();
  }

  private MvcTestResult get(String uri) {
    return mvc.get().uri(uri).with(user("athlete")).exchange();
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
