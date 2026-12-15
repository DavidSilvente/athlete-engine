package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

/** The qualitative demand a Session type places on each of the three axes. */
public record DemandProfile(Level systemic, Level lowerBody, Level upperBodyImpact) {

  /** Qualitative demand on one axis. */
  public enum Level {
    LOW,
    MEDIUM,
    HIGH
  }

  /** One of the three demand axes. */
  public enum Axis {
    SYSTEMIC,
    LOWER_BODY,
    UPPER_BODY_IMPACT
  }

  public DemandProfile {
    requireNonNull(systemic);
    requireNonNull(lowerBody);
    requireNonNull(upperBodyImpact);
  }

  public Level level(Axis axis) {
    return switch (axis) {
      case SYSTEMIC -> systemic;
      case LOWER_BODY -> lowerBody;
      case UPPER_BODY_IMPACT -> upperBodyImpact;
    };
  }

  public boolean isHighOn(Axis axis) {
    return level(axis) == Level.HIGH;
  }

  public boolean isLowOn(Axis axis) {
    return level(axis) == Level.LOW;
  }
}
