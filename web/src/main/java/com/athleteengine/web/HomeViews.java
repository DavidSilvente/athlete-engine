package com.athleteengine.web;

import static java.time.temporal.TemporalAdjusters.previousOrSame;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.Evaluation;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.MissingLog;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.SessionContent;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.WeekTraining;
import com.athleteengine.web.OccurrenceViews.ExerciseFact;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** What Home and this week's Plan show: facts, which the SPA words (ADR 0010). */
@Component
public class HomeViews {

  /** How many days, today included, the figure on Home looks back. */
  private static final int RECENT_DAYS = 3;

  private final PlanRepository plans;
  private final Logbook logbook;
  private final Clock clock;

  HomeViews(PlanRepository plans, Logbook logbook, Clock clock) {
    this.plans = plans;
    this.logbook = logbook;
    this.clock = clock;
  }

  /** What is next, what waits for the Athlete and what the last days did to the body. */
  public HomeView home(AthleteId athlete) {
    LocalDateTime now = LocalDateTime.now(clock);
    LocalDate today = now.toLocalDate();
    Evaluation week = logbook.evaluate(athlete, now);
    List<SessionOccurrence> occurrences =
        plans.history(athlete).occurrencesBetween(today, today.plusWeeks(2));
    return new HomeView(
        now.truncatedTo(ChronoUnit.MINUTES).toString(),
        recent(logbook.trainingSince(athlete, today.minusDays(RECENT_DAYS - 1), now)),
        missing(week),
        week.adjustments().stream()
            .map(Adjustment::target)
            .distinct()
            .map(target -> open(target, week))
            .toList(),
        Stream.concat(
                occurrences.stream()
                    .filter(occurrence -> occurrence.date().equals(today))
                    .map(occurrence -> fact(athlete, occurrence, week)),
                logbook
                    .unplannedSessionsBetween(
                        athlete, today.atStartOfDay(), today.plusDays(1).atStartOfDay())
                    .stream()
                    .map(HomeViews::done))
            .sorted(Comparator.comparing(SessionFact::time))
            .toList(),
        occurrences.stream()
            .filter(occurrence -> occurrence.start().isAfter(now))
            .filter(occurrence -> !logbook.isSkipped(athlete, occurrence.key()))
            .min(Comparator.comparing(SessionOccurrence::start))
            .map(occurrence -> open(occurrence, week))
            .orElse(null));
  }

  /** The strongest load of each axis, and the last Session that put it there. */
  private static List<RecentView> recent(WeekTraining training) {
    return Stream.of(Axis.UPPER_BODY_IMPACT, Axis.SYSTEMIC, Axis.LOWER_BODY)
        .map(axis ->
            training.sessions().stream()
                .filter(done -> done.loads().containsKey(axis))
                .max(
                    Comparator.comparing((WeekTraining.Done done) -> done.loads().get(axis))
                        .thenComparing(WeekTraining.Done::start))
                .map(done ->
                    new RecentView(
                        axis.name(),
                        done.loads().get(axis).name().toLowerCase(Locale.ENGLISH),
                        new CauseView(done.start().toLocalDate(), done.title())))
                .orElse(new RecentView(axis.name(), "", null)))
        .toList();
  }

  /** The Sessions to log before the engine proposes anything, from the first to the last. */
  static List<SessionFact> missing(Evaluation week) {
    return week.missingLogs().stream()
        .sorted(Comparator.comparing(MissingLog::sessionStart))
        .map(missing ->
            missing
                .unlogged()
                .map(occurrence -> open(occurrence, week))
                .orElseGet(() ->
                    new SessionFact(
                        null,
                        missing.sessionStart().toLocalDate(),
                        missing.sessionStart().toLocalTime().toString(),
                        null,
                        missing.discipline().map(Discipline::name).orElse(null),
                        "incomplete",
                        null)))
        .toList();
  }

  private SessionFact fact(AthleteId athlete, SessionOccurrence occurrence, Evaluation week) {
    return logbook
        .loggedSession(athlete, occurrence.key())
        .map(log -> done(log, Labels.title(occurrence.planned(), effective(occurrence, week))))
        .orElseGet(() ->
            fact(
                occurrence,
                week,
                logbook.isSkipped(athlete, occurrence.key()) ? "skipped" : "open"));
  }

  private static SessionFact open(SessionOccurrence occurrence, Evaluation week) {
    return fact(occurrence, week, "open");
  }

  private static SessionFact fact(SessionOccurrence occurrence, Evaluation week, String status) {
    return new SessionFact(
        occurrence.key().plannedSessionId(),
        occurrence.date(),
        occurrence.planned().time().toString(),
        occurrence.planned().duration().toMinutes(),
        Labels.title(occurrence.planned(), effective(occurrence, week)),
        status,
        null);
  }

