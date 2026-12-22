package com.athleteengine.web;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.WeekStats;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Whether the engine is right, week by week, newest first: the acceptance rate of its Adjustments
 * and the adherence to the Plan so far.
 */
@Controller
class StatsController {

  private final AthleteRepository athletes;
  private final Logbook logbook;
  private final Clock clock;

  StatsController(AthleteRepository athletes, Logbook logbook, Clock clock) {
    this.athletes = athletes;
    this.logbook = logbook;
    this.clock = clock;
  }

  @GetMapping("/stats")
  String stats(Model model) {
    model.addAttribute(
        "weeks",
        logbook.weeklyStats(athletes.soleAthlete(), LocalDateTime.now(clock)).stream()
            .map(StatsController::week)
            .toList());
    return "stats";
  }

  private static WeekView week(WeekStats week) {
    return new WeekView(
        Labels.day(week.monday()),
        week.adherence().isPresent()
            ? week.completed()
                + " of "
                + week.planned()
                + " completed ("
                + percent(week.adherence().getAsDouble())
                + ")"
            : "Nothing planned so far",
        week.acceptanceRate().isPresent()
            ? week.accepted()
                + " of "
                + (week.accepted() + week.rejected())
                + " accepted ("
                + percent(week.acceptanceRate().getAsDouble())
                + ")"
            : "No Adjustments decided");
  }

  /** E.g. "67%". */
  private static String percent(double share) {
    return Math.round(share * 100) + "%";
  }

  /**
   * @param adherence e.g. "3 of 4 completed (75%)"
   * @param acceptance e.g. "1 of 2 accepted (50%)"
   */
  record WeekView(String monday, String adherence, String acceptance) {}
}
