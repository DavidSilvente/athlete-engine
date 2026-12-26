package com.athleteengine.web;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.Evaluation;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.engine.WeekStats;
import com.athleteengine.engine.WeekTraining;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The weekly stats: what to watch out for, where this week's Sessions hit and how much the Athlete
 * trained; then, for earlier weeks, newest first, whether the engine is right: the acceptance rate
 * of its Adjustments and the adherence to the Plan. Every number is a count or a sum of logged
 * facts (ADR 0001).
 */
@Controller
class StatsController {

  private static final int TREND_WEEKS = 6;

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
    AthleteId athlete = athletes.soleAthlete();
    LocalDateTime now = LocalDateTime.now(clock);
    Evaluation evaluation = logbook.evaluate(athlete, now);
    model.addAttribute("logFirst", WeekPlanController.logFirst(evaluation).orElse(null));
    model.addAttribute(
        "alerts",
        evaluation.adjustments().stream()
            .map(adjustment -> alert(adjustment, evaluation))
            .toList());

    List<WeekStats> weeks = logbook.weeklyStats(athlete, now);
    model.addAttribute("earlier", weeks.stream().skip(1).map(StatsController::week).toList());
    if (weeks.isEmpty()) {
      return "stats";
    }
    WeekStats current = weeks.getFirst();
    model.addAttribute(
        "range",
        "Week of " + Labels.day(current.monday()) + " · up to " + Labels.day(now.toLocalDate()));
    model.addAttribute(
        "days", Arrays.stream(DayOfWeek.values()).map(StatsController::day).toList());
    model.addAttribute(
        "areas",
        List.of(
            area("Upper body / impact", Axis.UPPER_BODY_IMPACT, current.training()),
            area("Systemic", Axis.SYSTEMIC, current.training()),
            area("Lower body", Axis.LOWER_BODY, current.training())));
    int hardThreshold = athletes.ruleSettings(athlete).hardEffortThreshold();
    model.addAttribute("hardThreshold", hardThreshold);
    model.addAttribute(
        "hardNote",
        "Hard = effort "
            + hardThreshold
            + " or more on a Session type rated High on that area."
            + weeks.stream().skip(1).findFirst().map(StatsController::lastWeekHits).orElse(""));
    model.addAttribute("training", training(weeks));
    return "stats";
  }

  private static AlertView alert(Adjustment adjustment, Evaluation evaluation) {
    SessionOccurrence target = adjustment.target();
    return new AlertView(
        Labels.lever(adjustment)
            + ": "
            + Labels.day(target.date())
            + " "
            + Labels.title(target.planned(), evaluation.effectiveContent(target.key())),
        adjustment.reason(),
        Labels.path(target.key()));
  }

  private static DayHeader day(DayOfWeek day) {
    return new DayHeader(
        day.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
        day.getDisplayName(TextStyle.FULL, Locale.ENGLISH));
  }

  private static AreaView area(String name, Axis axis, WeekTraining training) {
    return new AreaView(
        name,
        Arrays.stream(DayOfWeek.values())
            .map(day ->
                training.strongest(axis, day).map(StatsController::cell).orElse(CellView.EMPTY))
            .toList(),
        training.hardSessions(axis),
        training.moderateSessions(axis));
  }

  private static CellView cell(WeekTraining.Hit hit) {
    return new CellView(
        String.valueOf(hit.effort()), hit.level().name().toLowerCase(Locale.ENGLISH));
  }

  private static String lastWeekHits(WeekStats week) {
    WeekTraining training = week.training();
    return " Last week: upper "
        + training.hardSessions(Axis.UPPER_BODY_IMPACT)
        + ", systemic "
        + training.hardSessions(Axis.SYSTEMIC)
        + ", lower "
        + training.hardSessions(Axis.LOWER_BODY)
        + ".";
  }

  /** How much was trained in the first of {@code weeks}, newest first, against the earlier ones. */
  private static TrainingView training(List<WeekStats> weeks) {
    WeekStats current = weeks.getFirst();
    List<Integer> loads =
        weeks.stream().limit(TREND_WEEKS).map(week -> week.training().load()).toList().reversed();
    int highest = loads.stream().mapToInt(Integer::intValue).max().orElse(0);
    String values = loads.stream().map(String::valueOf).collect(Collectors.joining(", "));
    int load = current.training().load();
    return new TrainingView(
        number(load),
        weeks.size() > 1 ? "vs " + number(weeks.get(1).training().load()) + " last week" : null,
        (loads.size() == 1 ? "This week: " : "Last " + loads.size() + " weeks: ") + values,
        loads.stream().map(week -> share(week, highest)).toList(),
        current.training().loadByDiscipline().entrySet().stream()
            .map(entry ->
                new DisciplineView(
                    entry.getKey(), number(entry.getValue()), share(entry.getValue(), load)))
            .toList(),
        current.planned() > 0 ? current.completed() + " of " + current.planned() : null,
        current.adherence().isPresent() ? percent(current.adherence().getAsDouble()) : null,
        current.decided() > 0 ? current.accepted() + " of " + current.decided() : null,
        current.acceptanceRate().isPresent()
            ? percent(current.acceptanceRate().getAsDouble())
            : null);
  }

  private static EarlierWeekView week(WeekStats week) {
    return new EarlierWeekView(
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
                + week.decided()
                + " accepted ("
                + percent(week.acceptanceRate().getAsDouble())
                + ")"
            : "No Adjustments decided",
        number(week.training().load()));
  }

  /** E.g. "3,265". */
  private static String number(int value) {
    return String.format(Locale.ENGLISH, "%,d", value);
  }

  /** {@code part} as a whole percentage of {@code whole}; 0 when there is no whole. */
  private static long share(int part, int whole) {
    return whole == 0 ? 0 : Math.round(100.0 * part / whole);
  }

  /** E.g. "67%". */
  private static String percent(double share) {
    return Math.round(share * 100) + "%";
  }

  /**
   * A pending Adjustment: its Lever and target Session, the engine's reason and where to decide.
   */
  record AlertView(String line, String reason, String path) {}

  record DayHeader(String letter, String name) {}

  /**
   * @param cells Monday to Sunday
   * @param hard how many hard Sessions loaded the area in the week
   * @param moderate how many Sessions loaded it moderately
   */
  record AreaView(String name, List<CellView> cells, int hard, int moderate) {}

  /**
   * @param effort that of the strongest Session loading the area that day, or empty
   * @param level "hard", "moderate" or, with no load, empty
   */
  record CellView(String effort, String level) {
    static final CellView EMPTY = new CellView("", "");
  }

  /**
   * @param lastWeek null when there is no earlier week
   * @param heights the trend's bars, oldest first, as percentages of the highest load
   * @param adherence e.g. "3 of 4"; null, with its percentage, when nothing was planned so far
   * @param acceptance e.g. "1 of 2"; null, with its percentage, when none was decided
   */
  record TrainingView(
      String load,
      String lastWeek,
      String trendLabel,
      List<Long> heights,
      List<DisciplineView> disciplines,
      String adherence,
      String adherencePercent,
      String acceptance,
      String acceptancePercent) {}

  record DisciplineView(String name, String load, long share) {}

  /**
   * @param adherence e.g. "3 of 4 completed (75%)"
   * @param acceptance e.g. "1 of 2 accepted (50%)"
   */
  record EarlierWeekView(String monday, String adherence, String acceptance, String load) {}
}
