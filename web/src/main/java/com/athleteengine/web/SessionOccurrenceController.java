package com.athleteengine.web;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.AdjustmentKey;
import com.athleteengine.engine.AdjustmentRule;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Cut;
import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Evaluation;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.IntensityCut;
import com.athleteengine.engine.Lever;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.MissingLog;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.Prescription;
import com.athleteengine.engine.SessionContent;
import com.athleteengine.engine.SessionLog;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.VolumeCut;
import com.athleteengine.web.Labels.ExerciseView;
import com.athleteengine.web.UnplannedSessionController.NewSessionTypeForm;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.support.TransactionOperations;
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

  private final TransactionOperations transactions;

  SessionOccurrenceController(
      AthleteRepository athletes,
      Logbook logbook,
      Clock clock,
      TransactionOperations transactions) {
    this.transactions = transactions;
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

    Optional<String> refusal = effortAndMinutes.refusal();
    if (refusal.isPresent()) {
      return invalid(athlete, key, entered, refusal.get());
    }
    if (typeName.isPresent() && !newType.isBlank()) {
      return invalid(
          athlete, key, entered, "Choose a listed Session type or define a new one, not both.");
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
      int rating = effortAndMinutes.effort().get();
      int duration = effortAndMinutes.minutes().get();
      LocalDateTime now = LocalDateTime.now(clock);
      if (newType.isBlank()) {
        logbook.log(athlete, key, new SessionLog(rating, duration, type), now);
      } else {
        if (!(logbook.occurrence(athlete, key).planned() instanceof FixedSession fixed)) {
          return invalid(
              athlete, key, entered, "Only a Fixed session can define a new Session type here.");
        }
        SessionType proposed =
            new NewSessionTypeForm(
                    fixed.discipline().name(),
                    newType.name(),
                    newType.systemic(),
                    newType.lowerBody(),
                    newType.upperBodyImpact())
                .sessionType();
        transactions.executeWithoutResult(status -> {
          SessionType defined = athletes.defineSessionType(athlete, proposed);
          logbook.log(athlete, key, new SessionLog(rating, duration, Optional.of(defined)), now);
        });
      }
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
          HttpStatus.BAD_REQUEST, "each occurrence needs a planned Session id and a date");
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
    SessionOccurrence occurrence = logbook.occurrence(athlete, key);
    LocalDateTime now = LocalDateTime.now(clock);
    Optional<LoggedSession> log = logbook.loggedSession(athlete, key);
    boolean skipped = logbook.isSkipped(athlete, key);
    boolean open = log.isEmpty() && !skipped;
    var planned = occurrence.planned();
    boolean fixed = planned instanceof FixedSession;
    Evaluation week = logbook.evaluate(athlete, now);
    Optional<SessionContent> effective = week.effectiveContent(key);
    ModelAndView page = new ModelAndView("occurrence", status);

    page.addObject("path", Labels.path(key));
    page.addObject("day", Labels.day(key.date()));
    page.addObject("time", planned.time().toString());
    page.addObject("title", Labels.title(planned, effective));
    page.addObject("fixed", fixed);
    page.addObject("levels", List.of(Level.values()));
    page.addObject("minutes", planned.duration().toMinutes());
    List<ExerciseView> exercises = Labels.exercises(planned, effective);
    page.addObject("badge", Labels.badge(planned, effective));
    page.addObject("exercises", exercises);
    page.addObject(
        "choices", open && occurrence.start().isAfter(now) ? week.choices(key) : List.of());
    page.addObject("reduced", week.reduced().contains(key));
    if (week.acceptedCounts().containsKey(key)) {
      page.addObject("change", change(planned, effective).orElse(null));
    }
    page.addObject("adjustmentsNotShown", !fixed && week.span().startsAfter(key));
    page.addObject("logged", log.map(SessionOccurrenceController::logged).orElse(null));
    page.addObject("skipped", skipped);
    page.addObject("canLog", open && !occurrence.start().isAfter(now));
    page.addObject("canSkip", open);
    page.addObject(
        "sessionTypes",
        fixed
            ? logbook.sessionTypesOf(athlete, key).stream().map(SessionType::name).toList()
            : List.of());
    page.addObject(
        "form",
        entered.orElseGet(() ->
            new LogForm(
                null, (int) planned.duration().toMinutes(), null, NewSessionTypeForm.EMPTY)));

    page.addObject(
        "missingLogs",
        week.missingLogs().stream().map(SessionOccurrenceController::missing).toList());
    Map<Boolean, List<AdjustmentView>> adjustments =
        week.adjustments().stream()
            .collect(
                Collectors.partitioningBy(
                    proposal -> proposal.changes(key),
                    Collectors.mapping(
                        proposal -> adjustment(key, proposal, week, exercises),
                        Collectors.toList())));
    page.addObject("adjustmentsForThis", adjustments.get(true));
    page.addObject("otherAdjustments", adjustments.get(false));
    return page;
  }

  /**
   * How accepted Adjustments changed the occurrence from the Plan: it took another Session type in
   * an exchange, or its Prescription was cut; empty when unchanged.
   */
  static Optional<String> change(PlannedSession planned, Optional<SessionContent> effective) {
    if (!(planned instanceof PrescribedSession prescribed) || effective.isEmpty()) {
      return Optional.empty();
    }
    if (!effective.get().type().equals(prescribed.type())) {
      return Optional.of("Exchanged: planned as " + prescribed.type().displayName());
    }
    if (!effective.get().prescription().equals(prescribed.prescription())) {
      return Optional.of("Adjusted: an accepted Adjustment changed the planned Prescription");
    }
    return Optional.empty();
  }

  /** E.g. "effort 8, 60 min, Boxing · Conditioning". */
  static String logged(LoggedSession log) {
    String effort =
        log.effort().isPresent() ? "effort " + log.effort().getAsInt() : "effort not logged";
    return effort
        + ", "
        + log.minutes()
        + " min"
        + log.type().map(type -> ", " + type.displayName()).orElse("")
        + (log.sessionLoad().isPresent() ? " · load " + log.sessionLoad().getAsInt() : "");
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

  /**
   * The proposal as shown on the page of {@code key}, with the paths deciding it from there and the
   * fields naming it.
   */
  private static AdjustmentView adjustment(
      OccurrenceKey key, Adjustment adjustment, Evaluation week, List<ExerciseView> current) {
    String decisionPath = Labels.path(key) + "/adjustments";
    List<ExerciseView> proposed =
        adjustment instanceof Cut cut ? Labels.exercises(proposed(cut)) : List.of();
    // A cut keeps every exercise in order, so this occurrence's doses pair up by position.
    List<ComparisonView> comparison =
        adjustment.changes(key)
            ? IntStream.range(0, proposed.size())
                .mapToObj(i ->
                    new ComparisonView(
                        proposed.get(i).name(), current.get(i).dose(), proposed.get(i).dose()))
                .toList()
            : List.of();
    return new AdjustmentView(
        decisionPath + "/accept",
        decisionPath + "/reject",
        adjustment.key(),
        Labels.lever(adjustment),
        adjustment.occurrences().stream()
            .map(occurrence ->
                Labels.day(occurrence.date())
                    + " "
                    + Labels.title(occurrence.planned(), week.effectiveContent(occurrence.key())))
            .toList(),
        adjustment.reason(),
        proposed,
        comparison);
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
  record LogForm(Integer effort, Integer minutes, String sessionType, NewSessionTypeForm newType) {}

  /**
   * @param key what names the Adjustment in its decision forms
   */
  record AdjustmentView(
      String acceptPath,
      String rejectPath,
      AdjustmentKey key,
      String lever,
      List<String> occurrences,
      String reason,
      List<ExerciseView> proposed,
      List<ComparisonView> comparison) {}

  record ComparisonView(String name, String planned, String proposed) {}
}
