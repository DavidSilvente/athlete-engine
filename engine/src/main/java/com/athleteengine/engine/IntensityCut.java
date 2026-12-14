package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/**
 * Cut-intensity Lever: the target keeps its Session type and sets at a lower intensity. Once
 * accepted, it is re-applied as an operation ({@code size}, whole Prescription) over the
 * occurrence's current content; {@code adjusted} is the proposed Prescription, for display only.
 *
 * @param size how much the cut eases each exercise
 */
public record IntensityCut(
    SessionOccurrence target,
    IntensityCutSize size,
    Prescription adjusted,
    AdjustmentRule rule,
    String reason)
    implements Adjustment {
  public IntensityCut {
    requireNonNull(target);
    requireNonNull(size);
    requireNonNull(adjusted);
    requireNonNull(rule);
    requireNonNull(reason);
  }

  @Override
  public Lever lever() {
    return Lever.CUT_INTENSITY;
  }

  /** {@code prescription} with this cut applied. */
  Prescription applyTo(Prescription prescription) {
    return prescription.withIntensityCut(size);
  }
}
