package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDateTime;

/** The Plan as the Athlete left it at {@code appliesFrom}, in force until the next edit. */
public record PlanVersion(LocalDateTime appliesFrom, Plan plan) {
  public PlanVersion {
    requireNonNull(appliesFrom);
    requireNonNull(plan);
  }
}
