package com.athleteengine.engine;

import com.athleteengine.engine.MissingLog.Field;
import java.time.Duration;
import java.time.LocalDateTime;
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
import java.util.stream.Stream;

/**
 * Entry point of the engine: given the Plan's history, logged and Skipped sessions, the Adjustments
 * the Athlete decided, Rule settings, Discipline priority and "now", proposes Adjustments for the
 * non-fixed Sessions starting in the next 24 h. A hard Session is a logged one that started before
 * now and no earlier than the look-back window before the target's start; Missing logs are those of
 * the look-back window ending at now. If any log is missing, the engine proposes nothing and
 * reports the missing logs instead. Skipped sessions are left out entirely: no Missing log, no
 * target, no partner.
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
   * @param history the Plan's versions; each occurrence in last, this and next week is built from
   *     the version in force at its start (ADR 0006), and every reference to a planned Session (by
   *     a log, a Skipped session or a decision) is resolved against the occurrence of that Session
   *     on that date
   * @param sessions the Logged sessions, in any order; logs with the same start keep the order
   *     given
   * @param skipped the Skipped sessions, each of a Session some version planned; one whose
   *     occurrence does not exist is ignored
   * @param decided the Adjustments the Athlete accepted or rejected, accepted ones in acceptance
   *     order; never mere proposals. Every stored decision may be passed unfiltered: a decision
   *     matches its occurrences by planned Session id and date, never by the snapshot content it
   *     carries, so it survives Plan edits (ADR 0005). An occurrence lapses when it is not a
   *     non-fixed occurrence in last, this or next week: its Session was removed, moved to another
   *     day or became Fixed before it started, or its date is outside that span. An accepted cut is
   *     ignored (it changes no Effective content and blocks nothing) when its target lapses. An
   *     accepted exchange applies to each side on its own: to a side that has not lapsed and whose
   *     Plan version, the one in force at its start, plans the partner as a non-fixed Session on
   *     the partner's day (ADR 0006). So a side that started before its partner was removed, moved
   *     or made Fixed keeps the content it took, while a side that had not started gets its own
   *     back. A rejected Adjustment is ignored only when its target lapses, so a rejected exchange
   *     keeps ending exchanges of its target after its partner lapses. Among the decisions not
   *     ignored, an occurrence in two accepted exchanges, or two accepted Adjustments of one rule
   *     still applying to one target, are invalid input.
   * @throws IllegalArgumentException on invalid input, including the decisions described above
   */
  public Evaluation evaluate(
      PlanHistory history,
      List<LoggedSession> sessions,
      List<SkippedSession> skipped,
      List<DecidedAdjustment> decided,
      RuleSettings settings,
      DisciplinePriority priority,
      LocalDateTime now) {
    return evaluate(history, sessions, skipped, decided, settings, priority, now, Map.of());
  }

  Evaluation evaluate(
      PlanHistory history,
      List<LoggedSession> sessions,
      List<SkippedSession> skipped,
      List<DecidedAdjustment> decided,
      RuleSettings settings,
      DisciplinePriority priority,
      LocalDateTime now,
      Map<OccurrenceKey, String> reductions) {
    LocalDateTime windowStart = now.minus(settings.lookBackWindow());
    EvaluatedSpan span = EvaluatedSpan.around(now);
    List<SessionOccurrence> allOccurrences = history.occurrencesBetween(span.from(), span.to());
    Map<OccurrenceKey, PlannedSession> plannedByKey =
        allOccurrences.stream()
            .collect(Collectors.toMap(SessionOccurrence::key, SessionOccurrence::planned));
    validateSkipped(skipped, sessions, plannedByKey, history);
    Map<OccurrenceKey, SessionOccurrence> nonFixed =
        allOccurrences.stream()
            .filter(occurrence -> occurrence.planned() instanceof PrescribedSession)
            .collect(Collectors.toMap(SessionOccurrence::key, Function.identity()));
    List<AcceptedAdjustment> accepted = stillApplying(decided, nonFixed, history);
    validateAccepted(accepted);
    EffectiveWeek week =
        new EffectiveWeek(
            allOccurrences,
            skipped,
            accepted,
            stillBlocking(decided, nonFixed),
            history,
            reductions);
    List<SessionOccurrence> occurrences = week.occurrences();
    // Rules read recent Sessions chronologically, whatever order the caller passed them in.
    List<LoggedSession> inWindow =
        sessions.stream()
            .filter(s -> isRecent(s.start(), windowStart, now))
            .sorted(Comparator.comparing(LoggedSession::start))
            .toList();

    List<RecentSession> recent = new ArrayList<>();
    List<MissingLog> missingLogs = new ArrayList<>();
    for (LoggedSession logged : inWindow) {
      logged
          .plannedSessionId()
          .filter(id -> !history.everPlanned(id))
          .ifPresent(id -> {
            throw new IllegalArgumentException(
                "logged session refers to unknown planned session " + id);
          });
      // A log on a day its Session has no occurrence still takes that Session as then planned.
      Optional<PlannedSession> planned =
          logged
              .occurrenceKey()
              .map(plannedByKey::get)
              .or(() ->
                  logged.plannedSessionId().flatMap(id -> history.sessionAt(id, logged.start())));
      Optional<SessionType> type = typeOf(logged, week, planned);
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
                missing,
                Optional.empty()));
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
                    : EnumSet.of(Field.EFFORT),
                Optional.of(occurrence)));
      }
    }
    if (!missingLogs.isEmpty()) {
      missingLogs.sort(Comparator.comparing(MissingLog::sessionStart));
      return new Evaluation(
          span, List.of(), missingLogs, week.contents(), week.reduced(), week.applied());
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
                hardFor(target, week, recent, settings, priority),
                week,
                claimedPartners,
                settings);
        for (Rule rule : RULES) {
          if (settings.activeRules().contains(rule.id()) && !week.hasAccepted(target, rule.id())) {
            rule.evaluate(context)
                .filter(proposal -> !week.alreadyRejected(proposal))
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
    return new Evaluation(
        span, adjustments, List.of(), week.contents(), week.reduced(), week.applied());
  }

  /**
   * The recent Sessions that are hard for {@code target}: their effort reaches the hard threshold,
   * raised when the target's Discipline outranks theirs.
   */
  private static List<RecentSession> hardFor(
      SessionOccurrence target,
      EffectiveWeek week,
      List<RecentSession> recent,
      RuleSettings settings,
      DisciplinePriority priority) {
    Discipline targetDiscipline = week.content(target).orElseThrow().type().discipline();
    LocalDateTime windowStart = target.start().minus(settings.lookBackWindow());
    return recent.stream()
        .filter(s -> !s.start().isBefore(windowStart))
        .filter(s ->
            s.effort()
                >= (priority.outranks(targetDiscipline, s.type().discipline())
                    ? settings.priorityHardEffortThreshold()
                    : settings.hardEffortThreshold()))
        .toList();
  }

  /**
   * Each Skipped session must name a Session some Plan version planned, and no occurrence may be
   * both logged and skipped. A Skipped session whose occurrence does not exist (its Session was
   * removed or moved to another day before that date, or the date is outside last, this and next
   * week) is ignored, like a lapsed decision (ADR 0006).
   */
  private static void validateSkipped(
      List<SkippedSession> skipped,
      List<LoggedSession> sessions,
      Map<OccurrenceKey, PlannedSession> plannedByKey,
      PlanHistory history) {
    for (SkippedSession skip : skipped) {
      if (!history.everPlanned(skip.plannedSessionId())) {
        throw new IllegalArgumentException(
            "skipped session refers to unknown planned session " + skip.plannedSessionId());
      }
      OccurrenceKey key = new OccurrenceKey(skip.plannedSessionId(), skip.date());
      if (plannedByKey.containsKey(key)
          && sessions.stream()
              .anyMatch(logged -> logged.occurrenceKey().equals(Optional.of(key)))) {
        throw new IllegalArgumentException(key.describe() + " is both logged and skipped");
      }
    }
  }

  /**
   * The accepted Adjustments, in acceptance order, with the occurrences each still applies to among
   * {@code nonFixed}, matched by planned Session id and date; those applying to none have lapsed
   * and are left out. A cut applies to its target; an exchange to each side whose own Plan version
   * plans the partner as a non-fixed Session on the partner's day.
   */
  static List<AcceptedAdjustment> stillApplying(
      List<DecidedAdjustment> decided,
      Map<OccurrenceKey, SessionOccurrence> nonFixed,
      PlanHistory history) {
    List<AcceptedAdjustment> accepted = new ArrayList<>();
    for (DecidedAdjustment decision : decided) {
      if (decision.status() != DecidedAdjustment.Status.ACCEPTED) {
        continue;
      }
      List<SessionOccurrence> appliesTo =
          switch (decision.adjustment()) {
            case Cut cut -> Optional.ofNullable(nonFixed.get(cut.target().key())).stream().toList();
            case SessionExchange exchange ->
                Stream.concat(
                        side(exchange.target(), exchange.partner(), nonFixed, history).stream(),
                        side(exchange.partner(), exchange.target(), nonFixed, history).stream())
                    .toList();
          };
      if (!appliesTo.isEmpty()) {
        accepted.add(new AcceptedAdjustment(decision.adjustment(), appliesTo));
      }
    }
    return accepted;
  }

  /**
   * The existing non-fixed occurrence of {@code side}, if an exchange with {@code partner} still
   * applies to it: the Plan version in force at its start plans the partner's Session, non-fixed,
   * on the partner's day.
   */
  private static Optional<SessionOccurrence> side(
      SessionOccurrence side,
      SessionOccurrence partner,
      Map<OccurrenceKey, SessionOccurrence> nonFixed,
      PlanHistory history) {
    return Optional.ofNullable(nonFixed.get(side.key()))
        .filter(occurrence ->
            history
                .sessionAt(partner.planned().id(), occurrence.start())
                .filter(planned ->
                    planned instanceof PrescribedSession
                        && planned.day() == partner.date().getDayOfWeek())
                .isPresent());
  }

  /**
   * The rejected Adjustments whose target is among {@code nonFixed}, matched by planned Session id
   * and date: what a rejection blocks is decided on its target. The others lapse and are ignored.
   */
  private static List<Adjustment> stillBlocking(
      List<DecidedAdjustment> decided, Map<OccurrenceKey, SessionOccurrence> nonFixed) {
    return decided.stream()
        .filter(decision -> decision.status() == DecidedAdjustment.Status.REJECTED)
        .map(DecidedAdjustment::adjustment)
        .filter(adjustment -> nonFixed.containsKey(adjustment.target().key()))
        .toList();
  }

  /**
   * No occurrence may be in two accepted exchanges applying to it, and no rule may have two
   * accepted Adjustments still applying to one target (the engine proposes nothing more once one is
   * accepted); occurrences are matched by planned Session id and date.
   */
  private static void validateAccepted(List<AcceptedAdjustment> accepted) {
    Set<OccurrenceKey> exchanged = new HashSet<>();
    Set<Map.Entry<OccurrenceKey, AdjustmentRule>> acceptedByRule = new HashSet<>();
    for (AcceptedAdjustment decision : accepted) {
      Adjustment adjustment = decision.adjustment();
      OccurrenceKey target = adjustment.target().key();
      if (decision.appliesToTarget() && !acceptedByRule.add(Map.entry(target, adjustment.rule()))) {
        throw new IllegalArgumentException(
            adjustment.rule() + " has two accepted adjustments on " + target.describe());
      }
      if (adjustment instanceof SessionExchange) {
        for (SessionOccurrence occurrence : decision.appliesTo()) {
          if (!exchanged.add(occurrence.key())) {
            throw new IllegalArgumentException(
                occurrence.key().describe() + " is in two accepted exchanges");
          }
        }
      }
    }
  }

  /**
   * The Session type {@code logged} was: its own or, without one, its occurrence's effective one
   * (after any exchange), else the one {@code planned} prescribes.
   */
  static Optional<SessionType> typeOf(
      LoggedSession logged, EffectiveWeek week, Optional<PlannedSession> planned) {
    return logged
        .type()
        .or(() -> week.effectiveTypeOf(logged))
        .or(() -> planned.flatMap(AdjustmentEngine::prescribedType));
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
    return logged.occurrenceKey().equals(Optional.of(occurrence.key()));
  }
}
