package com.athleteengine;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.AriaRole;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.Sql.ExecutionPhase;

/**
 * The whole Session loop in headless Chromium: the SPA served from the jar at /app/ against the
 * real API, on the seeded week, on Thursday 17 December 2026 at 10:30 in Madrid.
 */
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {"APP_USERNAME=athlete", "APP_REMEMBER_ME_KEY=${random.uuid}"})
@Import({TestcontainersConfiguration.class, AfterThursdayBoxing.class})
@Sql(scripts = "/clean-week.sql")
@Sql(scripts = "/clean-week.sql", executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
class SessionLoopE2EIT {

  // Generated here rather than by ${random.uuid}: the test has to type it.
  private static final String PASSWORD = UUID.randomUUID().toString();
  private static final Path SCREENSHOTS = Path.of("build", "e2e");

  @LocalServerPort int port;
  @Autowired JdbcClient jdbc;
  @Autowired MovableClock clock;

  @DynamicPropertySource
  static void password(DynamicPropertyRegistry registry) {
    registry.add("APP_PASSWORD", () -> PASSWORD);
  }

  @BeforeEach
  void startRightAfterThursdayBoxing() {
    clock.moveTo(AfterThursdayBoxing.NOW);
  }

  @Test
  void theAthleteSignsInLogsTodaysSessionAndDecidesTheAdjustments() {
    try (Playwright playwright = playwright();
        Browser browser = playwright.chromium().launch();
        BrowserContext phone = phone(browser)) {
      Page page = phone.newPage();
      signIn(page);
      openTodaysBoxing(page);
      logBoxing(phone, page);
      decideOnFullBody(page);

      phone.clearCookies();
      link(page, "← Home").click();
      page.waitForURL("**/login");
    }
  }

  @Test
  void theAthleteRemovesOneSetAndSkipsAnOccurrence() {
    try (Playwright playwright = playwright();
        Browser browser = playwright.chromium().launch();
        BrowserContext phone = phone(browser)) {
      Page page = phone.newPage();
      signIn(page);
      removeOneSetOfTodaysSquat(page);
      skipSaturdaysUpper(page);
    }
  }

  @Test
  void theRootOpensTheSpaAndHomeLeadsToEveryScreen() {
    try (Playwright playwright = playwright();
        Browser browser = playwright.chromium().launch();
        BrowserContext phone = phone(browser)) {
      Page page = phone.newPage();
      signIn(page, "/");

      link(page, "Log Unplanned").click();
      page.getByLabel("Minutes").fill("90");
      effort(page, "8").check();
      sessionType(page).selectOption("Boxing · Sparring");
      screenshot(page, "unplanned.png");
      button(page, "Save").click();

      assertThat(heading(page, "This week")).isVisible();
      assertThat(page.getByText("10:30 · 90 min · effort 8 · load 720")).isVisible();
      screenshot(page, "plan.png");

      link(page, "Weekly stats").click();
      assertThat(heading(page, "How much you trained")).isVisible();
      assertThat(page.getByText("720").first()).isVisible();
      screenshot(page, "stats.png");

      link(page, "← This week").click();
      link(page, "← Today").click();
      link(page, "Priority").click();
      assertThat(page.getByLabel("Boxing")).isVisible();
      screenshot(page, "priority.png");

      link(page, "← Home").click();
      page.waitForURL("**/app/");
      link(page, "Edit Plan").click();
      link(page, "Thursday 17:00 · Gym · Full Body").click();
      assertThat(heading(page, "Edit Session")).isVisible();
      page.getByLabel("Duration (minutes)").fill("an hour");
      button(page, "Save Session").click();
      assertThat(page.getByRole(AriaRole.ALERT)).hasText("Enter the minutes as a whole number.");
      assertThat(page.getByLabel("Duration (minutes)")).hasValue("an hour");
      screenshot(page, "plan-edit.png");

      link(page, "← This week").click();
      link(page, "← Today").click();
      page.getByRole(AriaRole.NAVIGATION, new Page.GetByRoleOptions().setName("Days of this week"))
          .getByRole(AriaRole.LINK)
          .last()
          .click();
      page.waitForURL("**/app/plan#2026-12-20");
      assertThat(heading(page, "Sun 20 Dec")).isInViewport();

      link(page, "Mi cuerpo").click();
      assertThat(heading(page, "El jueves, tu día fuerte")).isVisible();
      screenshot(page, "body.png");
      // The input lies over its figure, so this is the tap of a finger on the day.
      page.getByRole(AriaRole.RADIO, new Page.GetByRoleOptions().setName("Jueves: tren superior"))
          .click();
      assertThat(heading(page, "Jueves, tren superior")).isVisible();
      assertThat(page.getByText("Boxing · Sparring")).isVisible();
      assertThat(page.getByText("A tope")).isVisible();
      screenshot(page, "body-day.png");
    }
  }

  private static Playwright playwright() {
    return Playwright.create(
        new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
  }

  private BrowserContext phone(Browser browser) {
    return browser.newContext(
        new Browser.NewContextOptions()
            .setBaseURL("http://localhost:" + port)
            .setViewportSize(390, 844));
  }

  private void removeOneSetOfTodaysSquat(Page page) {
    sessionCard(page, "Gym · Full Body").click();
    // Home lists a Back squat too, so wait until the occurrence replaces it.
    assertThat(heading(page, "Gym · Full Body")).isVisible();
    Locator squat = exercise(page, "Back squat");
    assertThat(squat).containsText("4 × 80% 1RM");

    button(page, "Back squat · 4 × 80% 1RM − 1 set").click();

    String reduced = "Adjusted: You removed one set for this Session only.";
    assertThat(page.getByText(reduced)).isVisible();
    assertThat(squat).containsText("3 × 80% 1RM");

    page.reload();

    assertThat(page.getByText(reduced)).isVisible();
    assertThat(squat).containsText("3 × 80% 1RM");
  }

  private void skipSaturdaysUpper(Page page) {
    link(page, "← Home").click();
    Locator upper = sessionCard(page, "Gym · Upper");
    upper.click();

    button(page, "I won't do it").click();

    Locator skipped = page.getByText("Skipped", new Page.GetByTextOptions().setExact(true));
    assertThat(skipped).isVisible();

    page.reload();

    assertThat(skipped).isVisible();
    assertThat(button(page, "I won't do it")).hasCount(0);

    link(page, "← Home").click();

    assertThat(upper).containsText("Skipped");
  }

  private void signIn(Page page) {
    signIn(page, "/app/");
  }

  private void signIn(Page page, String address) {
    page.navigate(address);
    page.waitForURL("**/login");
    page.locator("input[name=username]").fill("athlete");
    page.locator("input[name=password]").fill(PASSWORD);
    page.locator("button[type=submit]").click();
    page.waitForURL("**/app/**");
  }

  private void openTodaysBoxing(Page page) {
    assertThat(page.getByText("Thursday 17 December")).isVisible();
    assertThat(heading(page, "Today: Gym · Full Body at 17:00")).isVisible();
    Locator today =
        page.locator("section").filter(new Locator.FilterOptions().setHas(heading(page, "Today")));
    assertThat(today.getByRole(AriaRole.LINK)).hasCount(2);
    screenshot(page, "home.png");

    today.getByRole(AriaRole.LINK).filter(withText("09:00")).click();

    assertThat(heading(page, "Boxing")).isVisible();
  }

  private void logBoxing(BrowserContext phone, Page page) {
    Page stale = phone.newPage();
    stale.navigate(page.url());
    assertThat(button(stale, "Save")).isVisible();
    page.bringToFront();

    effort(page, "7").check();
    page.getByLabel("Minutes").fill("45");
    button(page, "Save").click();

    assertThat(page.getByRole(AriaRole.ALERT))
        .hasText("thu-boxing on 2026-12-17 is a Fixed session: log its Session type");
    assertThat(effort(page, "7")).isChecked();
    assertThat(page.getByLabel("Minutes")).hasValue("45");
    assertThat(count("logged_session")).isZero();

    effort(page, "8").check();
    page.getByLabel("Minutes").fill("60");
    sessionType(page).selectOption("Conditioning");
    button(page, "Save").click();

    String logged = "Logged: effort 8, 60 min, Boxing · Conditioning · load 480";
    assertThat(page.getByText(logged)).isVisible();

    stale.bringToFront();
    effort(stale, "3").check();
    sessionType(stale).selectOption("Sparring");
    button(stale, "Save").click();

    assertThat(stale.getByRole(AriaRole.ALERT))
        .hasText("thu-boxing on 2026-12-17 is already logged");
    assertThat(stale.getByText(logged)).isVisible();
    assertThat(count("logged_session")).isEqualTo(1);
    stale.close();
  }

  private void decideOnFullBody(Page page) {
    link(page, "← Home").click();
    sessionCard(page, "Gym · Full Body").filter(withText("17:00")).click();
    assertThat(heading(page, "Exchange")).isVisible();
    assertThat(heading(page, "Cut intensity")).isVisible();
    screenshot(page, "occurrence.png");

    card(page, "Exchange").getByLabel("Why not? (optional)").fill("I want to squat today");
    button(card(page, "Exchange"), "Reject").click();

    assertThat(heading(page, "Exchange")).hasCount(0);
    assertThat(
            jdbc.sql("select count(*) from adjustment where rejection_reason = ?")
                .param("I want to squat today")
                .query(Integer.class)
                .single())
        .isEqualTo(1);

    button(card(page, "Cut intensity"), "Accept").click();

    String adjusted = "Adjusted: an accepted Adjustment changed the planned Prescription";
    assertThat(page.getByText(adjusted)).isVisible();
    assertThat(heading(page, "Cut intensity")).hasCount(0);

    page.reload();

    assertThat(page.getByText(adjusted)).isVisible();
    assertThat(exercise(page, "Back squat")).containsText("4 × 72% 1RM");
    assertThat(heading(page, "Exchange")).hasCount(0);
    assertThat(heading(page, "Cut intensity")).hasCount(0);
  }

  /** A Session under Today or Coming up; the headline and the week strip name it too. */
  private static Locator sessionCard(Page page, String title) {
    return page.locator("section").getByRole(AriaRole.LINK).filter(withText(title));
  }

  /** An exercise's row: the steps are list items too, but theirs hold buttons or lists. */
  private static Locator exercise(Page page, String name) {
    return page.getByRole(AriaRole.LISTITEM)
        .filter(withText(name))
        .filter(new Locator.FilterOptions().setHasNot(page.getByRole(AriaRole.BUTTON)));
  }

  private int count(String table) {
    return jdbc.sql("select count(*) from " + table).query(Integer.class).single();
  }

  private static Locator heading(Page page, String name) {
    return page.getByRole(
        AriaRole.HEADING, new Page.GetByRoleOptions().setName(name).setExact(true));
  }

  private static Locator link(Page page, String name) {
    return page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(name));
  }

  private static Locator button(Page page, String name) {
    return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name));
  }

  private static Locator button(Locator within, String name) {
    return within.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(name));
  }

  private static Locator sessionType(Page page) {
    return page.getByLabel("Session type", new Page.GetByLabelOptions().setExact(true));
  }

  private static Locator effort(Page page, String value) {
    return page.getByRole(
        AriaRole.RADIO, new Page.GetByRoleOptions().setName(value).setExact(true));
  }

  private static Locator card(Page page, String label) {
    return page.getByRole(AriaRole.ARTICLE)
        .filter(new Locator.FilterOptions().setHas(heading(page, label)));
  }

  private static Locator.FilterOptions withText(String text) {
    return new Locator.FilterOptions().setHasText(text);
  }

  private static void screenshot(Page page, String name) {
    page.screenshot(
        new Page.ScreenshotOptions().setPath(SCREENSHOTS.resolve(name)).setFullPage(true));
  }
}
