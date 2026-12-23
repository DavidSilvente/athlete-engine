package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/** A distinct mode of training, such as strength training or boxing. None is privileged. */
public record Discipline(String name) {
  public Discipline {
    requireNonNull(name);
    if (name.isBlank()) {
      throw new IllegalArgumentException("Name the Discipline");
    }
  }
}
