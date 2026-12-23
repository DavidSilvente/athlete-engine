package com.athleteengine.engine;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.athleteengine.engine.DemandProfile.Level;
import org.junit.jupiter.api.Test;

class SessionTypeTest {

  private static final DemandProfile LIGHT = new DemandProfile(Level.LOW, Level.LOW, Level.LOW);

  @Test
  void aDisciplineNeedsAName() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new Discipline(" "))
        .withMessage("Name the Discipline");
  }

  @Test
  void aSessionTypeNeedsAName() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new SessionType(new Discipline("Football"), "", LIGHT))
        .withMessage("Name the Session type");
  }
}
