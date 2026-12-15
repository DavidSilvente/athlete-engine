package com.athleteengine.engine;

import java.util.List;

/**
 * A cut Lever (volume or intensity): the target keeps its Session type, and once accepted the cut
 * is re-applied as an operation over the occurrence's current content.
 */
public sealed interface Cut extends Adjustment permits VolumeCut, IntensityCut {

  /** {@code prescription} with this cut applied. */
  Prescription applyTo(Prescription prescription);

  /** Only the target: a cut changes no other occurrence. */
  @Override
  default List<SessionOccurrence> occurrences() {
    return List.of(target());
  }
}
