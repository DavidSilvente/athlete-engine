package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import com.athleteengine.engine.OccurrenceConflictException.Existing;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The core loop over the engine's ports: the Athlete logs or skips a Session occurrence, the engine
 * evaluates their week from what is stored, and the Athlete accepts or rejects what it proposes.
 * Each Evaluation passes the engine the week's decided Adjustments and stores nothing: a proposal
 * is decided by its {@link AdjustmentKey}, evaluating again, under the Athlete's lock on decisions,
 * to check the engine still makes it (ADR 0008).
 */
public final class Logbook {

  private final AthleteRepository athletes;
  private final PlanRepository plans;
  private final LoggedSessionRepository logs;
  private final SkippedSessionRepository skips;
  private final AdjustmentRepository adjustments;
  private final AdjustmentEngine engine;
  private final Optional<ManualReductionRepository> reductions;

  private static final String NO_LONGER_PROPOSED = "This Adjustment is no longer proposed";

  /** How a refusal names an Unplanned session's start, e.g. "Tue 22 Dec 18:00". */
  private static final DateTimeFormatter UNPLANNED_START =
      DateTimeFormatter.ofPattern("EEE d MMM HH:mm", Locale.ENGLISH);

  public Logbook(
      AthleteRepository athletes,
      PlanRepository plans,
      LoggedSessionRepository logs,
      SkippedSessionRepository skips,
      AdjustmentRepository adjustments,
      AdjustmentEngine engine) {
    this(athletes, plans, logs, skips, adjustments, engine, Optional.empty());
  }

  public Logbook(
      AthleteRepository athletes,
      PlanRepository plans,
      LoggedSessionRepository logs,
      SkippedSessionRepository skips,
      AdjustmentRepository adjustments,
      AdjustmentEngine engine,
      Optional<ManualReductionRepository> reductions) {
    this.reductions = requireNonNull(reductions);
    this.athletes = requireNonNull(athletes);
    this.plans = requireNonNull(plans);
    this.logs = requireNonNull(logs);
    this.skips = requireNonNull(skips);
    this.adjustments = requireNonNull(adjustments);
    this.engine = requireNonNull(engine);
  }

  /** Records that the Athlete did the occurrence {@code key}, starting at its planned time. */
  public void log(AthleteId athlete, OccurrenceKey key, SessionLog log, LocalDateTime now) {
    SessionOccurrence occurrence = occurrence(athlete, key);
    checkType(occurrence, log);
    if (occurrence.start().isAfter(now)) {
      throw new IllegalStateException(key.describe() + " has not started yet");
    }
    if (isSkipped(athlete, key)) {
      throw new IllegalStateException(cannotLog(key, Existing.SKIPPED));
    }
    if (loggedSession(athlete, key).isPresent()) {
      throw new IllegalStateException(cannotLog(key, Existing.LOGGED));
    }
    try {
      logs.save(
          athlete,
          new LoggedSession(
              occurrence.start(),
              log.minutes(),
              log.type(),
              OptionalInt.of(log.effort()),
              Optional.of(key.plannedSessionId())));
    } catch (OccurrenceConflictException e) {
      throw new IllegalStateException(cannotLog(key, e.existing()), e);
    }
  }

  /**
   * Replaces what the Athlete logged for the occurrence {@code key}, under the same rules as {@link
   * #log}. Adjustments already decided stay as they are (ADR 0005).
   *
   * @throws IllegalStateException when it is not logged
   */
  public void correct(AthleteId athlete, OccurrenceKey key, SessionLog log) {
    checkType(occurrence(athlete, key), log);
    LoggedSession logged =
        loggedSession(athlete, key).orElseThrow(() -> new IllegalStateException(notLogged(key)));
    LoggedSession corrected =
        new LoggedSession(
            logged.start(),
            log.minutes(),
            log.type(),
            OptionalInt.of(log.effort()),
            logged.plannedSessionId());
    if (!logs.correct(athlete, corrected)) {
      throw new IllegalStateException(notLogged(key));
    }
  }

  /** Why the occurrence {@code key} cannot be corrected, whichever check found it. */
  private static String notLogged(OccurrenceKey key) {
    return key.describe() + " is not logged, so it cannot be corrected";
  }

