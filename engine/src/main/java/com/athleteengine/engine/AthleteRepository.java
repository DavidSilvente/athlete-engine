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

  /** Every Discipline the Athlete has, ranked or not, by name ignoring case. */
  List<Discipline> disciplines(AthleteId athlete);

  /**
   * Replaces the Athlete's Discipline priority with {@code priority}: the Disciplines it ranks, in
   * its order, and every other one of theirs unranked. It applies to every Evaluation from then on.
   * Names are compared ignoring case.
   *
   * @throws IllegalArgumentException when it ranks a Discipline the Athlete does not have, or one
   *     twice in different cases; the ranking stays as it was
   */
  void rankDisciplines(AthleteId athlete, DisciplinePriority priority);

  /** Every Session type the Athlete has defined, with its Demand profile. */
  List<SessionType> sessionTypes(AthleteId athlete);

  /**
   * Defines {@code type}, with its Demand profile, for the Athlete, and its Discipline too when the
   * Athlete has none of that name; a new Discipline is left out of the Discipline priority. Names
   * are compared ignoring case: naming an existing Discipline or Session type in another case means
   * the existing one, whose spelling is kept. Does nothing when the Athlete already has {@code
   * type}.
   *
   * @return the Athlete's Session type, as spelled where it was first defined
   * @throws IllegalArgumentException when the Athlete already has a Session type of that name in
   *     that Discipline, with another Demand profile
   */
  SessionType defineSessionType(AthleteId athlete, SessionType type);
}
