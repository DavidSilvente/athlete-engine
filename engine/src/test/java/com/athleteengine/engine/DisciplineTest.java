package com.athleteengine.engine;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class DisciplineTest {

  @Test
  void aDisciplineNeedsAName() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new Discipline(" "))
        .withMessage("Name the Discipline");
  }
}