  /** Refuses a log without the Session type a Fixed session needs, or with another Discipline's. */
  private static void checkType(SessionOccurrence occurrence, SessionLog log) {
    String described = occurrence.key().describe();
    if (occurrence.planned() instanceof FixedSession && log.type().isEmpty()) {
      throw new IllegalArgumentException(described + " is a Fixed session: log its Session type");
    }
    log.type()
        .filter(type -> !type.discipline().equals(occurrence.planned().discipline()))
        .ifPresent(type -> {
          throw new IllegalArgumentException(
              type.displayName() + " is not a Session type of " + described);
        });
  }

  /**
   * Records an Unplanned session the Athlete did. Its Session type, if new, is defined first with
   * its Demand profile, and its Discipline with it when new too; named as an existing one in
   * another case, it is logged with the existing one.
   *
   * <p>The Athlete logs at most one Unplanned session per start, to the minute. When one is already
   * logged there and it is this one (same Session type, minutes and effort), this is the same
   * submission again: nothing is saved or defined.
   *
   * <p>Its Session type is defined before the log is saved, not in one unit with it: should saving
   * fail, the Session type stays defined, which is harmless.
   *
   * @throws IllegalArgumentException when its minutes or effort are invalid, its Session type
   *     clashes with one of that name with another Demand profile, or another Unplanned session is
   *     already logged starting in its minute; nothing is defined then, unless that other one
   *     landed concurrently, after the check
   * @throws IllegalStateException when it has not started yet, nothing defined then; or when the
   *     repository refused it as starting in the minute of an Unplanned session it cannot find
   */
  public void logUnplanned(AthleteId athlete, UnplannedSessionLog log, LocalDateTime now) {
    if (log.start().isAfter(now)) {
      throw new IllegalStateException(log.describe() + " has not started yet");
    }
    unplanned(log, log.type()); // refuses invalid minutes or effort before defining anything
    if (isAlreadyLogged(athlete, log)) {
      return;
    }
    SessionType defined = athletes.defineSessionType(athlete, log.type());
    try {
      logs.save(athlete, unplanned(log, defined));
    } catch (UnplannedSessionConflictException e) {
      // One landed since the check above: the same outcome as if the check had found it.
      if (!isAlreadyLogged(athlete, log)) {
        throw new IllegalStateException(alreadyLogged(log), e);
      }
    }
  }

  /**
   * Replaces the Unplanned session starting in the minute of {@code start} with {@code log}, its
   * start included, under the same rules as {@link #logUnplanned}. Adjustments already decided stay
   * as they are (ADR 0005).
   *
   * @return it as it is now
   * @throws NoSuchElementException when none starts in that minute
   */
  public LoggedSession correctUnplanned(
      AthleteId athlete, LocalDateTime start, UnplannedSessionLog log, LocalDateTime now) {
    if (log.start().isAfter(now)) {
      throw new IllegalStateException(log.describe() + " has not started yet");
    }
    unplanned(log, log.type()); // refuses invalid minutes or effort before defining anything
    unplannedSession(athlete, start);
    boolean moved = !log.minute().equals(start.truncatedTo(ChronoUnit.MINUTES));
    if (moved && startingIn(athlete, log.minute()).isPresent()) {
      throw new IllegalArgumentException(alreadyLogged(log));
    }
    LoggedSession corrected = unplanned(log, athletes.defineSessionType(athlete, log.type()));
    try {
      if (!logs.correctUnplanned(athlete, start, corrected)) {
        throw new NoSuchElementException(noUnplanned(start));
      }
      return corrected;
    } catch (UnplannedSessionConflictException e) {
      throw new IllegalArgumentException(alreadyLogged(log), e);
    }
  }

  /**
   * Deletes the Unplanned session starting in the minute of {@code start}: the Athlete did not do
   * it. Adjustments already decided stay as they are (ADR 0005).
   *
   * @return what it was when deleted
   * @throws NoSuchElementException when none starts in that minute
   */
  public LoggedSession removeUnplanned(AthleteId athlete, LocalDateTime start) {
    return logs.removeUnplanned(athlete, start)
        .orElseThrow(() -> new NoSuchElementException(noUnplanned(start)));
  }

