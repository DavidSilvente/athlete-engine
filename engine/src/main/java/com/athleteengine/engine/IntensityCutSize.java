package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/**
 * How much the cut-intensity Lever eases an exercise, one size per way of prescribing intensity.
 *
 * @param addedRepsInReserve reps in reserve added to an RIR-based exercise
 * @param loadCut share of load removed from a %-of-1RM-based exercise
 */
public record IntensityCutSize(int addedRepsInReserve, Fraction loadCut) {
  public IntensityCutSize {
    requireNonNull(loadCut);
    if (addedRepsInReserve < 1) {
      throw new IllegalArgumentException(
          "addedRepsInReserve must be at least 1: " + addedRepsInReserve);
    }
    if (loadCut.numerator() == 0 || loadCut.numerator() == loadCut.denominator()) {
      throw new IllegalArgumentException("loadCut must remove some load but not all: " + loadCut);
    }
  }
}
