package com.athleteengine.engine;

/** The target intensity of an exercise in a Prescription. */
public sealed interface Intensity {

  /** The intensity after the cut-intensity Lever, with the given cut sizes. */
  Intensity cut(int addedRepsInReserve, Fraction loadCut);

  /** Reps left in reserve at the end of each set; more is easier. */
  record RepsInReserve(int reps) implements Intensity {
    public RepsInReserve {
      if (reps < 0) {
        throw new IllegalArgumentException("reps in reserve must not be negative: " + reps);
      }
    }

    @Override
    public Intensity cut(int addedRepsInReserve, Fraction loadCut) {
      return new RepsInReserve(reps + addedRepsInReserve);
    }
  }

  /** Load as a percentage of the one-rep max; less is easier. */
  record PercentOfOneRepMax(double percent) implements Intensity {
    public PercentOfOneRepMax {
      if (!(percent > 0 && percent <= 100)) {
        throw new IllegalArgumentException("percent of 1RM must be in (0, 100]: " + percent);
      }
    }

    /** E.g. 80 % with a 1/10 cut → 72 %. */
    @Override
    public Intensity cut(int addedRepsInReserve, Fraction loadCut) {
      return new PercentOfOneRepMax(loadCut.remainderOf(percent));
    }
  }
}