  /**
   * The Unplanned session starting in the minute of {@code start}.
   *
   * @throws NoSuchElementException when there is none
   */
  public LoggedSession unplannedSession(AthleteId athlete, LocalDateTime start) {
    return startingIn(athlete, start.truncatedTo(ChronoUnit.MINUTES))
        .orElseThrow(() -> new NoSuchElementException(noUnplanned(start)));
  }

  private Optional<LoggedSession> startingIn(AthleteId athlete, LocalDateTime minute) {
    return unplannedSessionsBetween(athlete, minute, minute.plusMinutes(1)).stream().findFirst();
  }

  private static String noUnplanned(LocalDateTime start) {
    return "No Unplanned session starts at " + start.format(UNPLANNED_START);
  }

  /**
   * Whether {@code log} is already logged, as the Unplanned session starting in its minute: the
   * Athlete logs at most one per start, to the minute.
   *
   * @throws IllegalArgumentException when the one logged there is another Session
   */
  private boolean isAlreadyLogged(AthleteId athlete, UnplannedSessionLog log) {
    Optional<LoggedSession> existing = startingIn(athlete, log.minute());
    if (existing.isPresent() && !log.isLoggedAs(existing.get())) {
      throw new IllegalArgumentException(alreadyLogged(log));
    }
    return existing.isPresent();
  }

  /**
   * Why {@code log} cannot be logged when another Unplanned session starts in its minute, whether
   * the up-front check or the repository's conflict found it.
   */
  private static String alreadyLogged(UnplannedSessionLog log) {
    return "An Unplanned session starting at "
        + log.minute().format(UNPLANNED_START)
        + " is already logged";
  }

  /** The Logged session of {@code log}, with {@code type}; refuses invalid minutes or effort. */
  private static LoggedSession unplanned(UnplannedSessionLog log, SessionType type) {
    return new LoggedSession(
        log.start(),
        log.minutes(),
        Optional.of(type),
        OptionalInt.of(log.effort()),
        Optional.empty());
  }

  /** Records that the Athlete did not do the occurrence {@code key}, before or after its time. */
  public void skip(AthleteId athlete, OccurrenceKey key) {
    SkippedSession skip = skipOf(athlete, key);
    if (loggedSession(athlete, key).isPresent()) {
      throw new IllegalStateException(cannotSkip(key));
    }
    try {
      skips.save(athlete, skip);
    } catch (OccurrenceConflictException e) {
      throw new IllegalStateException(cannotSkip(key), e);
    }
  }

  /**
   * Records that the Athlete did not do the occurrence {@code key} after all: it ends up skipped,
   * and its log, if any, is gone. Adjustments already decided stay as they are (ADR 0005).
   */
  public void markNotDone(AthleteId athlete, OccurrenceKey key) {
    skips.saveInPlaceOfLog(athlete, skipOf(athlete, key));
  }

  /** Opens the occurrence {@code key} again when it is skipped; otherwise changes nothing. */
  public void undoSkip(AthleteId athlete, OccurrenceKey key) {
    skips.remove(athlete, skipOf(athlete, key));
  }

  /** The Skipped session of the occurrence {@code key}, which must exist in the Plan. */
  private SkippedSession skipOf(AthleteId athlete, OccurrenceKey key) {
    SessionOccurrence occurrence = occurrence(athlete, key);
    return new SkippedSession(occurrence.planned().id(), occurrence.date());
  }

  /**
   * Why the occurrence {@code key} cannot be logged when it is already {@code existing}, whether
   * the up-front check or the repository's conflict found it.
   */
  private static String cannotLog(OccurrenceKey key, Existing existing) {
    return switch (existing) {
      case SKIPPED -> key.describe() + " is skipped, so it cannot be logged";
      case LOGGED -> key.describe() + " is already logged";
    };
  }

  /**
   * Why the logged occurrence {@code key} cannot be skipped, whether the up-front check or the
   * repository's conflict found it. Skipping it again is not a conflict.
   */
  private static String cannotSkip(OccurrenceKey key) {
    return key.describe() + " is logged, so it cannot be skipped";
  }

