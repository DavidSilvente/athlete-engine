package com.athleteengine.engine;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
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

  /** Whether some version plans a Session with {@code id}. */
  boolean everPlanned(String id) {
    return versions.stream().anyMatch(version -> version.plan().session(id).isPresent());
  }
}
