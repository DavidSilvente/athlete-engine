package com.athleteengine.web;

import static java.time.temporal.TemporalAdjusters.previousOrSame;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Intensity;
import com.athleteengine.engine.Intensity.PercentOfOneRepMax;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.PrescribedExercise;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.SessionOccurrence;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Read-only view of this week's Plan: each Session occurrence from Monday to Sunday, as the Plan
 * version in force at its start has it (ADR 0006).
 */
@Controller
class WeekPlanController {

  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

  private final AthleteRepository athletes;
  private final PlanRepository plans;
  private final Clock clock;

  WeekPlanController(AthleteRepository athletes, PlanRepository plans, Clock clock) {
    this.athletes = athletes;
    this.plans = plans;
    this.clock = clock;
  }

  @GetMapping("/plan")
  String plan(Model model) {
    LocalDate monday = LocalDate.now(clock).with(previousOrSame(DayOfWeek.MONDAY));
    List<SessionOccurrence> occurrences =
        plans.history(athletes.soleAthlete()).occurrencesBetween(monday, monday.plusWeeks(1));
    model.addAttribute(
        "days",
        monday
            .datesUntil(monday.plusWeeks(1))
            .map(date ->
                new DayView(
                    DAY.format(date),
                    occurrences.stream()
                        .filter(occurrence -> occurrence.date().equals(date))
                        .map(WeekPlanController::session)
                        .toList()))
            .toList());
    return "plan";
  }

  private static SessionView session(SessionOccurrence occurrence) {
    var planned = occurrence.planned();
    String time = planned.time().toString();
    long minutes = planned.duration().toMinutes();
    return switch (planned) {
      case FixedSession fixed ->
          new SessionView(time, minutes, fixed.discipline().name(), true, List.of());
      case PrescribedSession prescribed ->
          new SessionView(
              time,
              minutes,
              prescribed.type().displayName(),
              false,
              prescribed.prescription().exercises().stream()
                  .map(WeekPlanController::exercise)
                  .toList());
    };
  }

  /** E.g. "Back squat: 4 × 80% 1RM" or "Romanian deadlift: 3 × RIR 2". */
  private static ExerciseView exercise(PrescribedExercise exercise) {
    return new ExerciseView(
        exercise.name(), exercise.sets() + " × " + intensity(exercise.intensity()));
  }

  private static String intensity(Intensity intensity) {
    return switch (intensity) {
      case RepsInReserve rir -> "RIR " + rir.reps();
      case PercentOfOneRepMax percent ->
          BigDecimal.valueOf(percent.percent()).stripTrailingZeros().toPlainString() + "% 1RM";
    };
  }

  record DayView(String label, List<SessionView> sessions) {}

  record SessionView(
      String time, long minutes, String title, boolean fixed, List<ExerciseView> exercises) {}

  record ExerciseView(String name, String dose) {}
}
