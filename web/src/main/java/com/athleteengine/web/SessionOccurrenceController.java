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
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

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
  String page(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      Model model) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    SessionOccurrence occurrence = logbook.occurrence(athlete, key);
    LocalDateTime now = LocalDateTime.now(clock);
    Optional<LoggedSession> log = logbook.loggedSession(athlete, key);
    boolean skipped = logbook.isSkipped(athlete, key);
    boolean open = log.isEmpty() && !skipped;
    var planned = occurrence.planned();

    model.addAttribute("path", Labels.path(key));
    model.addAttribute("day", Labels.day(date));
    model.addAttribute("time", planned.time().toString());
    model.addAttribute("title", Labels.title(planned));
    model.addAttribute("fixed", planned instanceof FixedSession);
    model.addAttribute("minutes", planned.duration().toMinutes());
    model.addAttribute(
        "exercises",
        planned instanceof PrescribedSession prescribed
            ? Labels.exercises(prescribed.prescription())
            : List.of());
    model.addAttribute("logged", log.map(SessionOccurrenceController::logged).orElse(null));
    model.addAttribute("skipped", skipped);
    model.addAttribute("canLog", open && !occurrence.start().isAfter(now));
    model.addAttribute("canSkip", open);
    model.addAttribute(
        "sessionTypes",
        planned instanceof FixedSession
            ? logbook.sessionTypesOf(athlete, key).stream().map(SessionType::name).toList()
            : List.of());

    Evaluation evaluation = logbook.evaluate(athlete, now);
    model.addAttribute(
        "missingLogs",
        evaluation.missingLogs().stream().map(SessionOccurrenceController::missing).toList());
    Map<Boolean, List<AdjustmentView>> adjustments =
        evaluation.adjustments().stream()
            .collect(
                Collectors.partitioningBy(
                    adjustment -> changes(adjustment, key),
                    Collectors.mapping(
                        SessionOccurrenceController::adjustment, Collectors.toList())));
    model.addAttribute("adjustmentsForThis", adjustments.get(true));
    model.addAttribute("otherAdjustments", adjustments.get(false));
    return "occurrence";
  }

  @PostMapping("/log")
  String log(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam("effort") int effort,
      @RequestParam("minutes") int minutes,
      @RequestParam("sessionType") Optional<String> sessionType) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    Optional<SessionType> type =
        sessionType
            .filter(name -> !name.isBlank())
            .map(name ->
                logbook.sessionTypesOf(athlete, key).stream()
                    .filter(t -> t.name().equals(name))
                    .findFirst()
                    .orElseThrow(
                        () -> new IllegalArgumentException("unknown Session type: " + name)));
    logbook.log(athlete, key, new SessionLog(effort, minutes, type), LocalDateTime.now(clock));
    return "redirect:" + Labels.path(key);
  }

  @PostMapping("/skip")
  String skip(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam("back") Optional<String> back) {
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    logbook.skip(athletes.soleAthlete(), key);
    return "redirect:" + back.filter(path -> BACK.matcher(path).matches()).orElse(Labels.path(key));
  }

  @ExceptionHandler(NoSuchElementException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  @ResponseBody
  String notFound(NoSuchElementException e) {
    return e.getMessage();
  }

  @ExceptionHandler(IllegalStateException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  @ResponseBody
  String conflict(IllegalStateException e) {
    return e.getMessage();
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  @ResponseBody
  String badRequest(IllegalArgumentException e) {
    return e.getMessage();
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

  record AdjustmentView(
      String lever, List<String> occurrences, String reason, List<ExerciseView> proposed) {}
}
