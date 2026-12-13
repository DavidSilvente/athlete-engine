package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import java.util.List;
import java.util.Optional;

/**
 * R2: a hard Session with upper/impact = high, followed by a planned Session with upper/impact =
 * high, cuts the volume of its upper-body exercises. Unlike R1 it never exchanges.
 */
final class UpperBodyClashRule {

  Optional<Adjustment> evaluate(
      SessionOccurrence target, List<RecentSession> hard, RuleSettings settings) {
    PrescribedSession planned = (PrescribedSession) target.planned();
    if (planned.type().demandProfile().upperBodyImpact() != Level.HIGH
        || !settings.allows(Axis.UPPER_BODY_IMPACT, Lever.CUT_VOLUME)) {
      return Optional.empty();
    }
    Optional<RecentSession> trigger =
        hard.stream()
            .filter(s -> s.type().demandProfile().upperBodyImpact() == Level.HIGH)
            .findFirst();
    if (trigger.isEmpty()) {
      return Optional.empty();
    }
    Prescription adjusted =
        planned.prescription().withSetsCut(BodyRegion.UPPER_BODY, settings.volumeCut());
    // A cut that changes no exercise's sets is no Adjustment at all.
    if (adjusted.equals(planned.prescription())) {
      return Optional.empty();
    }
    return Optional.of(
        new VolumeCut(
            target,
            adjusted,
            AdjustmentRule.R2_UPPER_BODY_CLASH,
            trigger.get().describe()
                + " loaded the upper body, and "
                + planned.type().displayName()
                + " loads it too: cut upper-body sets."));
  }
}
