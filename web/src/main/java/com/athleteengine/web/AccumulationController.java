package com.athleteengine.web;

import com.athleteengine.engine.Accumulation;
import com.athleteengine.engine.AdjustmentRepository;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.PlanRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;

@ControllerAdvice(assignableTypes = SessionOccurrenceController.class)
class AccumulationController {

  private final AthleteRepository athletes;
  private final PlanRepository plans;
  private final LoggedSessionRepository logs;
  private final AdjustmentRepository adjustments;
  private final Clock clock;

  AccumulationController(
      AthleteRepository athletes,
      PlanRepository plans,
      LoggedSessionRepository logs,
      AdjustmentRepository adjustments,
      Clock clock) {
    this.athletes = athletes;
    this.plans = plans;
    this.logs = logs;
    this.adjustments = adjustments;
    this.clock = clock;
  }

  @ModelAttribute("accumulation")
  List<Accumulation> evidence(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    LocalDateTime now = LocalDateTime.now(clock);
    if (date.isBefore(now.toLocalDate())) {
      return List.of();
    }
    AthleteId athlete = athletes.soleAthlete();
    LocalDate until = date.plusDays(1);
    return Accumulation.before(
        new OccurrenceKey(sessionId, date),
        now,
        plans.history(athlete),
        logs.startedBetween(athlete, date.minusWeeks(2).atStartOfDay(), until.atStartOfDay()),
        adjustments.decidedTargeting(athlete, Accumulation.decisionsFrom(date), until),
        athletes.ruleSettings(athlete).hardEffortThreshold());
  }
}
