package com.athleteengine.api;

import com.athleteengine.engine.Accumulation;
import com.athleteengine.engine.AdjustmentKey;
import com.athleteengine.engine.AdjustmentRule;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Lever;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.ManualReduction;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.web.AccumulationEvidence;
import com.athleteengine.web.Labels;
import com.athleteengine.web.Labels.ExerciseView;
import com.athleteengine.web.NewSessionTypeForm;
import com.athleteengine.web.OccurrenceLogger;
import com.athleteengine.web.OccurrenceViews;
import com.athleteengine.web.OccurrenceViews.AdjustmentView;
import com.athleteengine.web.OccurrenceViews.ComparisonView;
import com.athleteengine.web.OccurrenceViews.DemandView;
import com.athleteengine.web.OccurrenceViews.ExerciseFact;
import com.athleteengine.web.OccurrenceViews.LogView;
import com.athleteengine.web.OccurrenceViews.MissingLogView;
import com.athleteengine.web.OccurrenceViews.OccurrenceView;
import com.athleteengine.web.OccurrenceViews.SessionRef;
import com.athleteengine.web.OccurrenceViews.TypeView;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * One Session occurrence and the writes on it (docs/api/session-loop.md), under the same rules as
 * its page. Every write answers with the occurrence in its new state; {@link ApiProblems} turns a
 * refusal into a Problem.
 */
@RestController
@RequestMapping("/api/sessions/{sessionId}/{date}")
class OccurrenceApiController {

  private final AthleteRepository athletes;
  private final Logbook logbook;
  private final Clock clock;
  private final OccurrenceViews views;
  private final OccurrenceLogger logger;
  private final AccumulationEvidence accumulation;

  OccurrenceApiController(
      AthleteRepository athletes,
      Logbook logbook,
      Clock clock,
      OccurrenceViews views,
      OccurrenceLogger logger,
      AccumulationEvidence accumulation) {
    this.athletes = athletes;
    this.logbook = logbook;
    this.clock = clock;
    this.views = views;
    this.logger = logger;
    this.accumulation = accumulation;
  }

  @GetMapping
  OccurrenceBody occurrence(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return body(athletes.soleAthlete(), new OccurrenceKey(sessionId, date));
  }

