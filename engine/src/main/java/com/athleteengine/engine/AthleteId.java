package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.util.UUID;

/** Identifies an Athlete to the repositories; the data model is ready for more than one. */
public record AthleteId(UUID value) {
  public AthleteId {
    requireNonNull(value);
  }
}
