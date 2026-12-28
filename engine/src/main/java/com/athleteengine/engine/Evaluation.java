package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The engine's answer: proposed Adjustments, or the logs it needs before it can propose any; and,
 * either way, the Effective content of each non-fixed Session occurrence in last, this and next
 * week, Skipped ones included. Its {@code span} is those three weeks.
 */
public record Evaluation(
    EvaluatedSpan span,
    List<Adjustment> adjustments,
    List<MissingLog> missingLogs,
    Map<OccurrenceKey, SessionContent> effectiveContents,
    Set<OccurrenceKey> reduced,
    Map<OccurrenceKey, Integer> acceptedCounts) {
  public Evaluation {
    requireNonNull(span);
    adjustments = List.copyOf(adjustments);
    missingLogs = List.copyOf(missingLogs);
    effectiveContents = Map.copyOf(effectiveContents);
    reduced = Set.copyOf(reduced);
    acceptedCounts = Map.copyOf(acceptedCounts);
  }

  public List<ManualReduction> choices(OccurrenceKey key) {
    if (reduced.contains(key)) {
      return List.of();
    }
    return effectiveContent(key)
        .map(content -> ManualReduction.choices(key, content, acceptedCounts.getOrDefault(key, 0)))
        .orElse(List.of());
  }

  /**
   * The Effective content of the occurrence {@code key}; empty for a Fixed one or one outside last,
   * this and next week.
   */
  public Optional<SessionContent> effectiveContent(OccurrenceKey key) {
    return Optional.ofNullable(effectiveContents.get(key));
  }
}
