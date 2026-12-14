package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/**
 * Cut-volume Lever: the target keeps its Session type with fewer sets on the exercises of one Body
 * region. Once accepted, it is re-applied as an operation ({@code region} and {@code size}) over
 * the occurrence's current content; {@code adjusted} is the proposed Prescription, for display
 * only.
 *
 * @param size how much the cut removes from each exercise of {@code region}
 */
public record VolumeCut(
    SessionOccurrence target,
    BodyRegion region,
    VolumeCutSize size,
    Prescription adjusted,
    AdjustmentRule rule,
    String reason)
    implements Adjustment {
  public VolumeCut {
    requireNonNull(target);
    requireNonNull(region);
    requireNonNull(size);
    requireNonNull(adjusted);
    requireNonNull(rule);
    requireNonNull(reason);
  }

  @Override
  public Lever lever() {
    return Lever.CUT_VOLUME;
  }

  /** {@code prescription} with this cut applied. */
  Prescription applyTo(Prescription prescription) {
    return prescription.withSetsCut(region, size);
  }
}
