package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Axis;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The Session occurrences around "now" (last, this and next week, despite the name) with their
 * Effective content, and the decided Adjustments on them, so that no Adjustment is repeated. Each
 * non-fixed occurrence's Effective content is derived from the Plan version in force at its start
 * (ADR 0006), then accepted exchanges, then accepted cuts re-applied as operations in acceptance
 * order, so that two cuts on one occurrence compose. Decided Adjustments match occurrences by
 * planned Session id and date, and take content only from the Plan, never from the snapshots they
 * carry (ADR 0005).
 */
final class EffectiveWeek {

  private final List<SessionOccurrence> occurrences;
  private final Map<OccurrenceKey, SessionContent> contents;
  private final List<AcceptedAdjustment> accepted;
  private final List<Adjustment> rejected;
  private final Set<OccurrenceKey> reduced = new HashSet<>();
  private final Map<OccurrenceKey, List<AdjustmentKey>> applied = new HashMap<>();

  Map<OccurrenceKey, List<AdjustmentKey>> applied() {
    return applied;
  }

  Set<OccurrenceKey> reduced() {
    return Set.copyOf(reduced);
  }

  /**
   * @param occurrences the Plan's occurrences around "now", ordered by start, Skipped ones
   *     included, each built from the version of {@code history} in force at its start
   * @param skipped the Skipped sessions, left out of {@link #occurrences()} but not undoing an
   *     exchange with them
   * @param accepted the accepted Adjustments still applying to some of {@code occurrences}, in
   *     acceptance order, applying only to non-fixed ones, and no occurrence in two exchanges
   * @param rejected the rejected Adjustments, each targeting a non-fixed occurrence among {@code
   *     occurrences} (matched by planned Session id and date)
   * @param history the Plan's versions, from which an exchanged occurrence takes its partner's
   *     content
   */
  EffectiveWeek(
      List<SessionOccurrence> occurrences,
      List<SkippedSession> skipped,
      List<AcceptedAdjustment> accepted,
      List<Adjustment> rejected,
      PlanHistory history,
      Map<OccurrenceKey, String> reductions) {
    this.occurrences =
        occurrences.stream()
            .filter(occurrence -> skipped.stream().noneMatch(skip -> skip.isOf(occurrence)))
            .toList();
    this.accepted = List.copyOf(accepted);
    this.rejected = List.copyOf(rejected);
    this.contents = contents(occurrences, this.accepted, history, reductions);
  }

  /** The occurrences, ordered by start, without Skipped ones. */
  List<SessionOccurrence> occurrences() {
    return occurrences;
  }

  /**
   * The effective Session type and Prescription of a non-fixed occurrence; empty for a fixed one.
   */
  Optional<SessionContent> content(SessionOccurrence occurrence) {
    return Optional.ofNullable(contents.get(occurrence.key()));
  }

  /** The Effective content of each non-fixed occurrence, Skipped ones included, by key. */
  Map<OccurrenceKey, SessionContent> contents() {
    return Map.copyOf(contents);
  }

  /**
   * The occurrences after {@code target} in its own week (through Sunday), in order, whose
   * Effective content is low on {@code axis}; occurrences of Fixed or Skipped sessions never
   * qualify.
   */
  List<SessionOccurrence> laterInWeekLowOn(SessionOccurrence target, Axis axis) {
    LocalDate sunday = target.date().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    return occurrences.stream()
        .filter(occurrence ->
            occurrence.start().isAfter(target.start()) && !occurrence.date().isAfter(sunday))
        .filter(occurrence ->
            content(occurrence).map(content -> content.type().isLowOn(axis)).orElse(false))
        .toList();
  }

  /**
   * The Session type of the Effective content of the non-fixed occurrence {@code logged} is a log
   * of; empty for an Unplanned session, or a log of a Fixed session or of no occurrence around
   * "now".
   */
  Optional<SessionType> effectiveTypeOf(LoggedSession logged) {
    return logged.occurrenceKey().map(contents::get).map(SessionContent::type);
  }

