package com.athleteengine.engine;

import static java.time.DayOfWeek.MONDAY;

import com.athleteengine.engine.DemandProfile.Axis;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Hard Sessions logged on a high-demand axis of an upcoming Session, in two disjoint weeks. */
public record Accumulation(Axis axis, int recent, int previous) {

  // The approved rule: two hard Sessions on an axis in the rolling seven days.
  private static final int PROMPT_AT = 2;

  public boolean sustained() {
    return previous >= PROMPT_AT;
  }

  /**
   * The first date whose occurrences and decided Adjustments the evidence before a Session on
   * {@code date} needs: the Monday of the week two weeks earlier, so that an accepted exchange
   * reaching into the two counted weeks is seen whole.
   */
  public static LocalDate decisionsFrom(LocalDate date) {
    return date.minusWeeks(2).with(TemporalAdjusters.previousOrSame(MONDAY));
  }

  /** Only positive evidence: an absent signal says nothing about unlogged Sessions. */
  public static List<Accumulation> before(
      OccurrenceKey key,
      LocalDateTime now,
      PlanHistory history,
      List<LoggedSession> logs,
      List<DecidedAdjustment> decisions,
      int hardThreshold) {
    List<SessionOccurrence> occurrences =
        history.occurrencesBetween(decisionsFrom(key.date()), key.date().plusDays(1));
    Optional<SessionOccurrence> upcoming =
        occurrences.stream()
            .filter(occurrence -> occurrence.key().equals(key) && occurrence.start().isAfter(now))
            .findFirst();
    if (upcoming.isEmpty()) {
      return List.of();
    }
    EffectiveWeek week = Logbook.effective(history, occurrences, decisions);
    Optional<SessionType> type = week.content(upcoming.get()).map(SessionContent::type);
    if (type.isEmpty()) {
      return List.of();
    }

    LocalDateTime start = upcoming.get().start();
    LocalDateTime split = start.minusWeeks(1);
    List<LoggedSession> observed =
        logs.stream()
            .filter(log -> !log.start().isBefore(start.minusWeeks(2)) && !log.start().isAfter(now))
            .filter(log -> log.type().isPresent() || log.plannedSessionId().isPresent())
            .toList();
    WeekTraining recent =
        Logbook.training(
            observed.stream().filter(log -> !log.start().isBefore(split)).toList(),
            history,
            week,
            hardThreshold);
    WeekTraining previous =
        Logbook.training(
            observed.stream().filter(log -> log.start().isBefore(split)).toList(),
            history,
            week,
            hardThreshold);
    List<Accumulation> signals = new ArrayList<>();
    for (Axis axis : Axis.values()) {
      int count = recent.hardSessions(axis);
      if (type.get().isHighOn(axis) && count >= PROMPT_AT) {
        signals.add(new Accumulation(axis, count, previous.hardSessions(axis)));
      }
    }
    return List.copyOf(signals);
  }
}
