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

  /**
   * Defines {@code type}, with its Demand profile, for the Athlete, and its Discipline too when the
   * Athlete has none of that name; a new Discipline is left out of the Discipline priority. Does
   * nothing when the Athlete already has {@code type}.
   *
   * @throws IllegalArgumentException when the Athlete already has a Session type of that name in
   *     that Discipline, with another Demand profile
   */
  void defineSessionType(AthleteId athlete, SessionType type);
}
