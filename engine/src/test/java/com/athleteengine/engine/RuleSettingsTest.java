package com.athleteengine.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class RuleSettingsTest {

  @Test
  void aLookBackWindowLongerThanSevenDaysIsInvalidInput() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> withLookBackWindow(Duration.ofDays(7).plusSeconds(1)))
        .withMessageContaining("7 days");
  }

  @Test
  void aLookBackWindowOfExactlySevenDaysIsAccepted() {
    assertThat(withLookBackWindow(Duration.ofDays(7)).lookBackWindow())
        .isEqualTo(Duration.ofDays(7));
  }

  @Test
  void aZeroLookBackWindowIsInvalidInput() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> withLookBackWindow(Duration.ZERO))
        .withMessageContaining("positive");
  }

  @Test
  void aNegativeLookBackWindowIsInvalidInput() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> withLookBackWindow(Duration.ofHours(-1)))
        .withMessageContaining("positive");
  }

  @Test
  void theFounderDefaultsLookBackTwentyFourHours() {
    assertThat(RuleSettings.founderDefaults().lookBackWindow()).isEqualTo(Duration.ofHours(24));
  }

  private static RuleSettings withLookBackWindow(Duration window) {
    return RuleSettings.founderDefaults().toBuilder().lookBackWindow(window).build();
  }
}