  @PostMapping("/log")
  OccurrenceBody log(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestBody LogRequest request) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = existing(athlete, sessionId, date);
    logger.log(
        athlete,
        key,
        Optional.ofNullable(request.effort()),
        Optional.ofNullable(request.minutes()),
        request.listedType(),
        request.newType());
    return body(athlete, key);
  }

  @PostMapping("/correct")
  OccurrenceBody correct(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestBody LogRequest request) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = existing(athlete, sessionId, date);
    logger.correct(
        athlete,
        key,
        Optional.ofNullable(request.effort()),
        Optional.ofNullable(request.minutes()),
        request.listedType(),
        request.newType());
    return body(athlete, key);
  }

  @PostMapping("/not-done")
  OccurrenceBody notDone(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    logbook.markNotDone(athlete, key);
    return body(athlete, key);
  }

  @PostMapping("/undo-skip")
  OccurrenceBody undoSkip(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    logbook.undoSkip(athlete, key);
    return body(athlete, key);
  }

  @PostMapping("/skip")
  OccurrenceBody skip(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    logbook.skip(athlete, key);
    return body(athlete, key);
  }

  @PostMapping("/remove-set")
  OccurrenceBody removeSet(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestBody RemoveSetRequest request) {
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = existing(athlete, sessionId, date);
    String exercise = request.exercise();
    if (exercise == null || exercise.isBlank()) {
      throw new IllegalArgumentException("Choose one exercise for this Session only.");
    }
    logbook.removeSet(athlete, key, exercise, clock);
    return body(athlete, key);
  }

  @PostMapping("/adjustments/accept")
  OccurrenceBody accept(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestBody DecisionRequest request) {
    AdjustmentKey adjustment = adjustmentKey(request.key());
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = existing(athlete, sessionId, date);
    logbook.accept(athlete, adjustment, LocalDateTime.now(clock));
    return body(athlete, key);
  }

  @PostMapping("/adjustments/reject")
  OccurrenceBody reject(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestBody DecisionRequest request) {
    AdjustmentKey adjustment = adjustmentKey(request.key());
    AthleteId athlete = athletes.soleAthlete();
    OccurrenceKey key = existing(athlete, sessionId, date);
    logbook.reject(
        athlete, adjustment, Optional.ofNullable(request.reason()), LocalDateTime.now(clock));
    return body(athlete, key);
  }

  /** The key of the path, refused as not found before anything else is checked or stored. */
  private OccurrenceKey existing(AthleteId athlete, String sessionId, LocalDate date) {
    OccurrenceKey key = new OccurrenceKey(sessionId, date);
    logbook.occurrence(athlete, key);
    return key;
  }

  private static AdjustmentKey adjustmentKey(@Nullable KeyBody key) {
    if (key == null || key.rule() == null || key.lever() == null) {
      throw new IllegalArgumentException(ApiProblems.UNREADABLE);
    }
    List<OccurrenceRef> occurrences = Objects.requireNonNullElse(key.occurrences(), List.of());
    return new AdjustmentKey(
        key.rule(),
        key.lever(),
        occurrences.stream().map(OccurrenceApiController::occurrenceKey).toList());
  }

  private static OccurrenceKey occurrenceKey(@Nullable OccurrenceRef occurrence) {
    if (occurrence == null || occurrence.sessionId() == null || occurrence.date() == null) {
      throw new IllegalArgumentException(OccurrenceViews.UNPAIRED_OCCURRENCE);
    }
    return new OccurrenceKey(occurrence.sessionId(), occurrence.date());
  }

  private OccurrenceBody body(AthleteId athlete, OccurrenceKey key) {
    OccurrenceView view = views.view(athlete, key);
    return new OccurrenceBody(
        key.plannedSessionId(),
        key.date(),
        view.day(),
        view.time(),
        view.minutes(),
        view.title(),
        view.badge(),
        view.fixed(),
        view.exercises(),
        view.logged() != null ? "logged" : view.skipped() ? "skipped" : "open",
        view.logged(),
        view.canLog(),
        view.canSkip(),
        view.change(),
        view.reduced(),
        view.adjustmentsNotShown(),
        view.sessionTypes(),
        view.facts().demand(),
        view.facts().types(),
        view.facts().log(),
        view.facts().prescription(),
        view.facts().exchangedFrom(),
        view.facts().eased(),
        view.choices().stream().map(choice -> choice(view, choice)).toList(),
        // Only while the occurrence is open and has not started.
        view.canSkip() && !view.canLog()
            ? accumulation.before(key).stream().map(OccurrenceApiController::signal).toList()
            : List.of(),
        view.missingLogs().stream().map(OccurrenceApiController::missing).toList(),
        new AdjustmentsBody(
            view.adjustmentsForThis().stream().map(OccurrenceApiController::adjustment).toList(),
            view.otherAdjustments().stream().map(OccurrenceApiController::adjustment).toList()));
  }

  private static ChoiceBody choice(OccurrenceView view, ManualReduction choice) {
    ExerciseView exercise = view.exercises().get(choice.index());
    return new ChoiceBody(
        choice.choice(),
        exercise.name(),
        exercise.dose(),
        view.facts().prescription().get(choice.index()).sets());
  }

  private static SignalBody signal(Accumulation signal) {
    return new SignalBody(
        signal.axis().name(),
        Labels.axis(signal.axis()),
        signal.recent(),
        signal.previous(),
        signal.sustained());
  }

  private static MissingLogBody missing(MissingLogView missing) {
    OccurrenceKey key = missing.key();
    return new MissingLogBody(
        missing.day(),
        missing.time(),
        missing.discipline(),
        missing.what(),
        key == null ? null : key.plannedSessionId(),
        key == null ? null : key.date());
  }

  private static AdjustmentBody adjustment(AdjustmentView view) {
    return new AdjustmentBody(
        new KeyBody(
            view.key().rule(),
            view.key().lever(),
            view.key().occurrences().stream()
                .map(key -> new OccurrenceRef(key.plannedSessionId(), key.date()))
                .toList()),
        view.lever(),
        view.occurrences(),
        view.reason(),
        view.proposed(),
        view.comparison(),
        view.sessions(),
        view.from(),
        view.to());
  }

  record LogRequest(
      @Nullable Integer effort,
      @Nullable Integer minutes,
      @Nullable String sessionType,
      @Nullable NewSessionType newSessionType) {

    Optional<String> listedType() {
      return Optional.ofNullable(sessionType).filter(name -> !name.isBlank());
    }

    NewSessionTypeForm newType() {
      NewSessionType type = newSessionType;
      return type == null
          ? new NewSessionTypeForm(null, null, null, null, null)
          : new NewSessionTypeForm(
              null, type.name(), type.systemic(), type.lowerBody(), type.upperBodyImpact());
    }
  }

  record NewSessionType(
      @Nullable String name,
      @Nullable String systemic,
      @Nullable String lowerBody,
      @Nullable String upperBodyImpact) {}

  record RemoveSetRequest(@Nullable String exercise) {}

  record DecisionRequest(@Nullable KeyBody key, @Nullable String reason) {}

  record KeyBody(
      @Nullable AdjustmentRule rule,
      @Nullable Lever lever,
      @Nullable List<OccurrenceRef> occurrences) {}

  record OccurrenceRef(@Nullable String sessionId, @Nullable LocalDate date) {}

  record OccurrenceBody(
      String sessionId,
      LocalDate date,
      String day,
      String time,
      long minutes,
      String title,
      String badge,
      boolean fixed,
      List<ExerciseView> exercises,
      String status,
      @Nullable String logged,
      boolean canLog,
      boolean canSkip,
      @Nullable String change,
      boolean reduced,
      boolean adjustmentsNotShown,
      List<String> sessionTypes,
      @Nullable DemandView demand,
      List<TypeView> types,
      @Nullable LogView log,
      List<ExerciseFact> prescription,
      @Nullable String exchangedFrom,
      boolean eased,
      List<ChoiceBody> removeSetChoices,
      List<SignalBody> accumulation,
      List<MissingLogBody> missingLogs,
      AdjustmentsBody adjustments) {}

  record ChoiceBody(String exercise, String name, String dose, int sets) {}

  record SignalBody(String axis, String label, int recent, int previous, boolean sustained) {}

  record MissingLogBody(
      String day,
      String time,
      String discipline,
      String what,
      @Nullable String sessionId,
      @Nullable LocalDate date) {}

  record AdjustmentsBody(List<AdjustmentBody> forThis, List<AdjustmentBody> other) {}

  record AdjustmentBody(
      KeyBody key,
      String label,
      List<String> occurrences,
      String reason,
      List<ExerciseView> proposed,
      List<ComparisonView> comparison,
      List<SessionRef> sessions,
      List<ExerciseFact> from,
      List<ExerciseFact> to) {}
}
