package com.athleteengine.api;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.web.StatsViews;
import com.athleteengine.web.StatsViews.StatsView;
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
  StatsView stats() {
    return views.stats(athletes.soleAthlete());
  }
}
