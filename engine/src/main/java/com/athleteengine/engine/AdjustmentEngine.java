package com.athleteengine.engine;

import com.athleteengine.engine.MissingLog.Field;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Entry point of the engine: given a Plan, logged and Skipped sessions, Rule settings, Discipline
 * priority and "now", proposes Adjustments for the non-fixed Sessions starting in the next 24 h. If
 * any Session in the look-back window lacks its effort or Session type, it proposes nothing and
 * reports the missing logs instead. Skipped sessions are left out entirely: no Missing log, no
 * target, no partner.
 */
public final class AdjustmentEngine {

  private static final Duration HORIZON = Duration.ofHours(24);

  private final LowerBodyClashRule lowerBodyClash = new LowerBodyClashRule();
  private final UpperBodyClashRule upperBodyClash = new UpperBodyClashRule();
  private final SystemicRule systemic = new SystemicRule();

  public Evaluation evaluate(
      Plan plan,
      List<LoggedSession> sessions,
      List<SkippedSession> skipped,
      RuleSettings settings,
      DisciplinePriority priority,
      LocalDateTime now) {
    LocalDateTime windowStart = now.minus(settings.lookBackWindow());
    Map<String, PlannedSession> plannedById =
        plan.sessions().stream().collect(Collectors.toMap(PlannedSession::id, Function.identity()));
    validateSkipped(skipped, sessions, plannedById);
    List<SessionOccurrence> occurrences =
        occurrences(plan, now).stream()
            .filter(occurrence -> skipped.stream().noneMatch(skip -> skip.isOf(occurrence)))
            .toList();
    List<LoggedSession> inWindow =
        sessions.stream().filter(s -> isRecent(s.start(), windowStart, now)).toList();

    List<RecentSession> recent = new ArrayList<>();
    List<MissingLog> missingLogs = new ArrayList<>();
    for (LoggedSession logged : inWindow) {
      Optional<PlannedSession> planned = logged.plannedSessionId().map(plannedById::get);
      if (logged.plannedSessionId().isPresent() && planned.isEmpty()) {
        throw new IllegalArgumentException(
            "logged session refers to unknown planned session " + logged.plannedSessionId().get());
      }
      Optional<SessionType> type =
          logged.type().or(() -> planned.flatMap(AdjustmentEngine::prescribedType));
      Set<Field> missing = EnumSet.noneOf(Field.class);
      if (logged.effort().isEmpty()) {
        missing.add(Field.EFFORT);
      }
      if (type.isEmpty()) {
        missing.add(Field.SESSION_TYPE);
      }
      if (missing.isEmpty()) {
        recent.add(new RecentSession(logged.start(), type.get(), logged.effort().getAsInt()));
      } else {
        missingLogs.add(
            new MissingLog(
                logged.start(),
                type.map(SessionType::discipline).or(() -> planned.map(PlannedSession::discipline)),
                missing));
      }
    }
    for (SessionOccurrence occurrence : occurrences) {
      if (isRecent(occurrence.start(), windowStart, now)
          && inWindow.stream().noneMatch(logged -> isLogOf(logged, occurrence))) {
        missingLogs.add(
            new MissingLog(
                occurrence.start(),
                Optional.of(occurrence.planned().discipline()),
                occurrence.planned() instanceof FixedSession
                    ? EnumSet.of(Field.EFFORT, Field.SESSION_TYPE)
                    : EnumSet.of(Field.EFFORT)));
      }
    }
    if (!missingLogs.isEmpty()) {
      missingLogs.sort(Comparator.comparing(MissingLog::sessionStart));
      return new Evaluation(List.of(), missingLogs);
    }

    List<Adjustment> adjustments = new ArrayList<>();
    // Targets claim exchange partners in chronological order, so no partner is given twice.
    Set<SessionOccurrence> claimedPartners = new HashSet<>();
    for (SessionOccurrence target : occurrences) {
      if (target.planned() instanceof PrescribedSession
          && target.start().isAfter(now)
          && !target.start().isAfter(now.plus(HORIZON))) {
        List<RecentSession> hard = hardFor(target, recent, settings, priority);
        if (settings.activeRules().contains(AdjustmentRule.R1_LOWER_BODY_CLASH)) {
          lowerBodyClash
              .evaluate(target, hard, occurrences, claimedPartners, settings)
              .ifPresent(adjustment -> {
                adjustments.add(adjustment);
                if (adjustment instanceof SessionExchange exchange) {
                  claimedPartners.add(exchange.partner());
                }
              });
        }
        if (settings.activeRules().contains(AdjustmentRule.R2_UPPER_BODY_CLASH)) {
          upperBodyClash.evaluate(target, hard, settings).ifPresent(adjustments::add);
        }
        if (settings.activeRules().contains(AdjustmentRule.R3_SYSTEMIC)) {
          systemic.evaluate(target, hard, settings).ifPresent(adjustments::add);
        }
      }
    }
    return new Evaluation(adjustments, List.of());
  }

