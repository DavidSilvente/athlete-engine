package com.athleteengine.engine;

import java.util.List;

/** The exercises, sets and target intensity planned for a non-fixed Session. */
public record Prescription(List<PrescribedExercise> exercises) {
  public Prescription {
    exercises = List.copyOf(exercises);
  }

  /**
   * Every exercise gets easier: {@code addedRepsInReserve} more reps in reserve, or {@code loadCut}
   * off its percentage of the one-rep max.
   */
  Prescription withIntensityCut(int addedRepsInReserve, Fraction loadCut) {
    return new Prescription(
        exercises.stream()
            .map(exercise ->
                exercise.withIntensity(exercise.intensity().cut(addedRepsInReserve, loadCut)))
            .toList());
  }

  /**
   * Each exercise of {@code region} keeps {@code max(1, ⌊sets × (1 − cut)⌋)} sets; with a ⅓ cut, 4
   * → 2 and 2 → 1. Other exercises are unchanged.
   */
  Prescription withSetsCut(BodyRegion region, Fraction cut) {
    return new Prescription(
        exercises.stream()
            .map(exercise ->
                exercise.region() == region
                    ? exercise.withSets(Math.max(1, cut.flooredRemainderOf(exercise.sets())))
                    : exercise)
            .toList());
  }
}
