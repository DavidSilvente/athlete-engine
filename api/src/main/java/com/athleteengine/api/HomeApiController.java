package com.athleteengine.api;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.web.HomeViews;
import com.athleteengine.web.HomeViews.DayView;
import com.athleteengine.web.HomeViews.DecisionView;
import com.athleteengine.web.HomeViews.HomeView;
import com.athleteengine.web.HomeViews.NextView;
import com.athleteengine.web.HomeViews.SessionView;
import com.athleteengine.web.HomeViews.UnplannedView;
import com.athleteengine.web.Labels.ExerciseView;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/home: the next Session, the pending decision, the week, today and the days coming up
 * (docs/api/session-loop.md).
 */
@RestController
class HomeApiController {

  private final AthleteRepository athletes;
  private final HomeViews views;

  HomeApiController(AthleteRepository athletes, HomeViews views) {
    this.athletes = athletes;
    this.views = views;
  }

  @GetMapping("/api/home")
  HomeBody home() {
    HomeView home = views.home(athletes.soleAthlete());
    return new HomeBody(
        home.greeting(),
        home.next() == null ? null : next(home.next()),
        home.decision() == null ? null : decision(home.decision()),
        new WeekBody(
            home.adherence(), home.days().stream().map(HomeApiController::weekDay).toList()),
        day(home.today(), "Today"),
        home.coming().stream().map(day -> day(day, day.label())).toList());
  }

  private static NextBody next(NextView next) {
    return new NextBody(next.headline(), next.key().plannedSessionId(), next.key().date());
  }

  private static WeekDayBody weekDay(DayView day) {
    return new WeekDayBody(
        day.date(),
        day.weekday(),
        day.dayOfMonth(),
        day.isToday(),
        Stream.concat(
                day.sessions().stream()
                    .map(session ->
                        new MarkBody(
                            session.title(),
                            session.fixed() ? "Fixed" : "prescribed",
                            session.status().equals("Logged"))),
                day.unplanned().stream()
                    .map(unplanned -> new MarkBody(unplanned.title(), "Unplanned", true)))
            .toList());
  }

  private static DecisionBody decision(DecisionView decision) {
    OccurrenceKey key = decision.key();
    return new DecisionBody(
        decision.title(),
        decision.line(),
        decision.action(),
        key == null ? null : key.plannedSessionId(),
        key == null ? null : key.date());
  }

  private static DayBody day(DayView day, String label) {
    return new DayBody(
        day.date(),
        label,
        day.sessions().stream().map(HomeApiController::session).toList(),
        day.unplanned());
  }

  private static SessionBody session(SessionView session) {
    return new SessionBody(
        session.key().plannedSessionId(),
        session.key().date(),
        session.time(),
        session.minutes(),
        session.title(),
        session.badge(),
        session.fixed(),
        session.status(),
        session.chip(),
        session.logged(),
        session.exercises());
  }

  record HomeBody(
      String greeting,
      @Nullable NextBody next,
      @Nullable DecisionBody decision,
      WeekBody week,
      DayBody today,
      List<DayBody> coming) {}

  record NextBody(String headline, String sessionId, LocalDate date) {}

  record WeekBody(String adherence, List<WeekDayBody> days) {}

  record WeekDayBody(
      String date, String weekday, int dayOfMonth, boolean today, List<MarkBody> marks) {}

  /** A Session of a day: "Fixed", "prescribed" or "Unplanned", and whether it was logged. */
  record MarkBody(String title, String kind, boolean logged) {}

  record DecisionBody(
      String title,
      String line,
      String action,
      @Nullable String sessionId,
      @Nullable LocalDate date) {}

  record DayBody(
      String date, String label, List<SessionBody> sessions, List<UnplannedView> unplanned) {}

  record SessionBody(
      String sessionId,
      LocalDate date,
      String time,
      long minutes,
      String title,
      String badge,
      boolean fixed,
      String status,
      String chip,
      @Nullable String logged,
      List<ExerciseView> exercises) {}
}
