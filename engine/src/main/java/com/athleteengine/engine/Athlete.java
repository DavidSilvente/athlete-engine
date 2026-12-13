package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/**
 * A person who trains in two or more Disciplines, follows a Plan and owns their Rule settings and
 * Discipline priority.
 */
public record Athlete(
    String name, Plan plan, RuleSettings ruleSettings, DisciplinePriority disciplinePriority) {
  public Athlete {
    requireNonNull(name);
    requireNonNull(plan);
    requireNonNull(ruleSettings);
    requireNonNull(disciplinePriority);
  }
}
