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
 * Entry point of the engine: given a Plan, logged and Skipped sessions, the Adjustments the Athlete
 * decided, Rule settings, Discipline priority and "now", proposes Adjustments for the non-fixed
 * Sessions starting in the next 24 h. If any Session in the look-back window lacks its effort or
 * Session type, it proposes nothing and reports the missing logs instead. Skipped sessions are left
 * out entirely: no Missing log, no target, no partner.
 *
 * <p>Rules see each occurrence's effective content (see {@link EffectiveWeek}), not the Plan's. A
 * rule with an accepted Adjustment on an occurrence proposes nothing more for it, and a rejected
 * Adjustment is never proposed again.
 */
public final class AdjustmentEngine {

  private static final Duration HORIZON = Duration.ofHours(24);

  /** Every shared rule, in the order their Adjustments are listed for one target. */
  private static final List<Rule> RULES =
      List.of(new LowerBodyClashRule(), new UpperBodyClashRule(), new SystemicRule());

  /**
   * Evaluates the week around {@code now}.
   *
   * @param decided the Adjustments the Athlete accepted or rejected, accepted ones in acceptance
   *     order; never pending proposals. Every stored decision may be passed unfiltered: a decision
   *     matches its occurrences by planned Session id and date, never by the snapshot content it
   *     carries, so it survives Plan edits (ADR 0005). An occurrence lapses when it is not a
   *     non-fixed occurrence of the Plan in last, this or next week: its Session was removed, moved
   *     to another day or became Fixed, or its date is outside that span. An accepted Adjustment is
   *     ignored (it changes no Effective content and blocks nothing) when any occurrence it
   *     involves lapses; a rejected one only when its target lapses, so a rejected exchange keeps
   *     ending exchanges of its target after its partner lapses. Among the decisions not ignored,
   *     two accepted exchanges involving one occurrence, or two accepted Adjustments of one rule on
   *     one occurrence, are invalid input.
   * @throws IllegalArgumentException on invalid input, including the decisions described above
   */
  public Evaluation evaluate(
      Plan plan,
      List<LoggedSession> sessions,
      List<SkippedSession> skipped,
      List<DecidedAdjustment> decided,
      RuleSettings settings,
      DisciplinePriority priority,
      LocalDateTime now) {
    LocalDateTime windowStart = now.minus(settings.lookBackWindow());
    Map<String, PlannedSession> plannedById =
        plan.sessions().stream().collect(Collectors.toMap(PlannedSession::id, Function.identity()));
    validateSkipped(skipped, sessions, plannedById);
    List<SessionOccurrence> allOccurrences = occurrences(plan, now);
    List<DecidedAdjustment> inForce = inForce(decided, allOccurrences);
    validateDecided(inForce);
    EffectiveWeek week = new EffectiveWeek(allOccurrences, skipped, inForce);
    List<SessionOccurrence> occurrences = week.occurrences();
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
      // Without a Session type, a log takes its occurrence's effective one (after any exchange).
      Optional<SessionType> type =
          logged
              .type()
              .or(() ->
                  allOccurrences.stream()
                      .filter(occurrence -> isLogOf(logged, occurrence))
                      .findFirst()
                      .flatMap(week::content)
                      .map(SessionContent::type))
              .or(() -> planned.flatMap(AdjustmentEngine::prescribedType));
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
        RuleContext context =
            new RuleContext(
                target,
                hardFor(week.content(target).orElseThrow(), recent, settings, priority),
                week,
                claimedPartners,
                settings);
        for (Rule rule : RULES) {
          if (settings.activeRules().contains(rule.id()) && !week.hasAccepted(target, rule.id())) {
            rule.evaluate(context)
                .filter(proposal -> !week.wasRejected(proposal))
                .ifPresent(adjustment -> {
                  adjustments.add(adjustment);
                  if (adjustment instanceof SessionExchange exchange) {
                    claimedPartners.add(exchange.partner());
                  }
                });
          }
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
      SessionContent target,
      List<RecentSession> recent,
      RuleSettings settings,
      DisciplinePriority priority) {
    Discipline targetDiscipline = target.type().discipline();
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

  /**
   * The decided Adjustments still in force, matching occurrences by planned Session id and date: an
   * accepted one needs every occurrence it involves to be a non-fixed occurrence in {@code
   * occurrences}; a rejected one only its target, since what it blocks is decided on the target.
   * The others lapse and are ignored.
   */
  private static List<DecidedAdjustment> inForce(
      List<DecidedAdjustment> decided, List<SessionOccurrence> occurrences) {
    Set<OccurrenceKey> nonFixed =
        occurrences.stream()
            .filter(occurrence -> occurrence.planned() instanceof PrescribedSession)
            .map(SessionOccurrence::key)
            .collect(Collectors.toSet());
    return decided.stream()
        .filter(decision ->
            (decision.status() == DecidedAdjustment.Status.ACCEPTED
                    ? involved(decision.adjustment())
                    : List.of(decision.adjustment().target()))
                .stream().allMatch(occurrence -> nonFixed.contains(occurrence.key())))
        .toList();
  }

  /**
   * No occurrence may be in two accepted exchanges, and no rule may have two accepted Adjustments
   * on one occurrence (the engine proposes nothing more once one is accepted); occurrences are
   * matched by planned Session id and date.
   */
  private static void validateDecided(List<DecidedAdjustment> decided) {
    Set<OccurrenceKey> exchanged = new HashSet<>();
    Set<Map.Entry<OccurrenceKey, AdjustmentRule>> acceptedByRule = new HashSet<>();
    for (DecidedAdjustment decision : decided) {
      if (decision.status() != DecidedAdjustment.Status.ACCEPTED) {
        continue;
      }
      Adjustment adjustment = decision.adjustment();
      OccurrenceKey target = adjustment.target().key();
      if (!acceptedByRule.add(Map.entry(target, adjustment.rule()))) {
        throw new IllegalArgumentException(
            adjustment.rule() + " has two accepted adjustments on " + describe(target));
      }
      if (adjustment instanceof SessionExchange) {
        for (SessionOccurrence occurrence : involved(adjustment)) {
          if (!exchanged.add(occurrence.key())) {
            throw new IllegalArgumentException(
                describe(occurrence.key()) + " is in two accepted exchanges");
          }
        }
      }
    }
  }

  /** The occurrences {@code adjustment} changes: its target and, for an exchange, its partner. */
  private static List<SessionOccurrence> involved(Adjustment adjustment) {
    return adjustment instanceof SessionExchange exchange
        ? List.of(exchange.target(), exchange.partner())
        : List.of(adjustment.target());
  }

  private static String describe(OccurrenceKey key) {
    return key.plannedSessionId() + " on " + key.date();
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