  /** Whether an accepted exchange applies to {@code occurrence}. */
  boolean isExchanged(SessionOccurrence occurrence) {
    return accepted.stream()
        .anyMatch(a -> a.adjustment() instanceof SessionExchange && a.appliesTo(occurrence.key()));
  }

  /**
   * Whether {@code rule} already has an accepted Adjustment changing {@code occurrence} as target.
   */
  boolean hasAccepted(SessionOccurrence occurrence, AdjustmentRule rule) {
    return accepted.stream()
        .anyMatch(a ->
            a.appliesToTarget()
                && a.adjustment().target().key().equals(occurrence.key())
                && a.adjustment().rule() == rule);
  }

  /** Whether the Athlete rejected an Adjustment of {@code rule} pulling {@code lever} on it. */
  boolean hasRejectedPulling(SessionOccurrence occurrence, AdjustmentRule rule, Lever lever) {
    return rejected.stream()
        .anyMatch(r ->
            r.target().key().equals(occurrence.key()) && r.rule() == rule && r.lever() == lever);
  }

  /** Whether the Athlete already rejected the same Adjustment as {@code proposal}. */
  boolean alreadyRejected(Adjustment proposal) {
    return rejected.stream().anyMatch(proposal::isSameAs);
  }

  private Map<OccurrenceKey, SessionContent> contents(
      List<SessionOccurrence> occurrences,
      List<AcceptedAdjustment> accepted,
      PlanHistory history,
      Map<OccurrenceKey, String> reductions) {
    Map<OccurrenceKey, SessionContent> contents = new HashMap<>();
    for (SessionOccurrence occurrence : occurrences) {
      if (occurrence.planned() instanceof PrescribedSession session) {
        contents.put(occurrence.key(), SessionContent.planned(session));
      }
    }
    for (AcceptedAdjustment decision : accepted) {
      if (decision.adjustment() instanceof SessionExchange exchange) {
        for (SessionOccurrence side : decision.appliesTo()) {
          contents.put(side.key(), takenFromPartner(exchange, side, history));
          applied.computeIfAbsent(side.key(), k -> new ArrayList<>()).add(exchange.key());
        }
      }
    }
    // Exchanges precede cuts. Replay a choice only after the same sequence of decisions.
    reductions.forEach((key, choice) -> reduce(contents, key, choice));
    for (AcceptedAdjustment decision : accepted) {
      switch (decision.adjustment()) {
        case Cut cut -> {
          var key = cut.target().key();
          contents.computeIfPresent(
              key, (k, content) -> content.withPrescription(cut.applyTo(content.prescription())));
          applied.computeIfAbsent(key, k -> new ArrayList<>()).add(cut.key());
          if (reductions.containsKey(key) && !reduced.contains(key)) {
            reduce(contents, key, reductions.get(key));
          }
        }
        case SessionExchange exchange -> {
          // Already applied: exchanges come before cuts.
        }
      }
    }
    return contents;
  }

  private void reduce(
      Map<OccurrenceKey, SessionContent> contents, OccurrenceKey key, String choice) {
    if (contents.containsKey(key)) {
      ManualReduction.apply(key, contents.get(key), applied.getOrDefault(key, List.of()), choice)
          .ifPresent(content -> {
            contents.put(key, content);
            reduced.add(key);
          });
    }
  }

  /**
   * The content {@code side} of an exchange takes from its partner: the partner's Session as
   * planned in the version in force at {@code side}'s start, whatever it became since (ADR 0006).
   * The exchange only applies to a side whose version plans the partner as a non-fixed Session.
   */
  private static SessionContent takenFromPartner(
      SessionExchange exchange, SessionOccurrence side, PlanHistory history) {
    SessionOccurrence partner =
        exchange.target().key().equals(side.key()) ? exchange.partner() : exchange.target();
    return SessionContent.planned(
        (PrescribedSession) history.sessionAt(partner.planned().id(), side.start()).orElseThrow());
  }
}