  /**
   * The engine's Evaluation of the Athlete's week around {@code now}, given the Adjustments decided
   * on last, this and next week, accepted ones in acceptance order. Reads only.
   */
  public Evaluation evaluate(AthleteId athlete, LocalDateTime now) {
    EvaluatedSpan span = EvaluatedSpan.around(now);
    List<LoggedSession> sessions =
        logs.startedBetween(athlete, span.from().atStartOfDay(), span.to().atStartOfDay());
    Set<OccurrenceKey> logged = loggedOccurrences(sessions);
    return engine.evaluate(
        plans.history(athlete),
        sessions,
        // A log may become a skip between both reads; the one read first counts.
        skips.datedBetween(athlete, span.from(), span.to()).stream()
            .filter(skip -> !logged.contains(skip.occurrenceKey()))
            .toList(),
        adjustments.decidedTargeting(athlete, span.from(), span.to()),
        athletes.ruleSettings(athlete),
        athletes.disciplinePriority(athlete),
        now,
        reductions
            .map(repository -> repository.datedBetween(athlete, span.from(), span.to()))
            .orElse(Map.of()));
  }

  /** Recheck the rendered exercise and its dose after acquiring the write locks. */
  public void removeSet(AthleteId athlete, OccurrenceKey key, String choice, Clock clock) {
    boolean saved =
        reductions
            .orElseThrow()
            .saveIfCurrent(
                athlete,
                key,
                choice,
                () -> {
                  var occurrence = occurrence(athlete, key);
                  var now = LocalDateTime.now(clock);
                  return occurrence.start().isAfter(now)
                      && evaluate(athlete, now).choices(key).stream()
                          .anyMatch(option -> option.choice().equals(choice));
                });
    if (!saved) {
      throw new IllegalStateException("You can no longer remove a set from that exercise.");
    }
  }

  /**
   * Accepts the proposal {@code key}: it changes the Effective content of its occurrences from now
   * on, never the Plan. What is kept is the proposal as the engine makes it now.
   *
   * @throws IllegalStateException when the engine, evaluating now, does not propose it, or it is
   *     already decided
   */
  public void accept(AthleteId athlete, AdjustmentKey key, LocalDateTime now) {
    decide(athlete, now, () -> proposed(athlete, key, now).map(DecidedAdjustment::accepted));
  }

  /**
   * Rejects the proposal {@code key}, with the Athlete's optional reason: the engine never proposes
   * it again.
   *
   * @throws IllegalStateException when the engine, evaluating now, does not propose it, or it is
   *     already decided
   */
  public void reject(
      AthleteId athlete, AdjustmentKey key, Optional<String> reason, LocalDateTime now) {
    Optional<String> given = reason.map(String::strip).filter(text -> !text.isEmpty());
    decide(
        athlete,
        now,
        () ->
            proposed(athlete, key, now)
                .map(proposal -> DecidedAdjustment.rejected(proposal, given)));
  }

  /**
   * Stores {@code decision}, which the repository makes under the Athlete's lock, so that the check
   * that the engine still proposes the Adjustment and the decision's storing are one unit: a
   * decision stored meanwhile is seen, not raced (#66).
   *
   * @throws IllegalStateException when it makes none, or its Adjustment is already decided
   */
  private void decide(
      AthleteId athlete, LocalDateTime now, AdjustmentRepository.Decision decision) {
    if (!adjustments.decide(athlete, now, decision)) {
      throw new IllegalStateException(NO_LONGER_PROPOSED);
    }
  }

  /** The Adjustment {@code key} as the engine, evaluating now, proposes it, if it does. */
  private Optional<Adjustment> proposed(AthleteId athlete, AdjustmentKey key, LocalDateTime now) {
    return evaluate(athlete, now).adjustments().stream()
        .filter(proposal -> proposal.key().equals(key))
        .findFirst();
  }

  private static Set<OccurrenceKey> loggedOccurrences(List<LoggedSession> sessions) {
    return sessions.stream()
        .flatMap(log -> log.occurrenceKey().stream())
        .collect(Collectors.toSet());
  }

