package com.athleteengine.web;

import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.SessionType;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The new Session type as entered: its Discipline, name and the level of each demand axis, by
 * {@link Level} name. A null field shows empty.
 */
public record NewSessionTypeForm(
    String discipline, String name, String systemic, String lowerBody, String upperBodyImpact) {

  static final NewSessionTypeForm EMPTY = new NewSessionTypeForm(null, null, null, null, null);

  /**
   * The Session type it defines.
   *
   * @throws IllegalArgumentException with the message for the Athlete, when it does not define one
   */
  SessionType sessionType() {
    return new SessionType(new Discipline(stripped(discipline)), stripped(name), demandProfile());
  }

  /** Whether none of its fields was filled in. */
  public boolean isBlank() {
    return Stream.of(discipline, name, systemic, lowerBody, upperBodyImpact)
        .allMatch(field -> field == null || field.isBlank());
  }

  private DemandProfile demandProfile() {
    Optional<Level> systemicLevel = level(systemic);
    Optional<Level> lowerBodyLevel = level(lowerBody);
    Optional<Level> upperBodyImpactLevel = level(upperBodyImpact);
    if (systemicLevel.isEmpty() || lowerBodyLevel.isEmpty() || upperBodyImpactLevel.isEmpty()) {
      throw new IllegalArgumentException(
          "Choose the Demand profile: low, medium or high on each axis.");
    }
    return new DemandProfile(systemicLevel.get(), lowerBodyLevel.get(), upperBodyImpactLevel.get());
  }

  private static String stripped(String text) {
    return text == null ? "" : text.strip();
  }

  private static Optional<Level> level(String text) {
    return Arrays.stream(Level.values()).filter(level -> level.name().equals(text)).findFirst();
  }
}
