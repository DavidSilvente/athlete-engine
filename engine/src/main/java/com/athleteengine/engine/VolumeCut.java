package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/** Cut-volume Lever: the target keeps its Session type with fewer sets on some exercises. */
public record VolumeCut(
    SessionOccurrence target, Prescription adjusted, AdjustmentRule rule, String reason)
    implements Adjustment {
  public VolumeCut {
    requireNonNull(target);
    requireNonNull(adjusted);
    requireNonNull(rule);
    requireNonNull(reason);
  }

  @Override
  public Lever lever() {
    return Lever.CUT_VOLUME;
  }
}
