package com.athleteengine.api;

import com.athleteengine.web.HomeViews.DayView;
import com.athleteengine.web.HomeViews.SessionView;
import com.athleteengine.web.HomeViews.UnplannedView;
import com.athleteengine.web.Labels.ExerciseView;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The days of GET /api/home and GET /api/plan. */
final class DayBodies {

  private DayBodies() {}

  static DayBody day(DayView day, String label) {
    return new DayBody(
        day.date(),
        label,
        day.sessions().stream().map(DayBodies::session).toList(),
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
