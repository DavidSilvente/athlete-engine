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
 * compose.
 */
final class EffectiveWeek {

  private final List<SessionOccurrence> occurrences;
  private final Map<SessionOccurrence, SessionContent> contents;
  private final List<Adjustment> accepted;
  private final List<Adjustment> rejected;

  /**
   * @param occurrences the Plan's occurrences around "now", ordered by start, Skipped ones included
   * @param skipped the Skipped sessions, left out of {@link #occurrences()} but not undoing an
   *     exchange with them
   * @param decided the Adjustments the Athlete decided, accepted ones in acceptance order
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
    return Optional.ofNullable(contents.get(occurrence));
  }

  /** Whether an accepted Adjustment changed {@code occurrence}: an exchange with it, or a cut. */
  boolean isAdjusted(SessionOccurrence occurrence) {
    return accepted.stream()
        .anyMatch(a ->
            a.target().equals(occurrence)
                || (a instanceof SessionExchange exchange
                    && exchange.partner().equals(occurrence)));
  }

  /** Whether {@code rule} already has an accepted Adjustment targeting {@code occurrence}. */
  boolean hasAccepted(SessionOccurrence occurrence, AdjustmentRule rule) {
    return accepted.stream().anyMatch(a -> a.target().equals(occurrence) && a.rule() == rule);
  }

  /** Whether the Athlete rejected an Adjustment of {@code rule} pulling {@code lever} on it. */
  boolean hasRejected(SessionOccurrence occurrence, AdjustmentRule rule, Lever lever) {
    return rejected.stream()
        .anyMatch(r -> r.target().equals(occurrence) && r.rule() == rule && r.lever() == lever);
  }

  /** Whether the Athlete already rejected the same Adjustment as {@code proposal}. */
  boolean wasRejected(Adjustment proposal) {
    return rejected.stream().anyMatch(proposal::isSameAs);
  }

  private static Map<SessionOccurrence, SessionContent> contents(
      List<SessionOccurrence> occurrences, List<Adjustment> accepted) {
    Map<SessionOccurrence, SessionContent> contents = new HashMap<>();
    for (SessionOccurrence occurrence : occurrences) {
      if (occurrence.planned() instanceof PrescribedSession planned) {
        contents.put(occurrence, SessionContent.planned(planned));
      }
    }
    for (Adjustment adjustment : accepted) {
      if (adjustment instanceof SessionExchange exchange) {
        swapIfPresent(contents, exchange.target(), exchange.partner());
      }
    }
    for (Adjustment adjustment : accepted) {
      switch (adjustment) {
        case VolumeCut cut ->
            contents.computeIfPresent(
                cut.target(),
                (k, content) -> content.withPrescription(cut.applyTo(content.prescription())));
        case IntensityCut cut ->
            contents.computeIfPresent(
                cut.target(),
                (k, content) -> content.withPrescription(cut.applyTo(content.prescription())));
        case SessionExchange exchange -> {
          // Already applied: exchanges come before cuts.
        }
      }
    }
    return contents;
  }

  /** Each occurrence takes the other's planned content; one outside the span is left out. */
  private static void swapIfPresent(
      Map<SessionOccurrence, SessionContent> contents,
      SessionOccurrence target,
      SessionOccurrence partner) {
    SessionContent targetContent = SessionContent.planned((PrescribedSession) target.planned());
    SessionContent partnerContent = SessionContent.planned((PrescribedSession) partner.planned());
    contents.replace(target, partnerContent);
    contents.replace(partner, targetContent);
  }

  private static List<Adjustment> withStatus(
      List<DecidedAdjustment> decided, DecidedAdjustment.Status status) {
    return decided.stream()
        .filter(d -> d.status() == status)
        .map(DecidedAdjustment::adjustment)
        .toList();
  }
}
