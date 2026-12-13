package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What a Rule sees when it evaluates one target.
 *
 * @param target the non-fixed Session occurrence the Rule may adjust
 * @param hard the recent Sessions that are hard for this target, in chronological order
 * @param occurrences the Plan's occurrences around "now", ordered by start, without Skipped ones
 * @param claimedPartners exchange partners already given to an earlier target in this Evaluation
 * @param settings the Athlete's Rule settings
 */
record RuleContext(
    SessionOccurrence target,
    List<RecentSession> hard,
    List<SessionOccurrence> occurrences,
    Set<SessionOccurrence> claimedPartners,
    RuleSettings settings) {

  RuleContext {
    requireNonNull(target);
    if (!(target.planned() instanceof PrescribedSession)) {
      throw new IllegalArgumentException("only a non-fixed Session can be a target: " + target);
    }
    hard = List.copyOf(hard);
    occurrences = List.copyOf(occurrences);
    claimedPartners = Set.copyOf(claimedPartners);
    requireNonNull(settings);
  }

  PrescribedSession planned() {
    return (PrescribedSession) target.planned();
  }

  /** Whether the target's own Demand profile is high on {@code axis}. */
  boolean targetLoadsHigh(Axis axis) {
    return planned().type().demandProfile().level(axis) == Level.HIGH;
  }

  /** The earliest hard Session that was high on {@code axis}. */
  Optional<RecentSession> firstHardHighOn(Axis axis) {
    return hard.stream()
        .filter(s -> s.type().demandProfile().level(axis) == Level.HIGH)
        .findFirst();
  }

  /**
   * The target's Prescription with the sets of {@code region} cut by the volume-cut size; empty
   * when the cut changes no exercise's sets, since that is no Adjustment at all.
   */
  Optional<Prescription> setsCut(BodyRegion region) {
    Prescription prescription = planned().prescription();
    Prescription adjusted = prescription.withSetsCut(region, settings.volumeCut());
    return adjusted.equals(prescription) ? Optional.empty() : Optional.of(adjusted);
  }

  /**
   * The target's Prescription with every exercise's intensity cut by the intensity-cut size; empty
   * when the cut changes nothing (no exercises), since that is no Adjustment at all.
   */
  Optional<Prescription> intensityCut() {
    Prescription prescription = planned().prescription();
    Prescription adjusted = prescription.withIntensityCut(settings.intensityCut());
    return adjusted.equals(prescription) ? Optional.empty() : Optional.of(adjusted);
  }
}
