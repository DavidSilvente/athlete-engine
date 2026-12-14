package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import java.util.Optional;

/**
 * R3: a hard Session with systemic = high and effort at or above the systemic threshold cuts the
 * intensity of the whole planned Session, whatever its own Demand profile.
 */
final class SystemicRule implements Rule {

  @Override
  public AdjustmentRule id() {
    return AdjustmentRule.R3_SYSTEMIC;
  }

  @Override
  public Optional<Adjustment> evaluate(RuleContext context) {
    RuleSettings settings = context.settings();
    if (!settings.allows(Axis.SYSTEMIC, Lever.CUT_INTENSITY)) {
      return Optional.empty();
    }
    return context.hard().stream()
        .filter(s -> s.effort() >= settings.systemicEffortThreshold())
        .filter(s -> s.type().demandProfile().level(Axis.SYSTEMIC) == Level.HIGH)
        .findFirst()
        .flatMap(trigger ->
            context
                .intensityCut()
                .map(adjusted ->
                    new IntensityCut(
                        context.target(),
                        settings.intensityCut(),
                        adjusted,
                        id(),
                        trigger.describe()
                            + " was systemically hard: cut the intensity of "
                            + context.content().type().displayName()
                            + ".")));
  }
}
