package com.athleteengine.web;

import static java.time.temporal.TemporalAdjusters.previousOrSame;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Evaluation;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.web.HomeViews.HomeView;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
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
  private final PlanRepository plans;
  private final Logbook logbook;
  private final Clock clock;
  private final HomeViews views;

  WeekPlanController(
      AthleteRepository athletes,
      PlanRepository plans,
      Logbook logbook,
      Clock clock,
      HomeViews views) {
    this.athletes = athletes;
    this.plans = plans;
    this.logbook = logbook;
    this.clock = clock;
    this.views = views;
  }

  @GetMapping("/")
  String home(Model model) {
    AthleteId athlete = athletes.soleAthlete();
    HomeView home = views.home(athlete);
    LocalDate monday = home.now().toLocalDate().with(previousOrSame(DayOfWeek.MONDAY));

    model.addAttribute("greeting", home.greeting());
    model.addAttribute("next", home.next());
    model.addAttribute("decision", home.decision());
    model.addAttribute("strip", home.days());
    model.addAttribute("today", home.today());
    model.addAttribute("coming", home.coming());
    model.addAttribute(
        "adherence",
        logbook.weeklyStats(athlete, home.now()).stream()
            .filter(stats -> stats.monday().equals(monday) && stats.planned() > 0)
            .findFirst()
            .map(stats -> "adherence " + stats.completed() + " of " + stats.planned())
            .orElse("nothing planned so far"));
    return "home";
  }

  @GetMapping("/plan")
  String plan(Model model) {
    AthleteId athlete = athletes.soleAthlete();
    Evaluation week = logbook.evaluate(athlete, LocalDateTime.now(clock));
    LocalDate monday = LocalDate.now(clock).with(previousOrSame(DayOfWeek.MONDAY));
    List<SessionOccurrence> occurrences =
        plans.history(athlete).occurrencesBetween(monday, monday.plusWeeks(1));
    model.addAttribute("days", views.days(athlete, week, occurrences, monday));
    return "plan";
  }
}
