package com.athleteengine.web;

import static java.time.temporal.TemporalAdjusters.previousOrSame;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.EvaluatedWeek;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.SessionContent;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.web.Labels.ExerciseView;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * This week's Plan: each Session occurrence from Monday to Sunday, as the Plan version in force at
 * its start has it (ADR 0006) with its Effective content after accepted Adjustments, whether it was
 * logged or skipped, and a link to its page.
 */
@Controller
class WeekPlanController {

  private final AthleteRepository athletes;
  private final PlanRepository plans;
  private final Logbook logbook;
  private final Clock clock;

  WeekPlanController(
      AthleteRepository athletes, PlanRepository plans, Logbook logbook, Clock clock) {
    this.athletes = athletes;
    this.plans = plans;
    this.logbook = logbook;
    this.clock = clock;
  }

  @GetMapping("/plan")
  String plan(Model model) {
    AthleteId athlete = athletes.soleAthlete();
    EvaluatedWeek week = logbook.evaluate(athlete, LocalDateTime.now(clock));
    LocalDate monday = LocalDate.now(clock).with(previousOrSame(DayOfWeek.MONDAY));
    List<SessionOccurrence> occurrences =
        plans.history(athlete).occurrencesBetween(monday, monday.plusWeeks(1));
    model.addAttribute(
        "days",
        monday
            .datesUntil(monday.plusWeeks(1))
            .map(date ->
                new DayView(
                    Labels.day(date),
                    occurrences.stream()
                        .filter(occurrence -> occurrence.date().equals(date))
                        .map(occurrence -> session(athlete, occurrence, week))
                        .toList()))
            .toList());
    return "plan";
  }

  private SessionView session(AthleteId athlete, SessionOccurrence occurrence, EvaluatedWeek week) {
    var planned = occurrence.planned();
    Optional<SessionContent> effective = week.effectiveContent(occurrence.key());
    String status =
        logbook.loggedSession(athlete, occurrence.key()).isPresent()
            ? "Logged"
            : logbook.isSkipped(athlete, occurrence.key()) ? "Skipped" : "";
    return new SessionView(
        Labels.path(occurrence.key()),
        planned.time().toString(),
        planned.duration().toMinutes(),
        Labels.title(planned, effective),
        planned instanceof FixedSession,
        status,
        Labels.exercises(planned, effective));
  }

  record DayView(String label, List<SessionView> sessions) {}

  record SessionView(
      String path,
      String time,
      long minutes,
      String title,
      boolean fixed,
      String status,
      List<ExerciseView> exercises) {}
}
