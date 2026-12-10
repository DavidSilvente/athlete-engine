package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/** The kind of Session within a Discipline (e.g. Boxing · Sparring), with its Demand profile. */
public record SessionType(Discipline discipline, String name, DemandProfile demandProfile) {
  public SessionType {
    requireNonNull(discipline);
    requireNonNull(name);
    requireNonNull(demandProfile);
  }

  /** E.g. "Boxing · Sparring". */
  public String displayName() {
    return discipline.name() + " · " + name;
  }
}
