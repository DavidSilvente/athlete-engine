package com.athleteengine.engine;

import static com.athleteengine.engine.DemandProfile.Axis.LOWER_BODY;
import static com.athleteengine.engine.DemandProfile.Axis.SYSTEMIC;
import static com.athleteengine.engine.DemandProfile.Axis.UPPER_BODY_IMPACT;
import static com.athleteengine.engine.DemandProfile.Level.HIGH;
import static com.athleteengine.engine.DemandProfile.Level.LOW;
import static com.athleteengine.engine.DemandProfile.Level.MEDIUM;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DemandProfileTest {

  private final DemandProfile profile = new DemandProfile(HIGH, LOW, MEDIUM);

  @Test
  void isHighOnlyOnAnAxisWhoseLevelIsHigh() {
    assertThat(profile.isHighOn(SYSTEMIC)).isTrue();
    assertThat(profile.isHighOn(LOWER_BODY)).isFalse();
    assertThat(profile.isHighOn(UPPER_BODY_IMPACT)).isFalse();
  }

  @Test
  void isLowOnlyOnAnAxisWhoseLevelIsLow() {
    assertThat(profile.isLowOn(LOWER_BODY)).isTrue();
    assertThat(profile.isLowOn(SYSTEMIC)).isFalse();
    assertThat(profile.isLowOn(UPPER_BODY_IMPACT)).isFalse();
  }
}
