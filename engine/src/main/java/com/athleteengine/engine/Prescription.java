package com.athleteengine.engine;

import java.util.List;

/** The exercises, sets and target intensity planned for a non-fixed Session. */
public record Prescription(List<PrescribedExercise> exercises) {
  public Prescription {
    exercises = List.copyOf(exercises);
  }

  /** Every exercise gets easier by {@code size}, whichever way its intensity is prescribed. */
  Prescription withIntensityCut(IntensityCutSize size) {
    return new Prescription(
        exercises.stream()
            .map(exercise -> exercise.withIntensity(exercise.intensity().cut(size)))
            .toList());
  }

  /**
   * Each exercise of {@code region} keeps {@code max(1, ⌊sets × (1 − cut)⌋)} sets; with a ⅓ cut, 4
   * → 2 and 2 → 1. Other exercises are unchanged.
   */
  Prescription withSetsCut(BodyRegion region, VolumeCutSize cut) {
    return new Prescription(
        exercises.stream()
            .map(exercise ->
                exercise.region() == region
                    ? exercise.withSets(
                        Math.max(1, cut.setsCut().flooredRemainderOf(exercise.sets())))
                    : exercise)
            .toList());
  }
}
