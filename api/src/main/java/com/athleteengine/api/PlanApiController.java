package com.athleteengine.api;

import com.athleteengine.api.DayBodies.DayBody;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.web.HomeViews;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/plan: this week's Plan, Monday to Sunday (docs/api/plan.md). */
@RestController
class PlanApiController {

  private final AthleteRepository athletes;
  private final HomeViews views;
  private final Clock clock;

  PlanApiController(AthleteRepository athletes, HomeViews views, Clock clock) {
    this.athletes = athletes;
    this.views = views;
    this.clock = clock;
  }

  @GetMapping("/api/plan")
  PlanBody plan() {
    return new PlanBody(
        LocalDate.now(clock),
        views.week(athletes.soleAthlete()).stream()
            .map(day -> DayBodies.day(day, day.label()))
            .toList());
  }

  record PlanBody(LocalDate today, List<DayBody> days) {}
}
