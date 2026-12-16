package com.athleteengine;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** "Now" in the Athlete's time zone: the Plan's days and times are the Athlete's local ones. */
@Configuration(proxyBeanMethods = false)
class ClockConfiguration {

  @Bean
  Clock clock(@Value("${athlete-engine.time-zone}") ZoneId zone) {
    return Clock.system(zone);
  }
}
