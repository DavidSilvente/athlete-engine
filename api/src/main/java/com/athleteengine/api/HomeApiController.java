package com.athleteengine.api;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.web.HomeViews;
import com.athleteengine.web.HomeViews.DayView;
import com.athleteengine.web.HomeViews.DecisionView;
import com.athleteengine.web.HomeViews.HomeView;
import com.athleteengine.web.HomeViews.SessionView;
import com.athleteengine.web.HomeViews.UnplannedView;
import com.athleteengine.web.Labels.ExerciseView;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/home: today, the days coming up and the pending decision (docs/api/session-loop.md). */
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
        home.decision() == null ? null : decision(home.decision()),
        day(home.today(), "Today"),
        home.coming().stream().map(day -> day(day, day.label())).toList());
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
      String greeting, @Nullable DecisionBody decision, DayBody today, List<DayBody> coming) {}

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
