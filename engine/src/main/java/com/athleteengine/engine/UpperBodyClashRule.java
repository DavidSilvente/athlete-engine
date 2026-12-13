package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Axis;
import java.util.Optional;

/**
 * R2: a hard Session with upper/impact = high, followed by a planned Session with upper/impact =
 * high, cuts the volume of its upper-body exercises. Unlike R1 it never exchanges.
 */
final class UpperBodyClashRule implements Rule {

  @Override
  public AdjustmentRule id() {
    return AdjustmentRule.R2_UPPER_BODY_CLASH;
  }

  @Override
  public Optional<Adjustment> evaluate(RuleContext context) {
    if (!context.targetLoadsHigh(Axis.UPPER_BODY_IMPACT)
        || !context.settings().allows(Axis.UPPER_BODY_IMPACT, Lever.CUT_VOLUME)) {
      return Optional.empty();
    }
    return context
        .firstHardHighOn(Axis.UPPER_BODY_IMPACT)
        .flatMap(trigger ->
            context
                .setsCut(BodyRegion.UPPER_BODY)
                .map(adjusted ->
                    new VolumeCut(
                        context.target(),
                        BodyRegion.UPPER_BODY,
                        context.settings().volumeCut(),
                        adjusted,
                        id(),
                        trigger.describe()
                            + " loaded the upper body, and "
                            + context.content().type().displayName()
                            + " loads it too: cut upper-body sets.")));
  }
}
