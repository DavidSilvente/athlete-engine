package com.athleteengine.engine;

import java.util.List;

/** The exercises, sets and target intensity planned for a non-fixed Session. */
public record Prescription(List<PrescribedExercise> exercises) {
  public Prescription {
    exercises = List.copyOf(exercises);
  }
}
