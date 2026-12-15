package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import com.athleteengine.engine.DemandProfile.Axis;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An Athlete's parameters for the shared Adjustment rules. Build variations with {@link
 * #toBuilder()}.
 *
 * @param activeRules rules that may fire
 * @param hardEffortThreshold minimum CR-10 effort for a Session to count as hard
 * @param priorityHardEffortThreshold the hard threshold instead, when the planned Session's
 *     Discipline outranks the recent Session's in the Discipline priority
 * @param systemicEffortThreshold minimum CR-10 effort of a hard Session for R3 to fire
 * @param lookBackWindow how far back a Session counts as recent; positive and at most 7 days, so
 *     that it always fits inside the span the engine evaluates (last, this and next week): even
 *     evaluating on a Monday at 00:00, the window starts no earlier than last week's Monday, so
 *     every recent Session's occurrence is known and its effective Session type and missing logs
 *     are seen
 * @param leversByAxis Levers each demand axis allows; each rule decides which it tries first
 * @param volumeCut how much the cut-volume Lever removes from each exercise
 * @param intensityCut how much the cut-intensity Lever eases each exercise
 */
public record RuleSettings(
    Set<AdjustmentRule> activeRules,
    int hardEffortThreshold,
    int priorityHardEffortThreshold,
    int systemicEffortThreshold,
    Duration lookBackWindow,
    Map<Axis, Set<Lever>> leversByAxis,
    VolumeCutSize volumeCut,
    IntensityCutSize intensityCut) {

  private static final Duration MAX_LOOK_BACK_WINDOW = Duration.ofDays(7);

  public RuleSettings {
    activeRules = Set.copyOf(activeRules);
    leversByAxis = Map.copyOf(leversByAxis);
    requireNonNull(lookBackWindow);
    if (!lookBackWindow.isPositive() || lookBackWindow.compareTo(MAX_LOOK_BACK_WINDOW) > 0) {
      throw new IllegalArgumentException(
          "look-back window must be positive and at most 7 days: " + lookBackWindow);
    }
    requireNonNull(volumeCut);
    requireNonNull(intensityCut);
    for (int threshold :
        List.of(hardEffortThreshold, priorityHardEffortThreshold, systemicEffortThreshold)) {
      if (threshold < 0 || threshold > 10) {
        throw new IllegalArgumentException(
            "effort threshold must be on the CR-10 scale: " + threshold);
      }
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
        new VolumeCutSize(new Fraction(1, 3)),
        new IntensityCutSize(2, new Fraction(1, 10)));
  }

  public boolean allows(Axis axis, Lever lever) {
    return leversByAxis.getOrDefault(axis, Set.of()).contains(lever);
  }

  /** A Builder starting from these settings, to change only some of them. */
  public Builder toBuilder() {
    return new Builder(this);
  }

  /** Copies Rule settings field by field; {@link #build()} validates the result. */
  public static final class Builder {
    private Set<AdjustmentRule> activeRules;
    private int hardEffortThreshold;
    private int priorityHardEffortThreshold;
    private int systemicEffortThreshold;
    private Duration lookBackWindow;
    private Map<Axis, Set<Lever>> leversByAxis;
    private VolumeCutSize volumeCut;
    private IntensityCutSize intensityCut;

    private Builder(RuleSettings from) {
      activeRules = from.activeRules;
      hardEffortThreshold = from.hardEffortThreshold;
      priorityHardEffortThreshold = from.priorityHardEffortThreshold;
      systemicEffortThreshold = from.systemicEffortThreshold;
      lookBackWindow = from.lookBackWindow;
      leversByAxis = from.leversByAxis;
      volumeCut = from.volumeCut;
      intensityCut = from.intensityCut;
    }

    public Builder activeRules(Set<AdjustmentRule> value) {
      activeRules = value;
      return this;
    }

    public Builder hardEffortThreshold(int value) {
      hardEffortThreshold = value;
      return this;
    }

    public Builder priorityHardEffortThreshold(int value) {
      priorityHardEffortThreshold = value;
      return this;
    }

    public Builder systemicEffortThreshold(int value) {
      systemicEffortThreshold = value;
      return this;
    }

    public Builder lookBackWindow(Duration value) {
      lookBackWindow = value;
      return this;
    }

    public Builder leversByAxis(Map<Axis, Set<Lever>> value) {
      leversByAxis = value;
      return this;
    }

    public Builder volumeCut(VolumeCutSize value) {
      volumeCut = value;
      return this;
    }

    public Builder intensityCut(IntensityCutSize value) {
      intensityCut = value;
      return this;
    }

    public RuleSettings build() {
      return new RuleSettings(
          activeRules,
          hardEffortThreshold,
          priorityHardEffortThreshold,
          systemicEffortThreshold,
          lookBackWindow,
          leversByAxis,
          volumeCut,
          intensityCut);
    }
  }
}
