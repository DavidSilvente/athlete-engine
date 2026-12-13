package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import com.athleteengine.engine.DemandProfile.Axis;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An Athlete's parameters for the shared Adjustment rules.
 *
 * @param activeRules rules that may fire
 * @param hardEffortThreshold minimum CR-10 effort for a Session to count as hard
 * @param priorityHardEffortThreshold the hard threshold instead, when the planned Session's
 *     Discipline outranks the recent Session's in the Discipline priority
 * @param systemicEffortThreshold minimum CR-10 effort of a hard Session for R3 to fire
 * @param lookBackWindow how far back a Session counts as recent
 * @param leversByAxis Levers each demand axis allows; each rule decides which it tries first
 * @param volumeCut share of sets removed by the cut-volume Lever
 * @param addedRepsInReserve reps in reserve the cut-intensity Lever adds to RIR-based exercises
 * @param loadCut share of load the cut-intensity Lever removes from %-of-1RM-based exercises
 */
public record RuleSettings(
    Set<AdjustmentRule> activeRules,
    int hardEffortThreshold,
    int priorityHardEffortThreshold,
    int systemicEffortThreshold,
    Duration lookBackWindow,
    Map<Axis, Set<Lever>> leversByAxis,
    Fraction volumeCut,
    int addedRepsInReserve,
    Fraction loadCut) {

  public RuleSettings {
    activeRules = Set.copyOf(activeRules);
    leversByAxis = Map.copyOf(leversByAxis);
    requireNonNull(lookBackWindow);
    requireNonNull(volumeCut);
    requireNonNull(loadCut);
    for (int threshold :
        List.of(hardEffortThreshold, priorityHardEffortThreshold, systemicEffortThreshold)) {
      if (threshold < 0 || threshold > 10) {
        throw new IllegalArgumentException(
            "effort threshold must be on the CR-10 scale: " + threshold);
      }
    }
    if (loadCut.numerator() == loadCut.denominator()) {
      throw new IllegalArgumentException("loadCut must leave some load: " + loadCut);
    }
    if (addedRepsInReserve < 1) {
      throw new IllegalArgumentException(
          "addedRepsInReserve must be at least 1: " + addedRepsInReserve);
    }
  }

  /** The founder's values seeded for the MVP (PRD #1). */
  public static RuleSettings founderDefaults() {
    return new RuleSettings(
        EnumSet.allOf(AdjustmentRule.class),
        7,
        8,
        8,
        Duration.ofHours(24),
        Map.of(
            Axis.SYSTEMIC, EnumSet.of(Lever.CUT_INTENSITY),
            Axis.LOWER_BODY, EnumSet.of(Lever.EXCHANGE, Lever.CUT_VOLUME),
            Axis.UPPER_BODY_IMPACT, EnumSet.of(Lever.CUT_VOLUME)),
        new Fraction(1, 3),
        2,
        new Fraction(1, 10));
  }

  public RuleSettings withActiveRules(Set<AdjustmentRule> newActiveRules) {
    return new RuleSettings(
        newActiveRules,
        hardEffortThreshold,
        priorityHardEffortThreshold,
        systemicEffortThreshold,
        lookBackWindow,
        leversByAxis,
        volumeCut,
        addedRepsInReserve,
        loadCut);
  }

  public RuleSettings withLookBackWindow(Duration newLookBackWindow) {
    return new RuleSettings(
        activeRules,
        hardEffortThreshold,
        priorityHardEffortThreshold,
        systemicEffortThreshold,
        newLookBackWindow,
        leversByAxis,
        volumeCut,
        addedRepsInReserve,
        loadCut);
  }

  public RuleSettings withHardEffortThreshold(int newHardEffortThreshold) {
    return new RuleSettings(
        activeRules,
        newHardEffortThreshold,
        priorityHardEffortThreshold,
        systemicEffortThreshold,
        lookBackWindow,
        leversByAxis,
        volumeCut,
        addedRepsInReserve,
        loadCut);
  }

  public RuleSettings withLeversByAxis(Map<Axis, Set<Lever>> newLeversByAxis) {
    return new RuleSettings(
        activeRules,
        hardEffortThreshold,
        priorityHardEffortThreshold,
        systemicEffortThreshold,
        lookBackWindow,
        newLeversByAxis,
        volumeCut,
        addedRepsInReserve,
        loadCut);
  }

  public boolean allows(Axis axis, Lever lever) {
    return leversByAxis.getOrDefault(axis, Set.of()).contains(lever);
  }
}
