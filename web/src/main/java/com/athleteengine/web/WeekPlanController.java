package com.athleteengine.web;

import static java.time.temporal.TemporalAdjusters.previousOrSame;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Evaluation;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.SessionContent;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.engine.SessionType;
import com.athleteengine.web.Labels.ExerciseView;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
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

  private static final DateTimeFormatter GREETING =
      DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH);
  private static final DateTimeFormatter WEEKDAY =
      DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH);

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

  @GetMapping("/")
  String home(Model model) {
    AthleteId athlete = athletes.soleAthlete();
    LocalDateTime now = LocalDateTime.now(clock);
    LocalDate today = now.toLocalDate();
    LocalDate monday = today.with(previousOrSame(DayOfWeek.MONDAY));
    Evaluation week = logbook.evaluate(athlete, now);
    List<SessionOccurrence> occurrences =
        plans.history(athlete).occurrencesBetween(monday, monday.plusWeeks(2));
    List<DayView> days = days(athlete, week, occurrences, monday);
    int todayIndex = today.getDayOfWeek().getValue() - 1;

    model.addAttribute("greeting", GREETING.format(today));
    model.addAttribute(
        "next",
        occurrences.stream()
            .filter(occurrence -> occurrence.start().isAfter(now))
            .filter(occurrence -> !logbook.isSkipped(athlete, occurrence.key()))
            .min(Comparator.comparing(SessionOccurrence::start))
            .map(occurrence -> next(occurrence, week, today))
            .orElse(null));
    model.addAttribute("decision", decision(week).orElse(null));
    model.addAttribute("strip", days);
    model.addAttribute("today", days.get(todayIndex));
    model.addAttribute(
        "coming",
        days.subList(todayIndex + 1, days.size()).stream()
            .filter(day -> !day.sessions().isEmpty())
            .toList());
    model.addAttribute(
        "adherence",
        logbook.weeklyStats(athlete, now).stream()
            .filter(stats -> stats.monday().equals(monday) && stats.planned() > 0)
            .findFirst()
            .map(stats -> "adherence " + stats.completed() + " of " + stats.planned())
            .orElse("nothing planned so far"));
    return "home";
  }

  private static NextView next(SessionOccurrence occurrence, Evaluation week, LocalDate today) {
    LocalDate date = occurrence.date();
    String day =
        date.equals(today)
            ? "Today"
            : date.equals(today.plusDays(1)) ? "Tomorrow" : Labels.day(date);
    String title = Labels.title(occurrence.planned(), week.effectiveContent(occurrence.key()));
    return new NextView(
        Labels.path(occurrence.key()), day + ": " + title + " at " + occurrence.planned().time());
  }

  /** What the Athlete has pending: Sessions to log first, otherwise Adjustments to decide. */
  private static Optional<DecisionView> decision(Evaluation week) {
    Optional<DecisionView> logFirst = logFirst(week);
    if (logFirst.isPresent()) {
      return logFirst;
    }
    return week.adjustments().stream()
        .findFirst()
        .map(adjustment -> {
          SessionOccurrence first = adjustment.occurrences().getFirst();
          return new DecisionView(
              count(week.adjustments().size(), "Adjustment") + " to decide",
              Labels.lever(adjustment)
                  + ": "
                  + Labels.day(first.date())
                  + " "
                  + Labels.title(first.planned(), week.effectiveContent(first.key())),
              Labels.path(first.key()),
              "Review");
        });
  }

  /** The Sessions to log before the engine proposes anything, if any is missing. */
  static Optional<DecisionView> logFirst(Evaluation week) {
    int missing = week.missingLogs().size();
    if (missing == 0) {
      return Optional.empty();
    }
    return Optional.of(
        new DecisionView(
            "Log first",
            count(missing, "Session") + " to log before the engine proposes anything",
            week.missingLogs().stream()
                .flatMap(log -> log.unlogged().stream())
                .findFirst()
                .map(occurrence -> Labels.path(occurrence.key()))
                .orElse(null),
            "Log it"));
  }

  private static String count(int number, String noun) {
    return number + " " + noun + (number == 1 ? "" : "s");
  }

  @GetMapping("/plan")
  String plan(Model model) {
    AthleteId athlete = athletes.soleAthlete();
    Evaluation week = logbook.evaluate(athlete, LocalDateTime.now(clock));
    LocalDate monday = LocalDate.now(clock).with(previousOrSame(DayOfWeek.MONDAY));
    List<SessionOccurrence> occurrences =
        plans.history(athlete).occurrencesBetween(monday, monday.plusWeeks(1));
    model.addAttribute("days", days(athlete, week, occurrences, monday));
    return "plan";
  }

  /** The seven days from {@code monday}, each with its occurrences and Unplanned sessions. */
  private List<DayView> days(
      AthleteId athlete, Evaluation week, List<SessionOccurrence> occurrences, LocalDate monday) {
    List<LoggedSession> unplanned =
        logbook.unplannedSessionsBetween(
            athlete, monday.atStartOfDay(), monday.plusWeeks(1).atStartOfDay());
    LocalDate today = LocalDate.now(clock);
    return monday
        .datesUntil(monday.plusWeeks(1))
        .map(date ->
            new DayView(
                date.toString(),
                Labels.day(date),
                WEEKDAY.format(date),
                date.getDayOfMonth(),
                date.equals(today),
                occurrences.stream()
                    .filter(occurrence -> occurrence.date().equals(date))
                    .map(occurrence -> session(athlete, occurrence, week))
                    .toList(),
                unplanned.stream()
                    .filter(logged -> logged.start().toLocalDate().equals(date))
                    .map(WeekPlanController::unplanned)
                    .toList()))
        .toList();
  }

  private SessionView session(AthleteId athlete, SessionOccurrence occurrence, Evaluation week) {
    var planned = occurrence.planned();
    Optional<SessionContent> effective = week.effectiveContent(occurrence.key());
    Optional<LoggedSession> log = logbook.loggedSession(athlete, occurrence.key());
    String status =
        log.isPresent() ? "Logged" : logbook.isSkipped(athlete, occurrence.key()) ? "Skipped" : "";
    boolean proposal = week.adjustments().stream().anyMatch(a -> a.changes(occurrence.key()));
    String chip =
        !status.isEmpty()
            ? status
            : proposal
                ? "Proposal"
                : SessionOccurrenceController.change(planned, effective).isPresent()
                    ? "Adjusted"
                    : "Planned";
    return new SessionView(
        Labels.path(occurrence.key()),
        planned.time().toString(),
        planned.duration().toMinutes(),
        Labels.title(planned, effective),
        Labels.badge(planned, effective),
        planned instanceof FixedSession,
        status,
        chip,
        log.map(SessionOccurrenceController::logged).orElse(null),
        Labels.exercises(planned, effective));
  }

  /** E.g. 08:00 Football · Match, 90 min, effort 8 · load 720. */
  private static UnplannedView unplanned(LoggedSession logged) {
    return new UnplannedView(
        logged.start().toLocalTime().toString(),
        logged.type().map(SessionType::displayName).orElse("Session type not logged"),
        logged.minutes(),
        logged.effort().isPresent()
            ? "effort " + logged.effort().getAsInt() + " · load " + logged.sessionLoad().getAsInt()
            : "effort not logged");
  }

  record NextView(String path, String headline) {}

  /**
   * @param path where to act on it; null when nothing can be logged from a page
   */
  record DecisionView(String title, String line, String path, String action) {}

  record DayView(
      String date,
      String label,
      String weekday,
      int dayOfMonth,
      boolean isToday,
      List<SessionView> sessions,
      List<UnplannedView> unplanned) {}

  record UnplannedView(String time, String title, int minutes, String logged) {}

  /**
   * @param status "Logged", "Skipped" or empty
   * @param chip the status, or else "Proposal", "Adjusted" or "Planned"
   * @param logged what was logged, or null
   */
  record SessionView(
      String path,
      String time,
      long minutes,
      String title,
      String badge,
      boolean fixed,
      String status,
      String chip,
      String logged,
      List<ExerciseView> exercises) {}
}
