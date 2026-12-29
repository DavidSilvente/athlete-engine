package com.athleteengine.web;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.UnplannedSessionLog;
import java.net.URLEncoder;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * Log an Unplanned session: when it started, its minutes, effort and Session type, either one the
 * Athlete has or a new one defined here with its Demand profile (and its Discipline, when new), not
 * both. Saving returns to this week's Plan, which lists this week's Unplanned sessions; invalid
 * input re-renders the form with a message and the values entered (400).
 */
@Controller
@RequestMapping("/sessions/unplanned")
public class UnplannedSessionController {

  private final AthleteRepository athletes;
  private final Logbook logbook;
  private final Clock clock;

  UnplannedSessionController(AthleteRepository athletes, Logbook logbook, Clock clock) {
    this.athletes = athletes;
    this.logbook = logbook;
    this.clock = clock;
  }

  /** The empty form, starting now. */
  @GetMapping
  ModelAndView page() {
    LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
    return page(
        athletes.soleAthlete(),
        new UnplannedForm(
            now.toLocalDate().toString(),
            now.toLocalTime().toString(),
            null,
            null,
            null,
            NewSessionTypeForm.EMPTY),
        HttpStatus.OK);
  }

  /**
   * Logs the Unplanned session and returns to this week's Plan. A blank {@code sessionType} means a
   * new one, defined by {@code newType}. Submitting the same one again, as by a double tap, returns
   * to the Plan too, without logging it twice.
   */
  @PostMapping
  ModelAndView log(
      @RequestParam("date") Optional<String> date,
      @RequestParam("time") Optional<String> time,
      @RequestParam("effort") Optional<String> effort,
      @RequestParam("minutes") Optional<String> minutes,
      @RequestParam("sessionType") Optional<String> sessionType,
      @ModelAttribute NewSessionTypeForm newType) {
    AthleteId athlete = athletes.soleAthlete();
    Forms.EffortAndMinutes effortAndMinutes = Forms.EffortAndMinutes.parse(effort, minutes);
    Optional<String> typeName = sessionType.filter(text -> !text.isBlank());
    UnplannedForm entered =
        new UnplannedForm(
            date.orElse(null),
            time.orElse(null),
            effortAndMinutes.effort().orElse(null),
            effortAndMinutes.minutes().orElse(null),
            typeName.orElse(null),
            newType);

    Optional<LocalDateTime> start = start(date, time);
    if (start.isEmpty()) {
      return invalid(athlete, entered, "Enter the date and time it started.");
    }
    Optional<String> refusal = effortAndMinutes.refusal();
    if (refusal.isPresent()) {
      return invalid(athlete, entered, refusal.get());
    }
    if (typeName.isPresent() && !newType.isBlank()) {
      return invalid(
          athlete, entered, "Choose a listed Session type or define a new one, not both.");
    }
    try {
      SessionType type;
      if (typeName.isPresent()) {
        Optional<SessionType> chosen =
            logbook.sessionTypes(athlete).stream()
                .filter(defined -> SessionTypeOption.valueFor(defined).equals(typeName.get()))
                .findFirst();
        if (chosen.isEmpty()) {
          return invalid(athlete, entered, "Unknown Session type: " + typeName.get());
        }
        type = chosen.get();
      } else {
        type = newType.sessionType();
      }
      logbook.logUnplanned(
          athlete,
          new UnplannedSessionLog(
              start.get(), effortAndMinutes.minutes().get(), type, effortAndMinutes.effort().get()),
          LocalDateTime.now(clock));
    } catch (IllegalArgumentException | IllegalStateException e) {
      return invalid(athlete, entered, e.getMessage());
    }
    return new ModelAndView("redirect:/plan");
  }

  private static Optional<LocalDateTime> start(Optional<String> date, Optional<String> time) {
    try {
      return Optional.of(
          LocalDate.parse(date.orElse("").strip())
              .atTime(LocalTime.parse(time.orElse("").strip())));
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }

  private ModelAndView invalid(AthleteId athlete, UnplannedForm entered, String message) {
    return page(athlete, entered, HttpStatus.BAD_REQUEST).addObject("error", message);
  }

  private ModelAndView page(AthleteId athlete, UnplannedForm form, HttpStatus status) {
    List<SessionType> types = logbook.sessionTypes(athlete);
    ModelAndView page = new ModelAndView("unplanned", status);
    page.addObject("form", form);
    page.addObject("sessionTypes", types.stream().map(SessionTypeOption::of).toList());
    page.addObject(
        "disciplines",
        types.stream().map(type -> type.discipline().name()).distinct().sorted().toList());
    page.addObject("levels", List.of(Level.values()));
    return page;
  }

  /**
   * A listed Session type: the {@code value} the form submits, which names its Discipline and name
   * unambiguously however they are spelled, and the {@code label} shown, its display name.
   */
  record SessionTypeOption(String value, String label) {

    static SessionTypeOption of(SessionType type) {
      return new SessionTypeOption(valueFor(type), type.displayName());
    }

    /**
     * Its Discipline and name, each URL-encoded, joined by ":", which URL encoding never leaves
     * bare: e.g. "Boxing:Sparring".
     */
    static String valueFor(SessionType type) {
      return URLEncoder.encode(type.discipline().name(), UTF_8)
          + ":"
          + URLEncoder.encode(type.name(), UTF_8);
    }
  }

  /**
   * The values in the form: what the Athlete entered, as far as it could be parsed, or now as the
   * start. A null field shows empty; {@code sessionType} is the chosen {@link SessionTypeOption}'s
   * value, or null for a new one, {@code newType}.
   */
  record UnplannedForm(
      String date,
      String time,
      Integer effort,
      Integer minutes,
      String sessionType,
      NewSessionTypeForm newType) {}

  /**
   * The new Session type as entered: its Discipline, name and the level of each demand axis, by
   * {@link Level} name. A null field shows empty.
   */
  public record NewSessionTypeForm(
      String discipline, String name, String systemic, String lowerBody, String upperBodyImpact) {

    static final NewSessionTypeForm EMPTY = new NewSessionTypeForm(null, null, null, null, null);

    /**
     * The Session type it defines.
     *
     * @throws IllegalArgumentException with the message for the Athlete, when it does not define
     *     one
     */
    SessionType sessionType() {
      return new SessionType(new Discipline(stripped(discipline)), stripped(name), demandProfile());
    }

    /** Whether none of its fields was filled in. */
    public boolean isBlank() {
      return Stream.of(discipline, name, systemic, lowerBody, upperBodyImpact)
          .allMatch(field -> field == null || field.isBlank());
    }

    private DemandProfile demandProfile() {
      Optional<Level> systemicLevel = level(systemic);
      Optional<Level> lowerBodyLevel = level(lowerBody);
      Optional<Level> upperBodyImpactLevel = level(upperBodyImpact);
      if (systemicLevel.isEmpty() || lowerBodyLevel.isEmpty() || upperBodyImpactLevel.isEmpty()) {
        throw new IllegalArgumentException(
            "Choose the Demand profile: low, medium or high on each axis.");
      }
      return new DemandProfile(
          systemicLevel.get(), lowerBodyLevel.get(), upperBodyImpactLevel.get());
    }

    private static String stripped(String text) {
      return text == null ? "" : text.strip();
    }

    private static Optional<Level> level(String text) {
      return Arrays.stream(Level.values()).filter(level -> level.name().equals(text)).findFirst();
    }
  }
}