  private static Optional<SessionContent> effective(SessionOccurrence occurrence, Evaluation week) {
    return week.effectiveContent(occurrence.key());
  }

  private static SessionFact done(LoggedSession log) {
    return done(log, null);
  }

  /** A Logged session, named {@code title} when it was logged without its own Session type. */
  private static SessionFact done(LoggedSession log, String title) {
    return new SessionFact(
        log.plannedSessionId().orElse(null),
        log.start().toLocalDate(),
        log.start().toLocalTime().toString(),
        (long) log.minutes(),
        log.type().map(SessionType::displayName).orElse(title),
        "logged",
        log.effort().isPresent() ? log.effort().getAsInt() : null);
  }

  /** Monday to Sunday of this week, each day with its Sessions by time. */
  public List<DayView> week(AthleteId athlete) {
    LocalDateTime now = LocalDateTime.now(clock);
    LocalDate monday = now.toLocalDate().with(previousOrSame(DayOfWeek.MONDAY));
    LocalDate end = monday.plusWeeks(1);
    Evaluation week = logbook.evaluate(athlete, now);
    List<PlanSession> sessions =
        Stream.concat(
                plans.history(athlete).occurrencesBetween(monday, end).stream()
                    .map(occurrence -> planned(athlete, occurrence, week)),
                logbook
                    .unplannedSessionsBetween(athlete, monday.atStartOfDay(), end.atStartOfDay())
                    .stream()
                    .map(logged -> PlanSession.of(done(logged), false, "", List.of())))
            .sorted(Comparator.comparing(PlanSession::time))
            .toList();
    return monday
        .datesUntil(end)
        .map(date ->
            new DayView(
                date, sessions.stream().filter(session -> session.date().equals(date)).toList()))
        .toList();
  }

  private PlanSession planned(AthleteId athlete, SessionOccurrence occurrence, Evaluation week) {
    var planned = occurrence.planned();
    Optional<SessionContent> effective = effective(occurrence, week);
    boolean proposed = week.adjustments().stream().anyMatch(a -> a.changes(occurrence.key()));
    return PlanSession.of(
        fact(athlete, occurrence, week),
        planned instanceof FixedSession,
        proposed
            ? "proposed"
            : OccurrenceViews.change(planned, effective).isPresent() ? "changed" : "",
        OccurrenceViews.prescription(planned, effective));
  }

  /**
   * What Home shows.
   *
   * @param now the Athlete's local date and time, to the minute
   * @param recent one per demand axis: its strongest load of the last three days
   * @param missing the Sessions to log before the engine proposes anything
   * @param pending the occurrences a proposed Adjustment would change, each once
   * @param today the day's Sessions, Unplanned ones included, by time
   * @param next the next occurrence to do, or null
   */
  public record HomeView(
      String now,
      List<RecentView> recent,
      List<SessionFact> missing,
      List<SessionFact> pending,
      List<SessionFact> today,
      SessionFact next) {}

  /**
   * How loaded a demand axis is.
   *
   * @param level "hard", "moderate" or, with no load, empty
   * @param session the last Session with that load, or null
   */
  public record RecentView(String axis, String level, CauseView session) {}

  public record CauseView(LocalDate date, String title) {}

  /**
   * One Session, done or to do.
   *
   * @param sessionId its planned Session, or null for an Unplanned one
   * @param minutes the ones logged, or else the planned ones; null when incomplete
   * @param title null when it was logged without a Session type
   * @param status "open", "logged", "skipped" or "incomplete"
   * @param effort the one logged, or null
   */
  public record SessionFact(
      String sessionId,
      LocalDate date,
      String time,
      Long minutes,
      String title,
      String status,
      Integer effort) {}

  public record DayView(LocalDate date, List<PlanSession> sessions) {}

  /**
   * One Session of this week's Plan: a {@link SessionFact} and what the Plan says of it.
   *
   * @param fixed whether it is a Fixed session of the Plan
   * @param change "proposed" while an Adjustment of it waits for the Athlete, "changed" when it is
   *     not as the Plan has it, or empty
   * @param prescription the doses it will be done with; empty for a Fixed or Unplanned session
   */
  public record PlanSession(
      String sessionId,
      LocalDate date,
      String time,
      Long minutes,
      String title,
      String status,
      Integer effort,
      boolean fixed,
      String change,
      List<ExerciseFact> prescription) {

    static PlanSession of(
        SessionFact fact, boolean fixed, String change, List<ExerciseFact> prescription) {
      return new PlanSession(
          fact.sessionId(),
          fact.date(),
          fact.time(),
          fact.minutes(),
          fact.title(),
          fact.status(),
          fact.effort(),
          fixed,
          change,
          prescription);
    }
  }
}
