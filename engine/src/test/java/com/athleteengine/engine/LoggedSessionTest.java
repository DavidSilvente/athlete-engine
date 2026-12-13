package com.athleteengine.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class LoggedSessionTest {

  @Test
  void sessionLoadIsEffortTimesMinutes() {
    assertThat(loggedSession(60, OptionalInt.of(8)).sessionLoad()).hasValue(480);
  }

  @Test
  void zeroEffortGivesZeroSessionLoad() {
    assertThat(loggedSession(45, OptionalInt.of(0)).sessionLoad()).hasValue(0);
  }

  @Test
  void noEffortGivesNoSessionLoad() {
    assertThat(loggedSession(60, OptionalInt.empty()).sessionLoad()).isEmpty();
  }

  private static LoggedSession loggedSession(int minutes, OptionalInt effort) {
    return new LoggedSession(
        LocalDateTime.of(2026, 1, 1, 9, 0), minutes, Optional.empty(), effort, Optional.empty());
  }
}
