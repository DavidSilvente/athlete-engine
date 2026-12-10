package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import com.athleteengine.engine.DemandProfile.Axis;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * An Athlete's parameters for the shared Adjustment rules.
 *
 * @param activeRules rules that may fire
 * @param hardEffortThreshold minimum CR-10 effort for a Session to count as hard
 * @param lookBackWindow how far back a Session counts as recent
 * @param leversByAxis Levers each demand axis allows; each rule decides which it tries first
 * @param volumeCut share of sets removed by the cut-volume Lever
 */
public record RuleSettings(
    Set<AdjustmentRule> activeRules,
    int hardEffortThreshold,
    Duration lookBackWindow,
    Map<Axis, Set<Lever>> leversByAxis,
    Fraction volumeCut) {

  public RuleSettings {
    activeRules = Set.copyOf(activeRules);
    leversByAxis = Map.copyOf(leversByAxis);
    requireNonNull(lookBackWindow);
    requireNonNull(volumeCut);
  }

  /** The founder's values seeded for the MVP (PRD #1). */
  public static RuleSettings founderDefaults() {
    return new RuleSettings(
        EnumSet.allOf(AdjustmentRule.class),
        7,
        Duration.ofHours(24),
        Map.of(
            Axis.SYSTEMIC, EnumSet.of(Lever.CUT_INTENSITY),
            Axis.LOWER_BODY, EnumSet.of(Lever.EXCHANGE, Lever.CUT_VOLUME),
            Axis.UPPER_BODY_IMPACT, EnumSet.of(Lever.CUT_VOLUME)),
        new Fraction(1, 3));
  }

  public boolean allows(Axis axis, Lever lever) {
    return leversByAxis.getOrDefault(axis, Set.of()).contains(lever);
  }
}
