package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/**
 * How much the cut-volume Lever removes from an exercise.
 *
 * @param setsCut share of sets removed from each exercise
 */
public record VolumeCutSize(Fraction setsCut) {
  public VolumeCutSize {
    requireNonNull(setsCut);
    if (setsCut.numerator() == 0 || setsCut.numerator() == setsCut.denominator()) {
      throw new IllegalArgumentException("setsCut must remove some sets but not all: " + setsCut);
    }
  }
}
