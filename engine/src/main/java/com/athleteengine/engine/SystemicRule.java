package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import java.util.List;
import java.util.Optional;

/**
 * R3: a hard Session with systemic = high and effort at or above the systemic threshold cuts the
 * intensity of the whole planned Session, whatever its own Demand profile.
 */
final class SystemicRule {

  Optional<Adjustment> evaluate(
      SessionOccurrence target, List<RecentSession> hard, RuleSettings settings) {
    if (!settings.allows(Axis.SYSTEMIC, Lever.CUT_INTENSITY)) {
      return Optional.empty();
    }
    Optional<RecentSession> trigger =
        hard.stream()
            .filter(s -> s.type().demandProfile().systemic() == Level.HIGH)
            .filter(s -> s.effort() >= settings.systemicEffortThreshold())
            .findFirst();
    if (trigger.isEmpty()) {
      return Optional.empty();
    }
    PrescribedSession planned = (PrescribedSession) target.planned();
    return Optional.of(
        new IntensityCut(
            target,
            planned
                .prescription()
                .withIntensityCut(settings.addedRepsInReserve(), settings.loadCut()),
            AdjustmentRule.R3_SYSTEMIC,
            trigger.get().describe()
                + " was systemically hard: cut the intensity of "
                + planned.type().displayName()
                + "."));
  }
}
