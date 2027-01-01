package com.athleteengine.web;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile.Level;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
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
class UnplannedSessionController {

  private final AthleteRepository athletes;
  private final UnplannedLogger unplanned;

  UnplannedSessionController(AthleteRepository athletes, UnplannedLogger unplanned) {
    this.athletes = athletes;
    this.unplanned = unplanned;
  }

  /** The empty form, starting now. */
  @GetMapping
  ModelAndView page() {
    LocalDateTime now = unplanned.now();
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

    try {
      unplanned.log(
          athlete,
          date,
          time,
          effortAndMinutes.effort(),
          effortAndMinutes.minutes(),
          typeName,
          newType);
    } catch (IllegalArgumentException | IllegalStateException e) {
      return invalid(athlete, entered, e.getMessage());
    }
    return new ModelAndView("redirect:/plan");
  }

  private ModelAndView invalid(AthleteId athlete, UnplannedForm entered, String message) {
    return page(athlete, entered, HttpStatus.BAD_REQUEST).addObject("error", message);
  }

  private ModelAndView page(AthleteId athlete, UnplannedForm form, HttpStatus status) {
    ModelAndView page = new ModelAndView("unplanned", status);
    page.addObject("form", form);
    page.addObject("sessionTypes", unplanned.sessionTypes(athlete));
    page.addObject("disciplines", unplanned.disciplines(athlete));
    page.addObject("levels", List.of(Level.values()));
    return page;
  }

  /**
   * The values in the form: what the Athlete entered, as far as it could be parsed, or now as the
   * start. A null field shows empty; {@code sessionType} is the chosen {@link
   * UnplannedLogger.SessionTypeOption}'s value, or null for a new one, {@code newType}.
   */
  record UnplannedForm(
      String date,
      String time,
      Integer effort,
      Integer minutes,
      String sessionType,
      NewSessionTypeForm newType) {}
}
