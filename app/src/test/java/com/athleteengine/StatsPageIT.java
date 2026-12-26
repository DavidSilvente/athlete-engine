package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.athleteengine.SessionOccurrencePageIT.MovableClock;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The weekly stats on the founder's seeded data, on Thursday 17 December 2026 at 10:30 in Madrid
 * unless a test moves the clock. The seeded Plan applies from Monday 14 December, so there is one
 * week until the clock reaches the next one.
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
      "delete from adjustment",
      "delete from session_type where name = 'Match'",
      "delete from discipline where name = 'Football'"
    })
class StatsPageIT {

  private static final String THU_FULL_BODY = "/sessions/thu-full-body/2026-12-17";

  private static final Instant NEXT_THURSDAY = Instant.parse("2026-12-24T09:30:00Z");

  @Autowired MockMvcTester mvc;
  @Autowired MovableClock clock;

  @BeforeEach
  void startRightAfterThursdayBoxing() {
    clock.moveTo(SessionOccurrencePageIT.AfterThursdayBoxing.NOW);
  }

  @Test
  void requiresLogin() {
    assertThat(mvc.get().uri("/stats").accept(MediaType.TEXT_HTML))
        .hasStatus3xxRedirection()
        .hasRedirectedUrl("/login");
  }

  @Test
  void withNothingDecidedTheWeekShowsItsAdherenceAndNoAcceptanceRate() {
    // Started so far: Monday, Tuesday (×2) and Thursday boxing; none logged.
    String body = stats();
    assertThat(text(body)).contains("Week of Mon 14 Dec · up to Thu 17 Dec");
    assertThat(text(section(body, "How much you trained")))
        .containsPattern("Adherence 0 of 4 0% Adjustments accepted No Adjustments decided");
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
    submit(decisionForm("Exchange", "reject"));
    submit(decisionForm("Cut intensity", "accept"));

    String body = stats();
    assertThat(text(body)).contains("Week of Mon 14 Dec");
    assertThat(text(section(body, "How much you trained")))
        .contains("Adherence 1 of 4 25% Adjustments accepted 1 of 2 50%");
  }

  @Test
  void opensAskingForTheMissingLogFirst() {
    assertThat(banner(stats()))
        .contains("href=\"/sessions/thu-boxing/2026-12-17\"")
        .satisfies(banner ->
            assertThat(text(banner))
                .startsWith("Watch out today Log first")
                .contains("Session to log before the engine proposes anything", "Log it"));
  }

  @Test
  void opensWithThePendingAdjustmentsAndTheirReasons() {
    log("thu-boxing/2026-12-17", "8", "Conditioning");

    String banner = banner(stats());
    assertThat(banner)
        .containsPattern(
            "<a href=\"/sessions/thu-full-body/2026-12-17\"[^>]*>Decide on the Session</a>");
    assertThat(text(banner))
        .startsWith("Watch out today")
        .doesNotContain("Log first")
        .contains(
            "Exchange: Thu 17 Dec Gym · Full Body",
            "Boxing · Conditioning at effort 8 on Thu 09:00 loaded the lower body",
            "Cut intensity: Thu 17 Dec Gym · Full Body",
            "was systemically hard: cut the intensity of Gym · Full Body.");
  }

  @Test
  void opensSayingThereIsNothingToWatchOutFor() {
    clock.moveTo(Instant.parse("2026-12-14T07:00:00Z"));

    assertThat(text(banner(stats())))
        .isEqualTo(
            "Watch out today Nothing to watch out for: no Adjustments proposed for the next 24 h.");
  }

  @Test
  void showsWhereTheWeekHit() {
    logTheWeek();

    String grid = section(stats(), "Where the week hit");
    assertThat(grid)
        .contains("<table", "<caption", "scope=\"col\"", "scope=\"row\"")
        .containsPattern("(?s)Upper body / impact.*Systemic.*Lower body");
    assertThat(text(grid))
        .contains("M T W T F S S Hard Mod.")
        .contains(
            "Each row is a body area, each column a day. A coloured cell means a Session that day"
                + " loaded that area; the number is its effort (0–10).")
        .contains("Hard: effort 7+ on an area rated High", "Moderate: lighter load on that area")
        .contains("Hard = effort 7 or more on a Session type rated High on that area.")
        .doesNotContain("Last week:");
    assertThat(row(grid, "Upper body / impact"))
        .containsExactly("9 hard", "7 hard", "", "8 moderate", "", "", "", "2", "2");
    assertThat(row(grid, "Systemic"))
        .containsExactly("9 hard", "6 moderate", "", "8 hard", "", "", "", "2", "1");
    assertThat(row(grid, "Lower body"))
        .containsExactly("9 moderate", "", "", "8 hard", "", "", "", "1", "1");
    assertThat(grid)
        .containsPattern("<td[^>]*class=\"hard\"[^>]*>\\s*<span>9</span>")
        .containsPattern("<td[^>]*class=\"moderate\"[^>]*>\\s*<span>8</span>")
        .contains("<span class=\"sr-only\">moderate</span>");

    clock.moveTo(NEXT_THURSDAY);
    assertThat(text(section(stats(), "Where the week hit")))
        .contains(
            "Hard = effort 7 or more on a Session type rated High on that area."
                + " Last week: upper 2, systemic 2, lower 1.");
  }