  /**
   * How each week went, newest first, from the week the Plan's first version applies in to the week
   * of {@code now}: see {@link WeekStats}. Empty when nothing was ever planned.
   */
  public List<WeekStats> weeklyStats(AthleteId athlete, LocalDateTime now) {
    PlanHistory history = plans.history(athlete);
    if (history.versions().isEmpty()) {
      return List.of();
    }
    LocalDate first = mondayOf(history.versions().getFirst().appliesFrom().toLocalDate());
    LocalDate end = mondayOf(now.toLocalDate()).plusWeeks(1);
    List<SessionOccurrence> occurrences = history.occurrencesBetween(first, end);
    List<LoggedSession> sessions =
        logs.startedBetween(athlete, first.atStartOfDay(), end.atStartOfDay());
    Set<OccurrenceKey> logged = loggedOccurrences(sessions);
    Set<OccurrenceKey> skipped =
        skips.datedBetween(athlete, first, end).stream()
            .map(SkippedSession::occurrenceKey)
            .collect(Collectors.toSet());
    List<DecidedAdjustment> decided = adjustments.decidedTargeting(athlete, first, end);
    EffectiveWeek effective = effective(history, occurrences, decided);
    int hardThreshold = athletes.ruleSettings(athlete).hardEffortThreshold();
    List<WeekStats> weeks = new ArrayList<>();
    for (LocalDate monday = end.minusWeeks(1);
        !monday.isBefore(first);
        monday = monday.minusWeeks(1)) {
      LocalDate week = monday;
      List<OccurrenceKey> planned =
          occurrences.stream()
              .filter(occurrence -> mondayOf(occurrence.date()).equals(week))
              .filter(occurrence ->
                  !occurrence.start().isAfter(now) || skipped.contains(occurrence.key()))
              .map(SessionOccurrence::key)
              .toList();
      weeks.add(
          new WeekStats(
              week,
              planned.size(),
              (int) planned.stream().filter(logged::contains).count(),
              count(decided, week, DecidedAdjustment.Status.ACCEPTED),
              count(decided, week, DecidedAdjustment.Status.REJECTED),
              training(
                  sessions.stream()
                      .filter(session -> mondayOf(session.start().toLocalDate()).equals(week))
                      .toList(),
                  history,
                  effective,
                  hardThreshold)));
    }
    return weeks;
  }

  /** What the Athlete trained from the start of {@code from} to {@code now}, both included. */
  public WeekTraining trainingSince(AthleteId athlete, LocalDate from, LocalDateTime now) {
    PlanHistory history = plans.history(athlete);
    LocalDate end = now.toLocalDate().plusDays(1);
    // An accepted exchange may reach from any day of the week of either end.
    LocalDate first = mondayOf(from);
    LocalDate last = mondayOf(now.toLocalDate()).plusWeeks(1);
    return training(
        logs.startedBetween(athlete, from.atStartOfDay(), end.atStartOfDay()).stream()
            .filter(log -> !log.start().isAfter(now))
            .toList(),
        history,
        effective(
            history,
            history.occurrencesBetween(first, last),
            adjustments.decidedTargeting(athlete, first, last)),
        athletes.ruleSettings(athlete).hardEffortThreshold());
  }

  /** The effective content of {@code occurrences}, to tell what each log without a type was. */
  static EffectiveWeek effective(
      PlanHistory history, List<SessionOccurrence> occurrences, List<DecidedAdjustment> decided) {
    Map<OccurrenceKey, SessionOccurrence> nonFixed =
        occurrences.stream()
            .filter(occurrence -> occurrence.planned() instanceof PrescribedSession)
            .collect(Collectors.toMap(SessionOccurrence::key, Function.identity()));
    return new EffectiveWeek(
        occurrences,
        List.of(),
        AdjustmentEngine.stillApplying(decided, nonFixed, history),
        List.of(),
        history,
        Map.of());
  }

  static WeekTraining training(
      List<LoggedSession> sessions, PlanHistory history, EffectiveWeek week, int hardThreshold) {
    List<WeekTraining.Hit> hits = new ArrayList<>();
    SortedMap<String, Integer> loadByDiscipline = new TreeMap<>();
    List<WeekTraining.Done> done = new ArrayList<>();
    for (LoggedSession session : sessions) {
      if (session.effort().isEmpty()) {
        continue;
      }
      Optional<PlannedSession> planned =
          session.plannedSessionId().flatMap(id -> history.sessionAt(id, session.start()));
      Optional<SessionType> type = AdjustmentEngine.typeOf(session, week, planned);
      Discipline discipline =
          type.map(SessionType::discipline)
              .or(() -> planned.map(PlannedSession::discipline))
              .orElseThrow();
      loadByDiscipline.merge(discipline.name(), session.sessionLoad().getAsInt(), Integer::sum);
      int effort = session.effort().getAsInt();
      Map<DemandProfile.Axis, WeekTraining.Level> loads = new EnumMap<>(DemandProfile.Axis.class);
      for (DemandProfile.Axis axis : DemandProfile.Axis.values()) {
        type.flatMap(known -> loadLevel(known, axis, effort >= hardThreshold))
            .ifPresent(level -> loads.put(axis, level));
      }
      loads.forEach((axis, level) ->
          hits.add(new WeekTraining.Hit(axis, session.start().getDayOfWeek(), effort, level)));
      done.add(
          new WeekTraining.Done(
              session.start(),
              session.minutes(),
              type.map(SessionType::displayName).orElse(discipline.name()),
              effort,
              session.occurrenceKey(),
              loads));
    }
    return new WeekTraining(hits, loadByDiscipline, done);
  }

