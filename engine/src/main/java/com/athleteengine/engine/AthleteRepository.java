package com.athleteengine.engine;

import java.util.List;

/** Port: the Athletes and what each owns besides their Plan and logs. */
public interface AthleteRepository {

  /**
   * The one Athlete of the single-Athlete MVP (ADR 0004).
   *
   * @throws IllegalStateException when there is not exactly one Athlete
   */
  AthleteId soleAthlete();

  RuleSettings ruleSettings(AthleteId athlete);

  DisciplinePriority disciplinePriority(AthleteId athlete);

  /** Every Session type the Athlete has defined, with its Demand profile. */
  List<SessionType> sessionTypes(AthleteId athlete);
}
