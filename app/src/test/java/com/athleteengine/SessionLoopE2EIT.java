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
      link(page, "Volver").click();
      page.waitForURL("**/login");
    }
  }

  @Test
  void theAthleteRemovesOneSetSkipsAnOccurrenceAndUndoesIt() {
    try (Playwright playwright = playwright();
        Browser browser = playwright.chromium().launch();
        BrowserContext phone = phone(browser)) {
      Page page = phone.newPage();
      signIn(page);
      removeOneSetOfTodaysSquat(page);
      skipAndUndo(page);
    }
  }

  @Test
  void theAthleteCorrectsALogFromTheBody() {
    try (Playwright playwright = playwright();
        Browser browser = playwright.chromium().launch();
        BrowserContext phone = phone(browser)) {
      Page page = phone.newPage();
      signIn(page);
      link(page, "Contar cómo ha ido").click();
      pick(page, "Acondicionamiento");
      pick(page, "Duro: solo palabras sueltas");
      button(page, "Guardar").click();
      assertThat(heading(page, "Te has cargado las piernas")).isVisible();

      link(page, "Volver").click();
      link(page, "Mi cuerpo").click();
      pick(page, "Jueves: tren superior");
      link(page, "Corregir Boxeo · Acondicionamiento").click();
      assertThat(heading(page, "Corregir Boxeo")).isVisible();
      screenshot(page, "correct.png");
      pick(page, "Técnica");
      pick(page, "Normal: me costaba hablar");
      button(page, "5 minutos menos").click();
      button(page, "Guardar cambios").click();

      assertThat(heading(page, "Ningún día fuerte por ahora")).isVisible();
      assertThat(
              jdbc.sql("select effort || ' ' || minutes from logged_session")
                  .query(String.class)
                  .single())
          .isEqualTo("5 55");

      pick(page, "Jueves: sin carga");
      link(page, "Corregir Boxeo · Técnica").click();
      button(page, "En realidad no lo hice").click();
      assertThat(heading(page, "Vale, sin Boxeo")).isVisible();
      assertThat(count("logged_session")).isZero();
      assertThat(count("skipped_session")).isEqualTo(1);
    }
  }

  @Test
  void theAthleteDefinesAnUnplannedSessionCorrectsItAndTakesItBack() {
    try (Playwright playwright = playwright();
        Browser browser = playwright.chromium().launch();
        BrowserContext phone = phone(browser)) {
      Page page = phone.newPage();
      signIn(page);
      link(page, "He entrenado otra cosa").click();
      pick(page, "Duro: solo palabras sueltas");
      button(page, "Es otra cosa").click();
      assertThat(heading(page, "¿Qué entreno es?")).isVisible();
      page.getByLabel("Nombre").fill("Partido");
      page.getByLabel("Deporte").fill("Pádel");
      pick(page, "Tren superior y golpes: medio");
      pick(page, "Piernas: mucho");
      pick(page, "Cuerpo entero: poco");
      screenshot(page, "new-type.png");
      button(page, "Guardar entreno").click();
      assertThat(radio(page, "Pádel · Partido")).isChecked();
      page.getByLabel("Hora de inicio").fill("08:00");
      button(page, "Guardar").click();

      assertThat(heading(page, "Te has cargado las piernas")).isVisible();
      assertThat(page.getByText("Partido · 60 min, duro")).isVisible();
      screenshot(page, "unplanned-result.png");

      link(page, "Corregir").click();
      assertThat(heading(page, "Corregir Partido")).isVisible();
      page.getByLabel("Hora de inicio").fill("07:30");
      pick(page, "Normal: me costaba hablar");
      screenshot(page, "unplanned-correct.png");
      button(page, "Guardar cambios").click();
      assertThat(page.getByText("Partido · 60 min, normal")).isVisible();
      assertThat(unplannedStart()).isEqualTo("07:30 5");

      link(page, "Corregir").click();
      button(page, "En realidad no lo hice").click();
      assertThat(heading(page, "Vale, sin Partido")).isVisible();
      assertThat(count("logged_session")).isZero();
      assertThat(page.getByRole(AriaRole.IMG, new Page.GetByRoleOptions().setName("sin carga")))
          .isVisible();
      screenshot(page, "unplanned-removed.png");

      page.reload();
      button(page, "Deshacer").click();
      assertThat(page.getByText("Partido · 60 min, normal")).isVisible();
      assertThat(unplannedStart()).isEqualTo("07:30 5");

      link(page, "Volver a Hoy").click();
      link(page, "Partido 60 min · Normal").click();
      assertThat(page.getByText("Partido · 60 min, normal")).isVisible();
    } finally {
      // Other ITs of this database expect the seeded Disciplines.
      jdbc.sql("delete from logged_session").update();
      jdbc.sql("delete from session_type where name = 'Partido'").update();
      jdbc.sql("delete from discipline where name = 'Pádel'").update();
    }
  }

  @Test
  void theRootOpensTheSpaAndHomeLeadsToEveryScreen() {
    try (Playwright playwright = playwright();
        Browser browser = playwright.chromium().launch();
        BrowserContext phone = phone(browser)) {
      Page page = phone.newPage();
      signIn(page, "/");

      link(page, "He entrenado otra cosa").click();
      pick(page, "Boxeo · Sparring");
      pick(page, "A tope");
      for (int step = 0; step < 6; step++) {
        button(page, "5 minutos más").click();
      }
      screenshot(page, "unplanned.png");
      button(page, "Guardar").click();

      assertThat(page.getByText("Sparring · 90 min, a tope")).isVisible();
      link(page, "Volver a Hoy").click();
      link(page, "Ver toda la semana").click();
      assertThat(heading(page, "Tu semana")).isVisible();
      assertThat(link(page, "Sparring 10:30 · 90 min A tope")).isVisible();
      screenshot(page, "plan.png");

      tab(page, "Mi semana").click();
      assertThat(heading(page, "Semana de tren superior")).isVisible();
      assertThat(page.getByText("1 h 30").first()).isVisible();
      screenshot(page, "stats.png");

      link(page, "Mi cuerpo").click();
      assertThat(heading(page, "El jueves, tu día fuerte")).isVisible();
      screenshot(page, "body.png");
      pick(page, "Jueves: tren superior");
      assertThat(heading(page, "Jueves, tren superior")).isVisible();
      assertThat(page.getByText("Boxeo · Sparring")).isVisible();
      assertThat(page.getByText("A tope")).isVisible();
      screenshot(page, "body-day.png");
    }
  }

  @Test
  void theAthleteEditsTheRecurringWeek() {
    try (Playwright playwright = playwright();
        Browser browser = playwright.chromium().launch();
        BrowserContext phone = phone(browser)) {
      Page page = phone.newPage();
      signIn(page);
      link(page, "Mi semana").click();
      link(page, "Ver y editar la semana").click();
      assertThat(heading(page, "Tu semana tipo")).isVisible();
      screenshot(page, "week.png");

      link(page, "Añadir entreno el miércoles").click();
      // Not "Gimnasio · Torso y pierna", which contains it.
      page.getByRole(
              AriaRole.RADIO,
              new Page.GetByRoleOptions().setName("Gimnasio · Torso").setExact(true))
          .click();
      page.getByLabel("Hora", exact()).fill("18:00");
      page.getByLabel("Duración en minutos").fill("una hora");
      button(page, "Guardar").click();
      assertThat(page.getByRole(AriaRole.ALERT))
          .hasText("Pon cuántos minutos dura, sin decimales.");
      page.getByLabel("Duración en minutos").fill("50");
      button(page, "Añadir ejercicio").click();
      page.getByLabel("Nombre del ejercicio").fill("Press militar");
      pick(page, "Tren superior");
      button(page, "Una serie más").click();
      pick(page, "% de mi máximo");
      page.getByLabel("Porcentaje de tu máximo").fill("67,5");
      screenshot(page, "week-add.png");
      tick(1);
      button(page, "Guardar").click();

      assertThat(heading(page, "Tu semana tipo")).isVisible();
      link(page, "Torso 18:00").click();
      assertThat(heading(page, "Torso")).isVisible();
      assertThat(page.getByText("4 series").first()).isVisible();
      assertThat(page.getByLabel("Porcentaje de tu máximo")).hasValue("67,5");
      page.getByLabel("Duración en minutos").fill("55");
      screenshot(page, "week-edit.png");
      tick(2);
      button(page, "Guardar cambios").click();
      assertThat(heading(page, "Tu semana tipo")).isVisible();
      assertThat(count("plan_version")).isEqualTo(3);

      link(page, "Torso 18:00").click();
      assertThat(page.getByLabel("Duración en minutos")).hasValue("55");
      tick(3);
      button(page, "Quitar este entreno de la semana").click();
      assertThat(heading(page, "Tu semana tipo")).isVisible();
      assertThat(link(page, "Torso 18:00")).hasCount(0);
    } finally {
      restoreThePlan();
    }
  }

  @Test
  void theAthleteOrdersTheDisciplines() {
    try (Playwright playwright = playwright();
        Browser browser = playwright.chromium().launch();
        BrowserContext phone = phone(browser)) {
      Page page = phone.newPage();
      signIn(page);
      link(page, "Mi semana").click();
      link(page, "Qué deporte va primero").click();
      assertThat(page.getByText("Ahora te dan igual. Ponlos en orden y guarda.")).isVisible();

      button(page, "Subir Gimnasio").click();
      assertThat(button(page, "Bajar Gimnasio")).isFocused();
      button(page, "Guardar").click();
      assertThat(page.getByText("Guardado.")).isVisible();
      screenshot(page, "priority.png");
      assertThat(ranking()).isEqualTo("Gimnasio, Boxeo");

      button(page, "Me dan igual los dos").click();
      assertThat(page.getByText("Ahora te dan igual. Ponlos en orden y guarda.")).isVisible();
      assertThat(ranking()).isEmpty();
    } finally {
      jdbc.sql("update discipline set priority_rank = null").update();
    }
  }

  /** No two Plan versions may start at the same instant. */
  private void tick(long seconds) {
    clock.moveTo(AfterThursdayBoxing.NOW.plusSeconds(seconds));
  }

  /** Back to the seeded week, which the other ITs of this database expect. */
  private void restoreThePlan() {
    jdbc.sql(
            """
            delete from plan_version
            where applies_from > (select min(applies_from) from plan_version)\
            """)
        .update();
  }

  private String ranking() {
    return jdbc.sql(
            """
            select coalesce(string_agg(name, ', ' order by priority_rank), '') from discipline
            where priority_rank is not null\
            """)
        .query(String.class)
        .single();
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
    link(page, "Luego: Torso y pierna").click();
    assertThat(heading(page, "Torso y pierna")).isVisible();
    assertThat(exercise(page, "Back squat")).containsText("4 series al 80");
    screenshot(page, "before.png");

    link(page, "Quitar una serie").click();
    pick(page, "Back squat");
    screenshot(page, "remove-set.png");
    button(page, "Quitar la serie").click();

    String reduced = "Le has quitado una serie, solo por esta vez.";
    assertThat(page.getByText(reduced)).isVisible();
    assertThat(exercise(page, "Back squat")).containsText("3 series al 80");

    page.reload();

    assertThat(page.getByText(reduced)).isVisible();
    assertThat(exercise(page, "Back squat")).containsText("3 series al 80");
  }

  private void skipAndUndo(Page page) {
    button(page, "No lo voy a hacer").click();

    assertThat(heading(page, "Vale, sin Torso y pierna")).isVisible();
    screenshot(page, "skipped.png");

    page.reload();
    link(page, "Volver a Hoy").click();
    Locator today = page.getByRole(AriaRole.LIST, new Page.GetByRoleOptions().setName("Hoy"));
    assertThat(today).containsText("No hecho");

    today.getByRole(AriaRole.LINK).filter(withText("Torso y pierna")).click();
    button(page, "Deshacer").click();

    assertThat(exercise(page, "Back squat")).containsText("3 series al 80");
    assertThat(count("skipped_session")).isZero();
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
    assertThat(page.getByText("Jueves 17 de diciembre")).isVisible();
    assertThat(heading(page, "Así llega tu cuerpo a hoy")).isVisible();
    assertThat(heading(page, "Boxeo, 9:00")).isVisible();
    screenshot(page, "home.png");

    link(page, "Contar cómo ha ido").click();

    assertThat(heading(page, "¿Qué tal Boxeo?")).isVisible();
  }

  private void logBoxing(BrowserContext phone, Page page) {
    Page stale = phone.newPage();
    stale.navigate(page.url());
    assertThat(button(stale, "Guardar")).isVisible();
    page.bringToFront();

    pick(page, "A tope");
    button(page, "5 minutos menos").click();
    button(page, "Guardar").click();

    assertThat(page.getByRole(AriaRole.ALERT)).hasText("Dime qué has hecho.");
    assertThat(page.getByText("55 min")).isVisible();
    assertThat(count("logged_session")).isZero();

    pick(page, "Acondicionamiento");
    screenshot(page, "log.png");
    button(page, "Guardar").click();

    String logged = "Acondicionamiento · 55 min, a tope";
    assertThat(page.getByText(logged)).isVisible();
    assertThat(heading(page, "Te has cargado las piernas")).isVisible();

    stale.bringToFront();
    pick(stale, "Sparring");
    pick(stale, "Suave");
    button(stale, "Guardar").click();

    assertThat(stale.getByRole(AriaRole.ALERT))
        .hasText("Esto ha cambiado mientras lo mirabas. Ya lo tienes al día.");
    assertThat(stale.getByText(logged)).isVisible();
    assertThat(count("logged_session")).isEqualTo(1);
    stale.close();
  }

  /** Boxing clashes with Full Body twice over: an exchange and less weight are proposed. */
  private void decideOnFullBody(Page page) {
    page.reload();
    assertThat(heading(page, "Vienen otra vez piernas")).isVisible();
    pick(page, "Hacerlo con menos peso");
    Locator after = page.getByRole(AriaRole.LIST, new Page.GetByRoleOptions().setName("Así queda"));
    assertThat(after).containsText("Back squat");
    screenshot(page, "choose.png");
    button(page, "Hacerlo con menos peso").click();

    assertThat(radio(page, "Hacerlo con menos peso")).hasCount(0);
    pick(page, "Dejarlo como está");
    page.getByLabel("Con tus palabras").fill("I want to squat today");
    button(page, "Dejarlo como está").click();

    assertThat(link(page, "Volver a Hoy")).isVisible();
    // The exchange and the fewer sets its rule falls back to.
    assertThat(
            jdbc.sql("select count(*) from adjustment where rejection_reason = ?")
                .param("I want to squat today")
                .query(Integer.class)
                .single())
        .isEqualTo(2);

    link(page, "Volver a Hoy").click();
    link(page, "Ver el entreno").click();
    assertThat(page.getByText("Va más suave que en tu semana, como elegiste.")).isVisible();
    assertThat(exercise(page, "Back squat")).containsText("4 series al 72");
    assertThat(page.getByRole(AriaRole.RADIO)).hasCount(0);
  }

  /** An exercise's row. */
  private static Locator exercise(Page page, String name) {
    return page.getByRole(AriaRole.LISTITEM).filter(withText(name));
  }

  /** When the only log started, and its effort. */
  private String unplannedStart() {
    return jdbc.sql("select to_char(started_at, 'HH24:MI') || ' ' || effort from logged_session")
        .query(String.class)
        .single();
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

  /** One of the three places of the app. */
  private static Locator tab(Page page, String name) {
    return page.getByRole(AriaRole.NAVIGATION, new Page.GetByRoleOptions().setName("Principal"))
        .getByText(name);
  }

  private static Page.GetByLabelOptions exact() {
    return new Page.GetByLabelOptions().setExact(true);
  }

  private static Locator button(Page page, String name) {
    return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name));
  }

  private static Locator radio(Page page, String name) {
    return page.getByRole(AriaRole.RADIO, new Page.GetByRoleOptions().setName(name));
  }

  /** The input lies over what it picks, so this is the tap of a finger. */
  private static void pick(Page page, String name) {
    radio(page, name).first().click();
  }

  private static Locator.FilterOptions withText(String text) {
    return new Locator.FilterOptions().setHasText(text);
  }

  private static void screenshot(Page page, String name) {
    page.screenshot(
        new Page.ScreenshotOptions().setPath(SCREENSHOTS.resolve(name)).setFullPage(true));
  }
}
