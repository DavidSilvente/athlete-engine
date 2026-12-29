package com.athleteengine.engine;

import static com.athleteengine.engine.PropertyFixtures.FULL_BODY;
import static com.athleteengine.engine.PropertyFixtures.MONDAY_DATE;
import static com.athleteengine.engine.PropertyFixtures.UPPER;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ForwardOnlyPlanEditPropertiesTest {

  @Test
  void anEditAtAnyQuarterHourChangesOnlyTheOccurrencesStartingAtOrAfterIt() {
    Plan before = week(UPPER);
    Plan after = week(FULL_BODY);
    LocalDateTime weekStart = MONDAY_DATE.atStartOfDay();

    for (LocalDateTime edit = weekStart;
        edit.isBefore(weekStart.plusWeeks(1));
        edit = edit.plusMinutes(15)) {
      PlanHistory history =
          new PlanHistory(
              List.of(
                  new PlanVersion(weekStart.minusYears(1), before), new PlanVersion(edit, after)));

      List<SessionOccurrence> occurrences =
          history.occurrencesBetween(MONDAY_DATE.minusWeeks(1), MONDAY_DATE.plusWeeks(2));

      assertThat(occurrences).as("edit at %s", edit).hasSize(3 * before.sessions().size());
      for (SessionOccurrence occurrence : occurrences) {
        Plan inForce = occurrence.start().isBefore(edit) ? before : after;
        assertThat(occurrence.planned())
            .as("edit at %s, occurrence %s", edit, occurrence.start())
            .isEqualTo(inForce.session(occurrence.planned().id()).orElseThrow());
      }
    }
  }

  /** Two Sessions a day, at the edges of the day and around midday, all of {@code type}. */
  private static Plan week(SessionType type) {
    List<PlannedSession> sessions = new ArrayList<>();
    for (DayOfWeek day : DayOfWeek.values()) {
      boolean even = day.getValue() % 2 == 0;
      sessions.add(session(day, even ? LocalTime.MIDNIGHT : LocalTime.of(9, 0), type));
      sessions.add(session(day, even ? LocalTime.of(12, 15) : LocalTime.of(23, 45), type));
    }
    return new Plan(sessions);
  }

  private static PrescribedSession session(DayOfWeek day, LocalTime time, SessionType type) {
    return new PrescribedSession(
        day + " " + time, type, day, time, Duration.ofMinutes(15), new Prescription(List.of()));
  }
}