  /**
   * The recent Sessions that are hard for {@code target}: their effort reaches the hard threshold,
   * raised when the target's Discipline outranks theirs.
   */
  private static List<RecentSession> hardFor(
      SessionOccurrence target,
      List<RecentSession> recent,
      RuleSettings settings,
      DisciplinePriority priority) {
    Discipline targetDiscipline = target.planned().discipline();
    return recent.stream()
        .filter(s ->
            s.effort()
                >= (priority.outranks(targetDiscipline, s.type().discipline())
                    ? settings.priorityHardEffortThreshold()
                    : settings.hardEffortThreshold()))
        .toList();
  }

  /**
   * Each Skipped session must name a known planned Session on that Session's day, and its
   * occurrence must not also be logged.
   */
  private static void validateSkipped(
      List<SkippedSession> skipped,
      List<LoggedSession> sessions,
      Map<String, PlannedSession> plannedById) {
    for (SkippedSession skip : skipped) {
      PlannedSession planned = plannedById.get(skip.plannedSessionId());
      if (planned == null) {
        throw new IllegalArgumentException(
            "skipped session refers to unknown planned session " + skip.plannedSessionId());
      }
      SessionOccurrence occurrence = new SessionOccurrence(skip.date(), planned);
      if (sessions.stream().anyMatch(logged -> isLogOf(logged, occurrence))) {
        throw new IllegalArgumentException(
            planned.id() + " on " + skip.date() + " is both logged and skipped");
      }
    }
  }

  private static Optional<SessionType> prescribedType(PlannedSession planned) {
    return planned instanceof PrescribedSession prescribed
        ? Optional.of(prescribed.type())
        : Optional.empty();
  }

  /** Started within the look-back window and before "now". */
  private static boolean isRecent(
      LocalDateTime start, LocalDateTime windowStart, LocalDateTime now) {
    return !start.isBefore(windowStart) && start.isBefore(now);
  }

  private static boolean isLogOf(LoggedSession logged, SessionOccurrence occurrence) {
    return logged.plannedSessionId().equals(Optional.of(occurrence.planned().id()))
        && logged.start().toLocalDate().equals(occurrence.date());
  }

  /** Occurrences of the Plan in last, this and next week, ordered by start. */
  private static List<SessionOccurrence> occurrences(Plan plan, LocalDateTime now) {
    LocalDate monday = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    List<SessionOccurrence> occurrences = new ArrayList<>();
    for (int week = -1; week <= 1; week++) {
      LocalDate weekStart = monday.plusWeeks(week);
      for (PlannedSession planned : plan.sessions()) {
        occurrences.add(
            new SessionOccurrence(weekStart.plusDays(planned.day().getValue() - 1L), planned));
      }
    }
    occurrences.sort(Comparator.comparing(SessionOccurrence::start));
    return occurrences;
  }
}
