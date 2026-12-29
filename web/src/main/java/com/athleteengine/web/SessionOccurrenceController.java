package com.athleteengine.web;

import com.athleteengine.engine.AdjustmentKey;
import com.athleteengine.engine.AdjustmentRule;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Lever;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.web.OccurrenceViews.OccurrenceView;
import com.athleteengine.web.UnplannedSessionController.NewSessionTypeForm;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

/**
 * The page of one Session occurrence: its Effective content (for a non-fixed occurrence before last
 * week, the Plan's content, saying its Adjustments are not shown), log it once it has started, or
 * mark it as skipped, and see the engine's current Evaluation (the Adjustments for the next 24 h,
 * or what to log first), accepting or rejecting each Adjustment. The Adjustments are grouped into
 * those that change this occurrence and the others, none hidden. Every visit re-evaluates and
 * stores nothing; a decision names its Adjustment by rule, Lever and occurrences (ADR 0008). Saving
 * or deciding returns to the page, so the outcome shows on the same screen.
 */
@Controller
@RequestMapping("/sessions/{sessionId}/{date}")
class SessionOccurrenceController {

  /** Where a skip may send the Athlete back to: a page of this app, never another site. */
  private static final Pattern BACK =
      Pattern.compile("/plan|/sessions/[\\w-]+/\\d{4}-\\d{2}-\\d{2}");

  private final AthleteRepository athletes;
  private final Logbook logbook;
  private final Clock clock;
  private final OccurrenceViews views;
  private final OccurrenceLogger logger;

  SessionOccurrenceController(
      AthleteRepository athletes,
      Logbook logbook,
      Clock clock,
      OccurrenceViews views,
      OccurrenceLogger logger) {
    this.athletes = athletes;
    this.logbook = logbook;
    this.clock = clock;
    this.views = views;
    this.logger = logger;
  }

  @GetMapping
  ModelAndView page(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return occurrencePage(
        athletes.soleAthlete(),
        new OccurrenceKey(sessionId, date),
        Optional.empty(),
        HttpStatus.OK);
  }

  /**
   * Logs the occurrence and returns to its page. Invalid input re-renders the page with a message
   * and the values entered (400); a refusal because of the occurrence's state re-renders it in its
   * current state with a notice (409).
   */
  @PostMapping("/log")
  ModelAndView log(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam("effort") Optional<String> effort,
      @RequestParam("minutes") Optional<String> minutes,
      @RequestParam("sessionType") Optional<String> sessionType,
      @ModelAttribute NewSessionTypeForm fields) {
    NewSessionTypeForm newType =
        new NewSessionTypeForm(
            null, fields.name(), fields.systemic(), fields.lowerBody(), fields.upperBodyImpact());
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    Forms.EffortAndMinutes effortAndMinutes = Forms.EffortAndMinutes.parse(effort, minutes);
    Optional<String> typeName = sessionType.filter(name -> !name.isBlank());
    LogForm entered =
        new LogForm(
            effortAndMinutes.effort().orElse(null),
            effortAndMinutes.minutes().orElse(null),
            typeName.orElse(null),
            newType);

    try {
      logger.log(
          athlete, key, effortAndMinutes.effort(), effortAndMinutes.minutes(), typeName, newType);
    } catch (IllegalArgumentException e) {
      return invalid(athlete, key, entered, e.getMessage());
    } catch (IllegalStateException e) {
      return conflict(athlete, key, e.getMessage());
    }
    return new ModelAndView("redirect:" + Labels.path(key));
  }

