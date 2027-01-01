package com.athleteengine.web;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.web.StatsViews.StatsView;
import com.athleteengine.web.StatsViews.WeekView;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The weekly stats: what to watch out for, where this week's Sessions hit and how much the Athlete
 * trained; then, for earlier weeks, newest first, whether the engine is right: the acceptance rate
 * of its Adjustments and the adherence to the Plan.
 */
@Controller
class StatsController {

  private final AthleteRepository athletes;
  private final StatsViews views;

  StatsController(AthleteRepository athletes, StatsViews views) {
    this.athletes = athletes;
    this.views = views;
  }

  @GetMapping("/stats")
  String stats(Model model) {
    StatsView stats = views.stats(athletes.soleAthlete());
    model.addAttribute("logFirst", stats.logFirst());
    model.addAttribute("alerts", stats.alerts());
    model.addAttribute("earlier", stats.earlier());
    WeekView week = stats.week();
    if (week != null) {
      model.addAttribute("range", week.range());
      model.addAttribute("days", week.days());
      model.addAttribute("areas", week.areas());
      model.addAttribute("hardThreshold", week.hardThreshold());
      model.addAttribute("hardNote", week.hardNote());
      model.addAttribute("training", week.training());
    }
    return "stats";
  }
}
