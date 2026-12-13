package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/** Cut-intensity Lever: the target keeps its Session type and sets at a lower intensity. */
public record IntensityCut(
    SessionOccurrence target, Prescription adjusted, AdjustmentRule rule, String reason)
    implements Adjustment {
  public IntensityCut {
    requireNonNull(target);
    requireNonNull(adjusted);
    requireNonNull(rule);
    requireNonNull(reason);
  }

  @Override
  public Lever lever() {
    return Lever.CUT_INTENSITY;
  }
}
