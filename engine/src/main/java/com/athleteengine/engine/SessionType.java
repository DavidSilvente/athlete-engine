package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import com.athleteengine.engine.DemandProfile.Axis;

/** The kind of Session within a Discipline (e.g. Boxing · Sparring), with its Demand profile. */
public record SessionType(Discipline discipline, String name, DemandProfile demandProfile) {
  public SessionType {
    requireNonNull(discipline);
    requireNonNull(name);
    requireNonNull(demandProfile);
    if (name.isBlank()) {
      throw new IllegalArgumentException("Name the Session type");
    }
  }

  /** E.g. "Boxing · Sparring". */
  public String displayName() {
    return discipline.name() + " · " + name;
  }

  public boolean isHighOn(Axis axis) {
    return demandProfile.isHighOn(axis);
  }

  public boolean isLowOn(Axis axis) {
    return demandProfile.isLowOn(axis);
  }
}
