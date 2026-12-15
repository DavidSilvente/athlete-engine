package com.athleteengine.engine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Session occurrences around "now" (last, this and next week, despite the name) with their
 * Effective content, and the decided Adjustments on them, so that no Adjustment is repeated. Each
 * non-fixed occurrence's Effective content is derived from the Plan, then accepted exchanges, then
 * accepted cuts re-applied as operations in acceptance order, so that two cuts on one occurrence
 * compose. Decided Adjustments match occurrences by planned Session id and date, and take content
 * only from the Plan, never from the snapshots they carry (ADR 0005).
 */
final class EffectiveWeek {

  private final List<SessionOccurrence> occurrences;
  private final Map<OccurrenceKey, SessionContent> contents;
  private final List<Adjustment> accepted;
  private final List<Adjustment> rejected;

  /**
   * @param occurrences the Plan's occurrences around "now", ordered by start, Skipped ones included
   * @param skipped the Skipped sessions, left out of {@link #occurrences()} but not undoing an
   *     exchange with them
   * @param decided the Adjustments the Athlete decided, accepted ones in acceptance order; each
   *     accepted one involving only non-fixed occurrences among {@code occurrences} (matched by
   *     planned Session id and date), each rejected one targeting one, and no occurrence in two
   *     accepted exchanges
   */
  EffectiveWeek(
      List<SessionOccurrence> occurrences,
      List<SkippedSession> skipped,
      List<DecidedAdjustment> decided) {
    this.occurrences =
        occurrences.stream()
            .filter(occurrence -> skipped.stream().noneMatch(skip -> skip.isOf(occurrence)))
            .toList();
    this.accepted = withStatus(decided, DecidedAdjustment.Status.ACCEPTED);
    this.rejected = withStatus(decided, DecidedAdjustment.Status.REJECTED);
    this.contents = contents(occurrences, accepted);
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

  /** Whether an accepted Adjustment changed {@code occurrence}: an exchange with it, or a cut. */
  boolean isAdjusted(SessionOccurrence occurrence) {
    OccurrenceKey key = occurrence.key();
    return accepted.stream()
        .anyMatch(a ->
            a.target().key().equals(key)
                || (a instanceof SessionExchange exchange && exchange.partner().key().equals(key)));
  }

  /** Whether {@code rule} already has an accepted Adjustment targeting {@code occurrence}. */
  boolean hasAccepted(SessionOccurrence occurrence, AdjustmentRule rule) {
    return accepted.stream()
        .anyMatch(a -> a.target().key().equals(occurrence.key()) && a.rule() == rule);
  }

  /** Whether the Athlete rejected an Adjustment of {@code rule} pulling {@code lever} on it. */
  boolean hasRejected(SessionOccurrence occurrence, AdjustmentRule rule, Lever lever) {
    return rejected.stream()
        .anyMatch(r ->
            r.target().key().equals(occurrence.key()) && r.rule() == rule && r.lever() == lever);
  }

  /** Whether the Athlete already rejected the same Adjustment as {@code proposal}. */
  boolean wasRejected(Adjustment proposal) {
    return rejected.stream().anyMatch(proposal::isSameAs);
  }

  private static Map<OccurrenceKey, SessionContent> contents(
      List<SessionOccurrence> occurrences, List<Adjustment> accepted) {
    Map<OccurrenceKey, SessionContent> planned = new HashMap<>();
    for (SessionOccurrence occurrence : occurrences) {
      if (occurrence.planned() instanceof PrescribedSession session) {
        planned.put(occurrence.key(), SessionContent.planned(session));
      }
    }
    Map<OccurrenceKey, SessionContent> contents = new HashMap<>(planned);
    for (Adjustment adjustment : accepted) {
      if (adjustment instanceof SessionExchange exchange) {
        // Each side takes the other's Plan content, whatever its Session type became.
        OccurrenceKey target = exchange.target().key();
        OccurrenceKey partner = exchange.partner().key();
        contents.put(target, planned.get(partner));
        contents.put(partner, planned.get(target));
      }
    }
    for (Adjustment adjustment : accepted) {
      switch (adjustment) {
        case VolumeCut cut ->
            contents.computeIfPresent(
                cut.target().key(),
                (k, content) -> content.withPrescription(cut.applyTo(content.prescription())));
        case IntensityCut cut ->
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

  private static List<Adjustment> withStatus(
      List<DecidedAdjustment> decided, DecidedAdjustment.Status status) {
    return decided.stream()
        .filter(d -> d.status() == status)
        .map(DecidedAdjustment::adjustment)
        .toList();
  }
}
