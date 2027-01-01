package com.athleteengine.web;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.web.HomeViews.HomeView;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The home page, today first: the next Session occurrence, what is pending to log or decide, today
 * and the rest of the week. And this week's Plan: each Session occurrence from Monday to Sunday, as
 * the Plan version in force at its start has it (ADR 0006) with its Effective content after
 * accepted Adjustments, whether it was logged or skipped, and a link to its page; and the Unplanned
 * sessions logged on each day.
 */
@Controller
class WeekPlanController {

  private final AthleteRepository athletes;
  private final HomeViews views;

  WeekPlanController(AthleteRepository athletes, HomeViews views) {
    this.athletes = athletes;
    this.views = views;
  }

  @GetMapping("/")
  String home(Model model) {
    AthleteId athlete = athletes.soleAthlete();
    HomeView home = views.home(athlete);

    model.addAttribute("greeting", home.greeting());
    model.addAttribute("next", home.next());
    model.addAttribute("decision", home.decision());
    model.addAttribute("strip", home.days());
    model.addAttribute("today", home.today());
    model.addAttribute("coming", home.coming());
    model.addAttribute("adherence", home.adherence());
    return "home";
  }

  @GetMapping("/plan")
  String plan(Model model) {
    model.addAttribute("days", views.week(athletes.soleAthlete()));
    return "plan";
  }
}
