package com.athleteengine.engine;

/** Port: every version of an Athlete's Plan (ADR 0006). */
public interface PlanRepository {

  /** Every version saved for {@code athlete}; empty when nothing was ever planned. */
  PlanHistory history(AthleteId athlete);

  /**
   * Adds {@code version} to the Athlete's history. Its Disciplines and Session types must be ones
   * the Athlete has defined.
   *
   * @throws IllegalArgumentException when they are not, or a version already applies from that
   *     instant
   */
  void save(AthleteId athlete, PlanVersion version);
}
