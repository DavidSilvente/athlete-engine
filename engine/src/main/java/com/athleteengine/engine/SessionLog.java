package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.util.Optional;

/**
 * What the Athlete logs for a Session occurrence they did: effort (CR-10), minutes and, when not
 * known in advance, its Session type.
 */
public record SessionLog(int effort, int minutes, Optional<SessionType> type) {
  public SessionLog {
    requireNonNull(type);
  }
}
