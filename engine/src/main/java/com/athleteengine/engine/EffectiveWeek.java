package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
  private final List<Adjustment> accepted;
  private final List<Adjustment> rejected;

  /**
   * @param occurrences the Plan's occurrences around "now", ordered by start, Skipped ones
   *     included, each built from the version of {@code history} in force at its start
   * @param skipped the Skipped sessions, left out of {@link #occurrences()} but not undoing an
   *     exchange with them
   * @param decided the Adjustments the Athlete decided, accepted ones in acceptance order; each
   *     accepted one involving only non-fixed occurrences among {@code occurrences} (matched by
   *     planned Session id and date), each rejected one targeting one, and no occurrence in two
   *     accepted exchanges
   * @param history the Plan's versions, from which an exchanged occurrence takes its partner's
   *     content
   */
  EffectiveWeek(
      List<SessionOccurrence> occurrences,
      List<SkippedSession> skipped,
      List<DecidedAdjustment> decided,
      PlanHistory history) {
    this.occurrences =
        occurrences.stream()
            .filter(occurrence -> skipped.stream().noneMatch(skip -> skip.isOf(occurrence)))
            .toList();
    this.accepted = withStatus(decided, DecidedAdjustment.Status.ACCEPTED);
    this.rejected = withStatus(decided, DecidedAdjustment.Status.REJECTED);
    this.contents = contents(occurrences, accepted, history);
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
            content(occurrence)
                .map(content -> content.type().demandProfile().level(axis) == Level.LOW)
                .orElse(false))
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

  /** Whether an accepted Adjustment changed {@code occurrence}: an exchange with it, or a cut. */
  boolean isAdjusted(SessionOccurrence occurrence) {
    return accepted.stream()
        .anyMatch(a -> a.occurrences().stream().anyMatch(o -> o.key().equals(occurrence.key())));
  }

  /** Whether {@code rule} already has an accepted Adjustment targeting {@code occurrence}. */
  boolean hasAccepted(SessionOccurrence occurrence, AdjustmentRule rule) {
    return accepted.stream()
        .anyMatch(a -> a.target().key().equals(occurrence.key()) && a.rule() == rule);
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

  private static Map<OccurrenceKey, SessionContent> contents(
      List<SessionOccurrence> occurrences, List<Adjustment> accepted, PlanHistory history) {
    Map<OccurrenceKey, SessionOccurrence> byKey = new HashMap<>();
    Map<OccurrenceKey, SessionContent> planned = new HashMap<>();
    for (SessionOccurrence occurrence : occurrences) {
      byKey.put(occurrence.key(), occurrence);
      if (occurrence.planned() instanceof PrescribedSession session) {
        planned.put(occurrence.key(), SessionContent.planned(session));
      }
    }
    Map<OccurrenceKey, SessionContent> contents = new HashMap<>(planned);
    for (Adjustment adjustment : accepted) {
      if (adjustment instanceof SessionExchange exchange) {
        // Each side takes the other's Plan content, whatever its Session type became.
        SessionOccurrence target = byKey.get(exchange.target().key());
        SessionOccurrence partner = byKey.get(exchange.partner().key());
        contents.put(target.key(), takenFrom(partner, target.start(), history, planned));
        contents.put(partner.key(), takenFrom(target, partner.start(), history, planned));
      }
    }
    for (Adjustment adjustment : accepted) {
      switch (adjustment) {
        case Cut cut ->
            contents.computeIfPresent(
                cut.target().key(),
                (k, content) -> content.withPrescription(cut.applyTo(content.prescription())));
        case SessionExchange exchange -> {
          // Already applied: exchanges come before cuts.
        }
      }
    }
    return contents;
  }

  /**
   * The content an occurrence starting at {@code start} takes from its exchange partner {@code
   * from}: that Session as planned in the version in force at {@code start}, so that a later edit
   * of the partner does not rewrite it (ADR 0006); the partner occurrence's own content when that
   * version plans no such non-fixed Session.
   */
  private static SessionContent takenFrom(
      SessionOccurrence from,
      LocalDateTime start,
      PlanHistory history,
      Map<OccurrenceKey, SessionContent> planned) {
    return history
        .sessionAt(from.planned().id(), start)
        .filter(PrescribedSession.class::isInstance)
        .map(session -> SessionContent.planned((PrescribedSession) session))
        .orElse(planned.get(from.key()));
  }

  private static List<Adjustment> withStatus(
      List<DecidedAdjustment> decided, DecidedAdjustment.Status status) {
    return decided.stream()
        .filter(d -> d.status() == status)
        .map(DecidedAdjustment::adjustment)
        .toList();
  }
}
