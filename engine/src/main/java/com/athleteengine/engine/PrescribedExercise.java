package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/**
 * One exercise of a Prescription: sets at a target intensity, as reps in reserve or as a percentage
 * of the one-rep max.
 */
public record PrescribedExercise(String name, BodyRegion region, int sets, Intensity intensity) {
  public PrescribedExercise {
    requireNonNull(name);
    requireNonNull(region);
    requireNonNull(intensity);
    if (sets < 1) {
      throw new IllegalArgumentException("sets must be at least 1: " + sets);
    }
  }

  public PrescribedExercise withSets(int newSets) {
    return new PrescribedExercise(name, region, newSets, intensity);
  }

  public PrescribedExercise withIntensity(Intensity newIntensity) {
    return new PrescribedExercise(name, region, sets, newIntensity);
  }
}
