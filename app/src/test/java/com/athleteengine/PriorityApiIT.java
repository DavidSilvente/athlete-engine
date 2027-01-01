package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.Sql.ExecutionPhase;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The JSON API of the Discipline priority, as docs/api/priority.md defines it, on Thursday 17
 * December 2026 at 10:30 in Madrid, right after the Fixed boxing Session and before Thursday's Full
 * Body at 18:00.
 */
@SpringBootTest(
    properties = {
      "APP_USERNAME=athlete",
      "APP_PASSWORD=${random.uuid}",
      "APP_REMEMBER_ME_KEY=${random.uuid}"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AfterThursdayBoxing.class})
@Sql(scripts = "/clean-week.sql")
@Sql(
    statements = {
      "delete from session_type where name = 'Match'",
      "delete from discipline where name = 'Football'",
      "update discipline set priority_rank = null"
    })
@Sql(scripts = "/clean-week.sql", executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
@Sql(
    executionPhase = ExecutionPhase.AFTER_TEST_METHOD,
    statements = {
      "delete from session_type where name = 'Match'",
      "delete from discipline where name = 'Football'",
      "update discipline set priority_rank = null"
    })
class PriorityApiIT {

  private static final String PRIORITY = "/api/priority";
  private static final String THU_BOXING = "/api/sessions/thu-boxing/2026-12-17";
  private static final String THU_FULL_BODY = "/api/sessions/thu-full-body/2026-12-17";

  @Autowired MockMvcTester mvc;
  @Autowired MovableClock clock;

  @BeforeEach
  void startRightAfterThursdayBoxing() {
    clock.moveTo(AfterThursdayBoxing.NOW);
  }

  @Test
  void signedOutItAnswers401AndStoresNothing() {
    assertThat(mvc.get().uri(PRIORITY)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(
            mvc.post()
                .uri(PRIORITY)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(ranking(rank("Gym", 1))))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertUnranked();
  }

  @Test
  void aWriteWithoutTheCsrfTokenIsForbidden() {
    assertThat(
            mvc.post()
                .uri(PRIORITY)
                .with(user("athlete"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(ranking(rank("Gym", 1))))
        .hasStatus(HttpStatus.FORBIDDEN);
    assertUnranked();
  }

  @Test
  void theFoundersDisciplinesStartUnranked() {
    assertUnranked();
  }

  @Test
  void rankingGymAboveBoxingShowsThemInThatOrder() {
    MvcTestResult result = post(ranking(rank("Boxing", 2), rank("Gym", 1)));

    assertThat(result).hasStatusOk();
    assertRanked(text(result), rank("Gym", 1), rank("Boxing", 2));
    assertRanked(body(PRIORITY), rank("Gym", 1), rank("Boxing", 2));
  }

  @Test
  void reorderingPutsBoxingFirst() {
    post(ranking(rank("Gym", 1), rank("Boxing", 2)));

    assertThat(post(ranking(rank("Gym", 2), rank("Boxing", 1)))).hasStatusOk();

    assertRanked(body(PRIORITY), rank("Boxing", 1), rank("Gym", 2));
  }

  @Test
  void unrankingADisciplineLeavesTheOtherRankedFirst() {
    post(ranking(rank("Gym", 1), rank("Boxing", 2)));

    assertThat(post(ranking(rank("Gym", null), rank("Boxing", 2)))).hasStatusOk();

    assertRanked(body(PRIORITY), rank("Boxing", 1), rank("Gym", null));
  }

  @Test
  void twoDisciplinesOfTheSameRankAreRefusedStoringNothing() {
    post(ranking(rank("Gym", 1)));

    assertRefused(
        ranking(rank("Boxing", 1), rank("Gym", 1)), "Give each ranked Discipline its own rank.");

    assertRanked(body(PRIORITY), rank("Gym", 1), rank("Boxing", null));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = ';',
      textBlock =
          """
          {}; Choose a rank for each Discipline, or leave it unranked.
          {"disciplines": [null]}; Choose a rank for each Discipline, or leave it unranked.
          {"disciplines": [{"discipline": "Gym", "rank": 0}]}; Choose a rank for each Discipline, or leave it unranked.
          {"disciplines": [{"discipline": "Gym", "rank": 2}]}; Choose a rank for each Discipline, or leave it unranked.
          {"disciplines": [{"rank": 1}]}; Name the Discipline
          {"disciplines": [{"discipline": "Chess", "rank": 1}]}; Unknown Discipline: Chess
          {"disciplines": [{"discipline": "Gym", "rank": 1}, {"discipline": "gym", "rank": 2}]}; Gym is ranked twice
          {"disciplines": [{"discipline": "Gym", "rank": "1"}]}; The request body could not be read.
          {"disciplines": [{"discipline": "Gym", "rank": 1.5}]}; The request body could not be read.
          """)
  void anInvalidRankingIsRefusedStoringNothing(String request, String detail) {
    assertRefused(request, detail);
    assertUnranked();
  }

  @Test
  void aDisciplineDefinedWhileLoggingAnUnplannedSessionShowsUnrankedReadyToRank() {
    post(ranking(rank("Gym", 1), rank("Boxing", 2)));
    assertThat(
            post(
                "/api/sessions/unplanned",
                """
                {"date": "2026-12-16", "time": "19:00", "minutes": 90, "effort": 6,
                 "newSessionType": {"discipline": "Football", "name": "Match",
                                    "systemic": "MEDIUM", "lowerBody": "HIGH",
                                    "upperBodyImpact": "LOW"}}\
                """))
        .hasStatusOk();

    assertRanked(body(PRIORITY), rank("Gym", 1), rank("Boxing", 2), rank("Football", null));

    assertThat(post(ranking(rank("Gym", 1), rank("Boxing", 3), rank("Football", 2)))).hasStatusOk();
    assertRanked(body(PRIORITY), rank("Gym", 1), rank("Football", 2), rank("Boxing", 3));
  }

  @Test
  void withNoDisciplineRankedConditioningAtSevenIsHardForThursdayFullBody() {
    logThursdayConditioningAtSeven();

    assertThat(JsonPath.<List<String>>read(body(THU_FULL_BODY), "$.adjustments.forThis[*].reason"))
        .anySatisfy(reason ->
            assertThat(reason)
                .contains("Boxing · Conditioning at effort 7 on Thu 09:00 loaded the lower body"));
  }

  @Test
  void withGymRankedAboveBoxingConditioningAtSevenIsNotHardForThursdayFullBody() {
    post(ranking(rank("Gym", 1), rank("Boxing", 2)));

    logThursdayConditioningAtSeven();

    String fullBody = body(THU_FULL_BODY);
    assertThat(JsonPath.<List<Object>>read(fullBody, "$.adjustments.forThis")).isEmpty();
    assertThat(JsonPath.<List<Object>>read(fullBody, "$.adjustments.other")).isEmpty();
    assertThat(JsonPath.<List<Object>>read(fullBody, "$.missingLogs")).isEmpty();
  }

  private void logThursdayConditioningAtSeven() {
    assertThat(
            post(
                THU_BOXING + "/log",
                "{\"effort\": 7, \"minutes\": 60, \"sessionType\": \"Conditioning\"}"))
        .hasStatusOk();
  }

  private void assertUnranked() {
    assertRanked(body(PRIORITY), rank("Boxing", null), rank("Gym", null));
  }

  private static void assertRanked(String json, String... rows) {
    assertThat(JsonPath.<Map<String, Object>>read(json, "$")).containsOnlyKeys("disciplines");
    assertThat(JsonPath.<Object>read(json, "$.disciplines"))
        .isEqualTo(JsonPath.read("[" + String.join(",", Arrays.asList(rows)) + "]", "$"));
  }

  private void assertRefused(String request, String detail) {
    MvcTestResult result = post(request);
    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(JsonPath.<String>read(text(result), "$.detail")).isEqualTo(detail);
  }

  private static String rank(String discipline, Integer rank) {
    return "{\"discipline\": \"%s\", \"rank\": %s}".formatted(discipline, rank);
  }

  private static String ranking(String... rows) {
    return "{\"disciplines\": [" + String.join(",", rows) + "]}";
  }

  private MvcTestResult post(String json) {
    return post(PRIORITY, json);
  }

  private MvcTestResult post(String uri, String json) {
    return mvc.post()
        .uri(uri)
        .with(user("athlete"))
        .with(csrf())
        .contentType(MediaType.APPLICATION_JSON)
        .content(json)
        .exchange();
  }

  private String body(String uri) {
    MvcTestResult result = mvc.get().uri(uri).with(user("athlete")).exchange();
    assertThat(result).hasStatusOk();
    return text(result);
  }

  private static String text(MvcTestResult result) {
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }
}
