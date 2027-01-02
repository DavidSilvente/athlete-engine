package com.athleteengine.web;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.WeekStats;
import com.athleteengine.engine.WeekTraining;
import com.athleteengine.web.HomeViews.SessionFact;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * What the weekly stats show: what this week did to the body, and how each week went. Every number
 * is a count or a sum of logged facts (ADR 0001), which the SPA words (ADR 0010).
 */
@Component
public class StatsViews {

  private final Logbook logbook;
  private final Clock clock;

  StatsViews(Logbook logbook, Clock clock) {
    this.logbook = logbook;
    this.clock = clock;
  }

  public StatsView stats(AthleteId athlete) {
    LocalDateTime now = LocalDateTime.now(clock);
    List<WeekStats> weeks = logbook.weeklyStats(athlete, now);
    return new StatsView(
        HomeViews.missing(logbook.evaluate(athlete, now)),
        weeks.stream().findFirst().map(week -> thisWeek(week, now.toLocalDate())).orElse(null),
        weeks.stream().map(StatsViews::total).toList());
  }

  private static WeekView thisWeek(WeekStats week, LocalDate today) {
    return new WeekView(
        week.monday(),
        today,
        Stream.of(Axis.UPPER_BODY_IMPACT, Axis.SYSTEMIC, Axis.LOWER_BODY)
            .map(axis -> area(axis, week.training()))
            .toList(),
        week.training().sessions().stream().map(StatsViews::session).toList());
  }

  private static AreaView area(Axis axis, WeekTraining training) {
    return new AreaView(
        axis.name(),
        Arrays.stream(DayOfWeek.values())
            .map(day ->
                training
                    .strongest(axis, day)
                    .map(hit -> hit.level().name().toLowerCase(Locale.ENGLISH))
                    .orElse(""))
            .toList());
  }

  private static DoneView session(WeekTraining.Done done) {
    return new DoneView(
        done.occurrence().map(OccurrenceKey::plannedSessionId).orElse(null),
        done.start().toLocalDate(),
        done.start().toLocalTime().toString(),
        done.title(),
        done.minutes(),
        done.effort());
  }

  private static WeekTotalView total(WeekStats week) {
    return new WeekTotalView(
        week.monday(),
        week.training().minutes(),
        week.completed(),
        week.planned(),
        week.accepted(),
        week.decided());
  }

  /**
   * What the weekly stats show.
   *
   * @param missing the Sessions to log before the engine proposes anything
   * @param week this week so far; null when nothing was ever planned
   * @param weeks how each week went, newest first, from this one back to the first Plan's
   */
  public record StatsView(List<SessionFact> missing, WeekView week, List<WeekTotalView> weeks) {}

  /**
   * This week so far.
   *
   * @param areas one per demand axis
   * @param sessions the Logged sessions with an effort, from the first to the last
   */
  public record WeekView(
      LocalDate monday, LocalDate today, List<AreaView> areas, List<DoneView> sessions) {}

  /**
   * How much each day loaded a demand axis.
   *
   * @param levels Monday to Sunday: "hard", "moderate" or, with no load, empty
   */
  public record AreaView(String axis, List<String> levels) {}

  /**
   * A Logged session of the week.
   *
   * @param sessionId its planned Session, or null for an Unplanned one
   */
  public record DoneView(
      String sessionId, LocalDate date, String time, String title, int minutes, int effort) {}

  /**
   * How a week went.
   *
   * @param minutes trained, planned or not
   * @param completed the planned occurrences the Athlete logged
   * @param planned the occurrences that have started by now, or were skipped beforehand
   * @param accepted the Adjustments accepted, out of the {@code decided} ones
   */
  public record WeekTotalView(
      LocalDate monday, int minutes, int completed, int planned, int accepted, int decided) {}
}
