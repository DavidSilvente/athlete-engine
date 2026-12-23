package com.athleteengine.web;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.UnplannedSessionLog;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * Log an Unplanned session: when it started, its minutes, effort and Session type, either one the
 * Athlete has or a new one defined here with its Demand profile (and its Discipline, when new).
 * Saving returns to this week's Plan, which lists this week's Unplanned sessions; invalid input
 * re-renders the form with a message and the values entered (400).
 */
@Controller
@RequestMapping("/sessions/unplanned")
class UnplannedSessionController {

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
            null,
            null,
            null,
            null,
            null),
        HttpStatus.OK);
  }

  /**
   * Logs the Unplanned session and returns to this week's Plan. A blank {@code sessionType} means a
   * new one, named by {@code discipline} and {@code name}, with the three demand levels.
   */
  @PostMapping
  ModelAndView log(
      @RequestParam("date") Optional<String> date,
      @RequestParam("time") Optional<String> time,
      @RequestParam("effort") Optional<String> effort,
      @RequestParam("minutes") Optional<String> minutes,
      @RequestParam("sessionType") Optional<String> sessionType,
      @RequestParam("discipline") Optional<String> discipline,
      @RequestParam("name") Optional<String> name,
      @RequestParam("systemic") Optional<String> systemic,
      @RequestParam("lowerBody") Optional<String> lowerBody,
      @RequestParam("upperBodyImpact") Optional<String> upperBodyImpact) {
    AthleteId athlete = athletes.soleAthlete();
    Optional<Integer> effortValue = effort.flatMap(Forms::wholeNumber);
    Optional<Integer> minutesValue = minutes.flatMap(Forms::wholeNumber);
    Optional<String> typeName = sessionType.filter(text -> !text.isBlank());
    UnplannedForm entered =
        new UnplannedForm(
            date.orElse(null),
            time.orElse(null),
            effortValue.orElse(null),
            minutesValue.orElse(null),
            typeName.orElse(null),
            discipline.orElse(null),
            name.orElse(null),
            systemic.orElse(null),
            lowerBody.orElse(null),
            upperBodyImpact.orElse(null));

    Optional<LocalDateTime> start = start(date, time);
    if (start.isEmpty()) {
      return invalid(athlete, entered, "Enter the date and time it started.");
    }
    if (effortValue.isEmpty()) {
      return invalid(athlete, entered, "Choose an effort on the CR-10 scale, from 0 to 10.");
    }
    if (minutesValue.isEmpty()) {
      return invalid(athlete, entered, "Enter the minutes as a whole number.");
    }
    try {
      SessionType type;
      if (typeName.isPresent()) {
        Optional<SessionType> chosen =
            logbook.sessionTypes(athlete).stream()
                .filter(defined -> defined.displayName().equals(typeName.get()))
                .findFirst();
        if (chosen.isEmpty()) {
          return invalid(athlete, entered, "Unknown Session type: " + typeName.get());
        }
        type = chosen.get();
      } else {
        Optional<DemandProfile> profile =
            level(systemic)
                .flatMap(s ->
                    level(lowerBody)
                        .flatMap(l -> level(upperBodyImpact).map(u -> new DemandProfile(s, l, u))));
        type =
            new SessionType(
                new Discipline(discipline.orElse("").strip()),
                name.orElse("").strip(),
                profile.orElseThrow(() ->
                    new IllegalArgumentException(
                        "Choose the Demand profile: low, medium or high on each axis.")));
      }
      logbook.logUnplanned(
          athlete,
          new UnplannedSessionLog(start.get(), minutesValue.get(), type, effortValue.get()),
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

  private static Optional<Level> level(Optional<String> text) {
    return text.flatMap(value ->
        Arrays.stream(Level.values()).filter(level -> level.name().equals(value)).findFirst());
  }

  private ModelAndView invalid(AthleteId athlete, UnplannedForm entered, String message) {
    return page(athlete, entered, HttpStatus.BAD_REQUEST).addObject("error", message);
  }

  private ModelAndView page(AthleteId athlete, UnplannedForm form, HttpStatus status) {
    List<SessionType> types = logbook.sessionTypes(athlete);
    ModelAndView page = new ModelAndView("unplanned", status);
    page.addObject("form", form);
    page.addObject("sessionTypes", types.stream().map(SessionType::displayName).toList());
    page.addObject(
        "disciplines",
        types.stream().map(type -> type.discipline().name()).distinct().sorted().toList());
    page.addObject("levels", List.of(Level.values()));
    return page;
  }

  /**
   * The values in the form: what the Athlete entered, as far as it could be parsed, or now as the
   * start. A null field shows empty; a null {@code sessionType} chooses a new one.
   */
  record UnplannedForm(
      String date,
      String time,
      Integer effort,
      Integer minutes,
      String sessionType,
      String discipline,
      String name,
      String systemic,
      String lowerBody,
      String upperBodyImpact) {}
}
