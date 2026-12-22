package com.athleteengine.engine;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every version of the Plan, each applying from an instant (ADR 0006). The version in force at an
 * instant is the latest one applying from at or before it; before the first one nothing was
 * planned. Session ids are stable across versions: the same id is the same Session.
 */
public record PlanHistory(List<PlanVersion> versions) {
  public PlanHistory {
    versions = versions.stream().sorted(Comparator.comparing(PlanVersion::appliesFrom)).toList();
    var instants = new HashSet<LocalDateTime>();
    for (PlanVersion version : versions) {
      if (!instants.add(version.appliesFrom())) {
        throw new IllegalArgumentException("two plan versions apply from " + version.appliesFrom());
      }
    }
  }

  /** The version in force at {@code instant}; empty before the first version. */
  Optional<PlanVersion> inForceAt(LocalDateTime instant) {
    PlanVersion inForce = null;
    for (PlanVersion version : versions) {
      if (version.appliesFrom().isAfter(instant)) {
        break;
      }
      inForce = version;
    }
    return Optional.ofNullable(inForce);
  }

  /** The Session with {@code id} as planned in the version in force at {@code instant}. */
  Optional<PlannedSession> sessionAt(String id, LocalDateTime instant) {
    return inForceAt(instant).flatMap(version -> version.plan().session(id));
  }

  /**
   * The occurrence {@code key} as the version in force at {@code instant} plans it; empty when that
   * version does not plan its Session on that day. An Adjustment is proposed before its occurrences
   * start, from the version then in force, so this rebuilds the occurrences of a stored proposal
   * from the instant it was proposed.
   */
  public Optional<SessionOccurrence> occurrencePlannedAt(OccurrenceKey key, LocalDateTime instant) {
    return sessionAt(key.plannedSessionId(), instant)
        .filter(planned -> planned.day() == key.date().getDayOfWeek())
        .map(planned -> new SessionOccurrence(key.date(), planned));
  }

  /** Whether some version plans a Session with {@code id}. */
  boolean everPlanned(String id) {
    return versions.stream().anyMatch(version -> version.plan().session(id).isPresent());
  }

  /**
   * The occurrences dated from {@code from} (inclusive) to {@code to} (exclusive), ordered by
   * start, each built from the version in force at its start (ADR 0006). A Session whose time moved
   * on the day of the edit could occur twice that day; only the earlier occurrence exists, so that
   * the past is not rewritten.
   */
  public List<SessionOccurrence> occurrencesBetween(LocalDate from, LocalDate to) {
    Map<OccurrenceKey, SessionOccurrence> byKey = new HashMap<>();
    for (LocalDate date = from; date.isBefore(to); date = date.plusDays(1)) {
      for (PlanVersion version : versions) {
        for (PlannedSession planned : version.plan().sessions()) {
          if (planned.day() != date.getDayOfWeek()) {
            continue;
          }
          SessionOccurrence occurrence = new SessionOccurrence(date, planned);
          if (inForceAt(occurrence.start()).equals(Optional.of(version))) {
            byKey.merge(
                occurrence.key(), occurrence, (a, b) -> a.start().isAfter(b.start()) ? b : a);
          }
        }
      }
    }
    return byKey.values().stream().sorted(Comparator.comparing(SessionOccurrence::start)).toList();
  }
}