  @PostMapping("/remove-set")
  ModelAndView removeSet(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam("exercise") String exercise) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    try {
      logbook.removeSet(athlete, key, exercise, clock);
    } catch (IllegalStateException e) {
      return conflict(athlete, key, e.getMessage());
    }
    return new ModelAndView("redirect:" + Labels.path(key));
  }

  /**
   * Skips the occurrence and returns to {@code back}, or to its page. A refusal because of the
   * occurrence's state re-renders its page in its current state with a notice (409).
   */
  @PostMapping("/skip")
  ModelAndView skip(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam("back") Optional<String> back) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    try {
      logbook.skip(athlete, key);
    } catch (IllegalStateException e) {
      return conflict(athlete, key, e.getMessage());
    }
    return new ModelAndView(
        "redirect:" + back.filter(path -> BACK.matcher(path).matches()).orElse(Labels.path(key)));
  }

  /**
   * Accepts the proposal named by its rule, Lever and occurrences, and returns to the page. When
   * the engine no longer proposes it, re-renders the page in its current state with a notice (409).
   */
  @PostMapping("/adjustments/accept")
  ModelAndView accept(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam("rule") AdjustmentRule rule,
      @RequestParam("lever") Lever lever,
      @RequestParam("occurrenceSession") List<String> occurrenceSessions,
      @RequestParam("occurrenceDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          List<LocalDate> occurrenceDates) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    AdjustmentKey adjustment = adjustmentKey(rule, lever, occurrenceSessions, occurrenceDates);
    try {
      logbook.accept(athlete, adjustment, LocalDateTime.now(clock));
    } catch (IllegalStateException e) {
      return conflict(athlete, key, e.getMessage());
    }
    return new ModelAndView("redirect:" + Labels.path(key));
  }

  /**
   * Rejects the proposal named by its rule, Lever and occurrences, with the Athlete's optional
   * {@code reason}, and returns to the page. When the engine no longer proposes it, re-renders the
   * page in its current state with a notice (409).
   */
  @PostMapping("/adjustments/reject")
  ModelAndView reject(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam("rule") AdjustmentRule rule,
      @RequestParam("lever") Lever lever,
      @RequestParam("occurrenceSession") List<String> occurrenceSessions,
      @RequestParam("occurrenceDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          List<LocalDate> occurrenceDates,
      @RequestParam("reason") Optional<String> reason) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    AdjustmentKey adjustment = adjustmentKey(rule, lever, occurrenceSessions, occurrenceDates);
    try {
      logbook.reject(athlete, adjustment, reason, LocalDateTime.now(clock));
    } catch (IllegalStateException e) {
      return conflict(athlete, key, e.getMessage());
    }
    return new ModelAndView("redirect:" + Labels.path(key));
  }

  /**
   * The Adjustment a decision form names: each occurrence is a planned Session id and the date at
   * the same position.
   *
   * @throws ResponseStatusException (400) when the ids and dates do not pair up
   */
  private static AdjustmentKey adjustmentKey(
      AdjustmentRule rule, Lever lever, List<String> sessions, List<LocalDate> dates) {
    if (sessions.size() != dates.size()) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, OccurrenceViews.UNPAIRED_OCCURRENCE);
    }
    return new AdjustmentKey(
        rule,
        lever,
        IntStream.range(0, sessions.size())
            .mapToObj(i -> new OccurrenceKey(sessions.get(i), dates.get(i)))
            .toList());
  }

  @ExceptionHandler(NoSuchElementException.class)
  ModelAndView notFound(NoSuchElementException e) {
    return new ModelAndView("not-found", Map.of("message", e.getMessage()), HttpStatus.NOT_FOUND);
  }

  private ModelAndView invalid(
      AthleteId athlete, OccurrenceKey key, LogForm entered, String message) {
    return occurrencePage(athlete, key, Optional.of(entered), HttpStatus.BAD_REQUEST)
        .addObject("error", message);
  }

  private ModelAndView conflict(AthleteId athlete, OccurrenceKey key, String message) {
    return occurrencePage(athlete, key, Optional.empty(), HttpStatus.CONFLICT)
        .addObject("notice", message);
  }

  /**
   * The page of the occurrence {@code key} in its current state, re-evaluated now. The log form
   * shows {@code entered}, or the planned minutes when nothing was entered.
   */
  private ModelAndView occurrencePage(
      AthleteId athlete, OccurrenceKey key, Optional<LogForm> entered, HttpStatus status) {
    OccurrenceView view = views.view(athlete, key);
    ModelAndView page = new ModelAndView("occurrence", status);

    page.addObject("path", Labels.path(key));
    page.addObject("day", view.day());
    page.addObject("time", view.time());
    page.addObject("title", view.title());
    page.addObject("fixed", view.fixed());
    page.addObject("levels", List.of(Level.values()));
    page.addObject("minutes", view.minutes());
    page.addObject("badge", view.badge());
    page.addObject("exercises", view.exercises());
    page.addObject("choices", view.choices());
    page.addObject("reduced", view.reduced());
    page.addObject("change", view.change());
    page.addObject("adjustmentsNotShown", view.adjustmentsNotShown());
    page.addObject("logged", view.logged());
    page.addObject("skipped", view.skipped());
    page.addObject("canLog", view.canLog());
    page.addObject("canSkip", view.canSkip());
    page.addObject("sessionTypes", view.sessionTypes());
    page.addObject(
        "form",
        entered.orElseGet(
            () -> new LogForm(null, (int) view.minutes(), null, NewSessionTypeForm.EMPTY)));
    page.addObject("missingLogs", view.missingLogs());
    page.addObject("adjustmentsForThis", view.adjustmentsForThis());
    page.addObject("otherAdjustments", view.otherAdjustments());
    return page;
  }

  /**
   * The values in the log form: what the Athlete entered, as far as it could be parsed, or the
   * planned minutes. A null field shows empty.
   */
  record LogForm(Integer effort, Integer minutes, String sessionType, NewSessionTypeForm newType) {}
}
