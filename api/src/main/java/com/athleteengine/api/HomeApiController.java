package com.athleteengine.api;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.web.HomeViews;
import com.athleteengine.web.HomeViews.HomeView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/home: what is next and how the body arrives at it (docs/api/session-loop.md). */
@RestController
class HomeApiController {

  private final AthleteRepository athletes;
  private final HomeViews views;

  HomeApiController(AthleteRepository athletes, HomeViews views) {
    this.athletes = athletes;
    this.views = views;
  }

  @GetMapping("/api/home")
  HomeView home() {
    return views.home(athletes.soleAthlete());
  }
}