  /** How a Session of {@code type} loaded {@code axis}, if it did: see {@link WeekTraining}. */
  private static Optional<WeekTraining.Level> loadLevel(
      SessionType type, DemandProfile.Axis axis, boolean hardEffort) {
    return switch (type.demandProfile().level(axis)) {
      case HIGH -> Optional.of(hardEffort ? WeekTraining.Level.HARD : WeekTraining.Level.MODERATE);
      case MEDIUM -> Optional.of(WeekTraining.Level.MODERATE).filter(level -> hardEffort);
      case LOW -> Optional.empty();
    };
  }

  private static int count(
      List<DecidedAdjustment> decided, LocalDate monday, DecidedAdjustment.Status status) {
    return (int)
        decided.stream()
            .filter(decision -> decision.status() == status)
            .filter(decision -> mondayOf(decision.adjustment().target().date()).equals(monday))
            .count();
  }

  private static LocalDate mondayOf(LocalDate date) {
    return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
  }

  /** The log of the occurrence {@code key}, if the Athlete logged it. */
  public Optional<LoggedSession> loggedSession(AthleteId athlete, OccurrenceKey key) {
    return logs
        .startedBetween(athlete, key.date().atStartOfDay(), key.date().plusDays(1).atStartOfDay())
        .stream()
        .filter(logged -> logged.plannedSessionId().equals(Optional.of(key.plannedSessionId())))
        .findFirst();
  }

  /**
   * The Unplanned sessions the Athlete logged starting from {@code from} (inclusive) to {@code to}
   * (exclusive), by start.
   */
  public List<LoggedSession> unplannedSessionsBetween(
      AthleteId athlete, LocalDateTime from, LocalDateTime to) {
    return logs.startedBetween(athlete, from, to).stream()
        .filter(logged -> logged.plannedSessionId().isEmpty())
        .toList();
  }

  /** Whether the Athlete marked the occurrence {@code key} as skipped. */
  public boolean isSkipped(AthleteId athlete, OccurrenceKey key) {
    return skips.datedBetween(athlete, key.date(), key.date().plusDays(1)).stream()
        .anyMatch(skipped -> skipped.plannedSessionId().equals(key.plannedSessionId()));
  }

  /**
   * The occurrence {@code key}, as the Plan version in force at its start has it.
   *
   * @throws NoSuchElementException when its Session has no occurrence on that date
   */
  public SessionOccurrence occurrence(AthleteId athlete, OccurrenceKey key) {
    return plans.history(athlete).occurrencesBetween(key.date(), key.date().plusDays(1)).stream()
        .filter(occurrence -> occurrence.key().equals(key))
        .findFirst()
        .orElseThrow(() ->
            new NoSuchElementException(
                key.plannedSessionId() + " has no occurrence on " + key.date()));
  }

  /** Every Session type the Athlete has defined, by Discipline then name. */
  public List<SessionType> sessionTypes(AthleteId athlete) {
    return athletes.sessionTypes(athlete).stream()
        .sorted(
            Comparator.comparing((SessionType type) -> type.discipline().name())
                .thenComparing(SessionType::name))
        .toList();
  }

  /** The Session types the occurrence {@code key} may be logged with: those of its Discipline. */
  public List<SessionType> sessionTypesOf(AthleteId athlete, OccurrenceKey key) {
    Discipline discipline = occurrence(athlete, key).planned().discipline();
    return athletes.sessionTypes(athlete).stream()
        .filter(type -> type.discipline().equals(discipline))
        .sorted(Comparator.comparing(SessionType::name))
        .toList();
  }
}
