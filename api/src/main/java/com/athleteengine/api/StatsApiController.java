package com.athleteengine.api;

import com.athleteengine.api.HomeApiController.DecisionBody;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.web.StatsViews;
import com.athleteengine.web.StatsViews.StatsView;
import com.athleteengine.web.StatsViews.WeekTotalView;
import com.athleteengine.web.StatsViews.WeekView;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/stats: the weekly stats (docs/api/stats.md). */
@RestController
class StatsApiController {

  private final AthleteRepository athletes;
  private final StatsViews views;

  StatsApiController(AthleteRepository athletes, StatsViews views) {
    this.athletes = athletes;
    this.views = views;
  }

  @GetMapping("/api/stats")
  StatsBody stats() {
    StatsView stats = views.stats(athletes.soleAthlete());
    return new StatsBody(
        stats.logFirst() == null ? null : HomeApiController.decision(stats.logFirst()),
        stats.week(),
        stats.weeks());
  }

  record StatsBody(
      @Nullable DecisionBody logFirst, @Nullable WeekView week, List<WeekTotalView> weeks) {}
}
