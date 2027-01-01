package com.athleteengine;

import java.time.Instant;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Thursday 17 December 2026, 10:30 in Madrid, unless a test moves the clock. */
@TestConfiguration(proxyBeanMethods = false)
class AfterThursdayBoxing {
  static final Instant NOW = Instant.parse("2026-12-17T09:30:00Z");

  @Bean
  @Primary
  MovableClock afterThursdayBoxing() {
    return new MovableClock(NOW);
  }
}
