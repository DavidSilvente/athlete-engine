package com.athleteengine;

import com.athleteengine.engine.AdjustmentEngine;
import com.athleteengine.engine.AdjustmentRepository;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.SkippedSessionRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The framework-free engine, wired to the persistence adapter's ports (ADR 0003). */
@Configuration(proxyBeanMethods = false)
class EngineConfiguration {

  @Bean
  Logbook logbook(
      AthleteRepository athletes,
      PlanRepository plans,
      LoggedSessionRepository logs,
      SkippedSessionRepository skips,
      AdjustmentRepository adjustments) {
    return new Logbook(athletes, plans, logs, skips, adjustments, new AdjustmentEngine());
  }
}
