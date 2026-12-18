package com.athleteengine.web;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Cut;
import com.athleteengine.engine.Evaluation;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.IntensityCut;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.MissingLog;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.Prescription;
import com.athleteengine.engine.SessionExchange;
import com.athleteengine.engine.SessionLog;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.VolumeCut;
import com.athleteengine.web.Labels.ExerciseView;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * The page of one Session occurrence: log it once it has started, or mark it as skipped, and see
 * the engine's current Evaluation (the Adjustments for the next 24 h, or what to log first). The
 * Adjustments are grouped into those that change this occurrence and the others, none hidden. Every
 * visit re-evaluates; saving returns to the page, so the Adjustments show on the same screen.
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

  SessionOccurrenceController(AthleteRepository athletes, Logbook logbook, Clock clock) {
    this.athletes = athletes;
    this.logbook = logbook;
    this.clock = clock;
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
      @RequestParam("sessionType") Optional<String> sessionType) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    Optional<Integer> effortValue = effort.flatMap(SessionOccurrenceController::wholeNumber);
    Optional<Integer> minutesValue = minutes.flatMap(SessionOccurrenceController::wholeNumber);
    Optional<String> typeName = sessionType.filter(name -> !name.isBlank());
    LogForm entered =
        new LogForm(effortValue.orElse(null), minutesValue.orElse(null), typeName.orElse(null));

    if (effortValue.isEmpty()) {
      return invalid(athlete, key, entered, "Choose an effort on the CR-10 scale, from 0 to 10.");
    }
    if (minutesValue.isEmpty()) {
      return invalid(athlete, key, entered, "Enter the minutes as a whole number.");
    }
    Optional<SessionType> type =
        typeName.flatMap(name ->
            logbook.sessionTypesOf(athlete, key).stream()
                .filter(t -> t.name().equals(name))
                .findFirst());
    if (typeName.isPresent() && type.isEmpty()) {
      return invalid(athlete, key, entered, "Unknown Session type: " + typeName.get());
    }
    try {
      logbook.log(
          athlete,
          key,
          new SessionLog(effortValue.get(), minutesValue.get(), type),
          LocalDateTime.now(clock));
    } catch (IllegalArgumentException e) {
      return invalid(athlete, key, entered, e.getMessage());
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
    SessionOccurrence occurrence = logbook.occurrence(athlete, key);
    LocalDateTime now = LocalDateTime.now(clock);
    Optional<LoggedSession> log = logbook.loggedSession(athlete, key);
    boolean skipped = logbook.isSkipped(athlete, key);
    boolean open = log.isEmpty() && !skipped;
    var planned = occurrence.planned();
    ModelAndView page = new ModelAndView("occurrence", status);

    page.addObject("path", Labels.path(key));
    page.addObject("day", Labels.day(key.date()));
    page.addObject("time", planned.time().toString());
    page.addObject("title", Labels.title(planned));
    page.addObject("fixed", planned instanceof FixedSession);
    page.addObject("minutes", planned.duration().toMinutes());
    page.addObject(
        "exercises",
        planned instanceof PrescribedSession prescribed
            ? Labels.exercises(prescribed.prescription())
            : List.of());
    page.addObject("logged", log.map(SessionOccurrenceController::logged).orElse(null));
    page.addObject("skipped", skipped);
    page.addObject("canLog", open && !occurrence.start().isAfter(now));
    page.addObject("canSkip", open);
    page.addObject(
        "sessionTypes",
        planned instanceof FixedSession
            ? logbook.sessionTypesOf(athlete, key).stream().map(SessionType::name).toList()
            : List.of());
    page.addObject(
        "form",
        entered.orElseGet(() -> new LogForm(null, (int) planned.duration().toMinutes(), null)));

    Evaluation evaluation = logbook.evaluate(athlete, now);
    page.addObject(
        "missingLogs",
        evaluation.missingLogs().stream().map(SessionOccurrenceController::missing).toList());
    Map<Boolean, List<AdjustmentView>> adjustments =
        evaluation.adjustments().stream()
            .collect(
                Collectors.partitioningBy(
                    adjustment -> changes(adjustment, key),
                    Collectors.mapping(
                        SessionOccurrenceController::adjustment, Collectors.toList())));
    page.addObject("adjustmentsForThis", adjustments.get(true));
    page.addObject("otherAdjustments", adjustments.get(false));
    return page;
  }

  private static Optional<Integer> wholeNumber(String text) {
    try {
      return Optional.of(Integer.parseInt(text.strip()));
    } catch (NumberFormatException e) {
      return Optional.empty();
    }
  }

  /** E.g. "effort 8, 60 min, Boxing · Conditioning". */
  private static String logged(LoggedSession log) {
    String effort =
        log.effort().isPresent() ? "effort " + log.effort().getAsInt() : "effort not logged";
    return effort
        + ", "
        + log.minutes()
        + " min"
        + log.type().map(type -> ", " + type.displayName()).orElse("");
  }

  private static MissingLogView missing(MissingLog missing) {
    String what =
        missing.missing().stream()
            .sorted()
            .map(field ->
                switch (field) {
                  case EFFORT -> "effort";
                  case SESSION_TYPE -> "Session type";
                })
            .collect(Collectors.joining(" and "));
    return new MissingLogView(
        Labels.day(missing.sessionStart().toLocalDate()),
        missing.sessionStart().toLocalTime().toString(),
        missing.discipline().map(d -> d.name()).orElse("Unplanned session"),
        what,
        missing.unlogged().map(occurrence -> Labels.path(occurrence.key())).orElse(null));
  }

  /** Whether {@code adjustment} changes the occurrence {@code key}: its target or its partner. */
  private static boolean changes(Adjustment adjustment, OccurrenceKey key) {
    return adjustment.occurrences().stream().anyMatch(occurrence -> occurrence.key().equals(key));
  }

  private static AdjustmentView adjustment(Adjustment adjustment) {
    String lever =
        switch (adjustment) {
          case SessionExchange exchange -> "Exchange";
          case VolumeCut cut -> "Cut volume";
          case IntensityCut cut -> "Cut intensity";
        };
    return new AdjustmentView(
        lever,
        adjustment.occurrences().stream()
            .map(occurrence ->
                Labels.day(occurrence.date()) + " " + Labels.title(occurrence.planned()))
            .toList(),
        adjustment.reason(),
        adjustment instanceof Cut cut ? Labels.exercises(proposed(cut)) : List.of());
  }

  private static Prescription proposed(Cut cut) {
    return switch (cut) {
      case VolumeCut volume -> volume.adjusted();
      case IntensityCut intensity -> intensity.adjusted();
    };
  }

  /**
   * @param path the page of the occurrence nothing was logged for; null for an incomplete log
   */
  record MissingLogView(String day, String time, String discipline, String what, String path) {}

  /**
   * The values in the log form: what the Athlete entered, as far as it could be parsed, or the
   * planned minutes. A null field shows empty.
   */
  record LogForm(Integer effort, Integer minutes, String sessionType) {}

  record AdjustmentView(
      String lever, List<String> occurrences, String reason, List<ExerciseView> proposed) {}
}
