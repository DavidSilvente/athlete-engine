package com.athleteengine.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class VolumeCutSizeTest {

  @Test
  void aCutRemovingNoSetsIsRejected() {
    assertThatIllegalArgumentException().isThrownBy(() -> new VolumeCutSize(new Fraction(0, 3)));
  }

  @Test
  void aCutRemovingEverySetIsRejected() {
    assertThatIllegalArgumentException().isThrownBy(() -> new VolumeCutSize(new Fraction(3, 3)));
  }

  @Test
  void aCutRemovingAThirdOfSetsIsAccepted() {
    assertThat(new VolumeCutSize(new Fraction(1, 3)).setsCut()).isEqualTo(new Fraction(1, 3));
  }
}
