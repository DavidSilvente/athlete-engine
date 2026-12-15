package com.athleteengine.engine;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/** The Monday-to-Sunday week of Sessions the Athlete intends to do, repeated every week. */
public record Plan(List<PlannedSession> sessions) {
  public Plan {
    sessions = List.copyOf(sessions);
    var ids = new HashSet<String>();
    for (PlannedSession session : sessions) {
      if (!ids.add(session.id())) {
        throw new IllegalArgumentException("duplicate planned session id: " + session.id());
      }
    }
  }

  /** The Session with {@code id}, if this Plan has one. */
  Optional<PlannedSession> session(String id) {
    return sessions.stream().filter(session -> session.id().equals(id)).findFirst();
  }
}
