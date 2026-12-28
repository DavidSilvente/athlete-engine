package com.athleteengine;

import com.athleteengine.engine.AdjustmentEngine;
import com.athleteengine.engine.AdjustmentRepository;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.ManualReductionRepository;
import com.athleteengine.engine.PlanEditRepository;
import com.athleteengine.engine.PlanEditor;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.SkippedSessionRepository;
import java.time.Clock;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The framework-free engine, wired to the persistence adapter's ports (ADR 0003). */
@Configuration(proxyBeanMethods = false)
class EngineConfiguration {

  @Bean
  PlanEditor planEditor(AthleteRepository athletes, PlanEditRepository plans, Clock clock) {
    return new PlanEditor(athletes, plans, clock);
  }

  @Bean
  Logbook logbook(
      AthleteRepository athletes,
      PlanRepository plans,
      LoggedSessionRepository logs,
      SkippedSessionRepository skips,
      AdjustmentRepository adjustments,
      ManualReductionRepository reductions) {
    return new Logbook(
        athletes, plans, logs, skips, adjustments, new AdjustmentEngine(), Optional.of(reductions));
  }
}
