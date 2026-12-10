package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/** One exercise of a Prescription: sets at a target intensity expressed as reps in reserve. */
public record PrescribedExercise(String name, BodyRegion region, int sets, int repsInReserve) {
  public PrescribedExercise {
    requireNonNull(name);
    requireNonNull(region);
    if (sets < 1) {
      throw new IllegalArgumentException("sets must be at least 1: " + sets);
    }
    if (repsInReserve < 0) {
      throw new IllegalArgumentException("repsInReserve must not be negative: " + repsInReserve);
    }
  }

  public PrescribedExercise withSets(int newSets) {
    return new PrescribedExercise(name, region, newSets, repsInReserve);
  }
}