  @Test
  void showsHowMuchYouTrained() {
    logTheWeek();

    String card = section(stats(), "How much you trained");
    assertThat(text(card))
        .contains("Load so far 1,905", "Boxing 1,380", "Gym 525")
        .contains("Adherence 4 of 4 100%", "Load = effort (0–10) × minutes.")
        .doesNotContain("last week");
    assertThat(card).contains("aria-label=\"This week: 1905\"");

    clock.moveTo(NEXT_THURSDAY);
    log("thu-boxing/2026-12-24", "4", "Conditioning");
    String next = section(stats(), "How much you trained");
    assertThat(text(next))
        .contains("Load so far 240 vs 1,905 last week", "Boxing 240")
        .doesNotContain("Gym");
    assertThat(next).contains("aria-label=\"Last 2 weeks: 1905, 240\"");
  }

  @Test
  void showsTheLoadOfEveryDisciplineWhateverItIs() {
    post(
        "/sessions/unplanned",
        "date",
        "2026-12-16",
        "time",
        "19:00",
        "effort",
        "5",
        "minutes",
        "90",
        "sessionType",
        "",
        "discipline",
        "Football",
        "name",
        "Match",
        "systemic",
        "HIGH",
        "lowerBody",
        "HIGH",
        "upperBodyImpact",
        "LOW");

    assertThat(text(section(stats(), "How much you trained"))).contains("Football 450");
  }

  @Test
  void theTrendShowsAtMostSixWeeks() {
    clock.moveTo(Instant.parse("2027-02-04T09:30:00Z"));

    assertThat(stats()).contains("aria-label=\"Last 6 weeks: 0, 0, 0, 0, 0, 0\"");
  }

  @Test
  void keepsEarlierWeeksReachableWithoutTheCurrentOne() {
    logTheWeek();
    assertThat(text(stats())).doesNotContain("Earlier weeks");

    clock.moveTo(NEXT_THURSDAY);
    assertThat(text(section(stats(), "Earlier weeks")))
        .contains(
            "Week of Mon 14 Dec Adherence: 4 of 8 completed (50%)"
                + " Acceptance rate: No Adjustments decided Load: 1,905")
        .doesNotContain("Mon 21 Dec");
  }

  @Test
  void aWeekWithNothingLoggedShowsAnEmptyGridAndNoLoad() {
    String body = stats();
    for (String area : List.of("Upper body / impact", "Systemic", "Lower body")) {
      assertThat(row(section(body, "Where the week hit"), area))
          .containsExactly("", "", "", "", "", "", "", "0", "0");
    }
    assertThat(text(section(body, "How much you trained"))).contains("Load so far 0 ");
  }

  @Test
  void withNothingEverPlannedSaysSo() {
    clock.moveTo(Instant.parse("2026-12-07T09:30:00Z"));

    assertThat(text(stats()))
        .contains("Nothing planned yet.")
        .doesNotContain("Where the week hit", "How much you trained", "Earlier weeks");
  }

  @Test
  void theHomePageLinksToTheStats() {
    assertThat(mvc.get().uri("/").with(user("athlete"))).bodyText().contains("href=\"/stats\"");
  }

  /** Monday to Thursday: two hard boxing Sessions, an easy one and a hard gym one. */
  private void logTheWeek() {
    log("mon-boxing/2026-12-14", "9", "Sparring");
    log("tue-boxing/2026-12-15", "6", "Sparring");
    post("/sessions/tue-upper-aesthetic/2026-12-15/log", "effort", "7", "minutes", "75");
    log("thu-boxing/2026-12-17", "8", "Conditioning");
  }

  private void log(String occurrence, String effort, String sessionType) {
    post(
        "/sessions/" + occurrence + "/log",
        "effort",
        effort,
        "minutes",
        "60",
        "sessionType",
        sessionType);
  }

  private String stats() {
    var result = mvc.get().uri("/stats").with(user("athlete")).exchange();
    assertThat(result).hasStatusOk();
    try {
      return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String banner(String body) {
    return find(body, "(?s)<section class=\"decision\"[^>]*>(.*?)</section>");
  }

  /** The section headed {@code heading}; fails if absent. */
  private static String section(String body, String heading) {
    return find(body, "(?s)<h2[^>]*>" + heading + "</h2>(.*?)</section>");
  }

  /** The cells of the grid row of {@code area}, after its header. */
  private static List<String> row(String grid, String area) {
    String cells = find(grid, "(?s)<th scope=\"row\"[^>]*>" + area + "</th>(.*?)</tr>");
    return Pattern.compile("(?s)<td[^>]*>(.*?)</td>")
        .matcher(cells)
        .results()
        .map(cell -> text(cell.group(1)))
        .toList();
  }

  private static String find(String body, String regex) {
    Matcher found = Pattern.compile(regex).matcher(body);
    assertThat(found.find()).as(regex).isTrue();
    return found.group(1);
  }

  /** The visible text of {@code html}, its whitespace collapsed. */
  private static String text(String html) {
    return html.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").strip();
  }

  private DecisionForm decisionForm(String lever, String decision) {
    try {
      return DecisionForm.on(
          mvc.get()
              .uri(THU_FULL_BODY)
              .with(user("athlete"))
              .exchange()
              .getResponse()
              .getContentAsString(),
          lever,
          decision);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  private void submit(DecisionForm form) {
    var request = mvc.post().uri(form.action()).with(user("athlete")).with(csrf());
    for (String[] param : form.params()) {
      request = request.param(param[0], param[1]);
    }
    assertThat(request).hasStatus3xxRedirection();
  }

  private void post(String uri, String... params) {
    var request = mvc.post().uri(uri).with(user("athlete")).with(csrf());
    for (int i = 0; i < params.length; i += 2) {
      request = request.param(params[i], params[i + 1]);
    }
    assertThat(request).hasStatus3xxRedirection();
  }
}
