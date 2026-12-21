package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import com.athleteengine.engine.OccurrenceConflictException.Existing;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The core loop over the engine's ports: the Athlete logs or skips a Session occurrence, and the
 * engine evaluates their week from what is stored. No Adjustment is decided yet, so none is passed
 * to the engine.
 */
public final class Logbook {

  private final AthleteRepository athletes;
  private final PlanRepository plans;
  private final LoggedSessionRepository logs;
  private final SkippedSessionRepository skips;
  private final AdjustmentEngine engine;

  public Logbook(
      AthleteRepository athletes,
      PlanRepository plans,
      LoggedSessionRepository logs,
      SkippedSessionRepository skips,
      AdjustmentEngine engine) {
    this.athletes = requireNonNull(athletes);
    this.plans = requireNonNull(plans);
    this.logs = requireNonNull(logs);
    this.skips = requireNonNull(skips);
    this.engine = requireNonNull(engine);
  }

  /** Records that the Athlete did the occurrence {@code key}, starting at its planned time. */
  public void log(AthleteId athlete, OccurrenceKey key, SessionLog log, LocalDateTime now) {
    SessionOccurrence occurrence = occurrence(athlete, key);
    if (occurrence.planned() instanceof FixedSession && log.type().isEmpty()) {
      throw new IllegalArgumentException(
          key.describe() + " is a Fixed session: log its Session type");
    }
    log.type()
        .filter(type -> !type.discipline().equals(occurrence.planned().discipline()))
        .ifPresent(type -> {
          throw new IllegalArgumentException(
              type.displayName() + " is not a Session type of " + key.describe());
        });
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

  /** Records that the Athlete did not do the occurrence {@code key}, before or after its time. */
  public void skip(AthleteId athlete, OccurrenceKey key) {
    SessionOccurrence occurrence = occurrence(athlete, key);
    if (loggedSession(athlete, key).isPresent()) {
      throw new IllegalStateException(cannotSkip(key));
    }
    try {
      skips.save(athlete, new SkippedSession(occurrence.planned().id(), occurrence.date()));
    } catch (OccurrenceConflictException e) {
      throw new IllegalStateException(cannotSkip(key), e);
    }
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

  /** The engine's Evaluation of the Athlete's week around {@code now}. */
  public Evaluation evaluate(AthleteId athlete, LocalDateTime now) {
    LocalDate monday = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    LocalDate from = monday.minusWeeks(1);
    LocalDate to = monday.plusWeeks(2);
    return engine.evaluate(
        plans.history(athlete),
        logs.startedBetween(athlete, from.atStartOfDay(), to.atStartOfDay()),
        skips.datedBetween(athlete, from, to),
        List.of(),
        athletes.ruleSettings(athlete),
        athletes.disciplinePriority(athlete),
        now);
  }

  /** The log of the occurrence {@code key}, if the Athlete logged it. */
  public Optional<LoggedSession> loggedSession(AthleteId athlete, OccurrenceKey key) {
    return logs
        .startedBetween(athlete, key.date().atStartOfDay(), key.date().plusDays(1).atStartOfDay())
        .stream()
        .filter(logged -> logged.plannedSessionId().equals(Optional.of(key.plannedSessionId())))
        .findFirst();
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

  /** The Session types the occurrence {@code key} may be logged with: those of its Discipline. */
  public List<SessionType> sessionTypesOf(AthleteId athlete, OccurrenceKey key) {
    Discipline discipline = occurrence(athlete, key).planned().discipline();
    return athletes.sessionTypes(athlete).stream()
        .filter(type -> type.discipline().equals(discipline))
        .sorted(Comparator.comparing(SessionType::name))
        .toList();
  }
}
