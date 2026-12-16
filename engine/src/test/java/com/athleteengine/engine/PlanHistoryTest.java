package com.athleteengine.engine;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.THURSDAY;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlanHistoryTest {

  private static final Discipline BOXING = new Discipline("Boxing");
  private static final LocalDate MONDAY_DATE = LocalDate.of(2026, 12, 14);

  @Test
  void buildsEachOccurrenceOfAWeekFromThePlanVersionInForceAtItsStart() {
    var history =
        new PlanHistory(
            List.of(
                new PlanVersion(
                    MONDAY_DATE.atStartOfDay(),
                    new Plan(List.of(boxing("mon", MONDAY), boxing("thu", THURSDAY)))),
                new PlanVersion(
                    MONDAY_DATE.plusDays(2).atTime(12, 0),
                    new Plan(List.of(boxing("mon", MONDAY), boxing("thu", FRIDAY))))));

    assertThat(history.occurrencesBetween(MONDAY_DATE, MONDAY_DATE.plusWeeks(1)))
        .containsExactly(
            new SessionOccurrence(MONDAY_DATE, boxing("mon", MONDAY)),
            new SessionOccurrence(MONDAY_DATE.plusDays(4), boxing("thu", FRIDAY)));
  }

  @Test
  void plansNothingBeforeItsFirstVersion() {
    var history =
        new PlanHistory(
            List.of(
                new PlanVersion(
                    MONDAY_DATE.plusDays(2).atStartOfDay(),
                    new Plan(List.of(boxing("mon", MONDAY), boxing("thu", THURSDAY))))));

    assertThat(history.occurrencesBetween(MONDAY_DATE, MONDAY_DATE.plusWeeks(1)))
        .containsExactly(new SessionOccurrence(MONDAY_DATE.plusDays(3), boxing("thu", THURSDAY)));
  }

  private static FixedSession boxing(String id, DayOfWeek day) {
    return new FixedSession(id, BOXING, day, LocalTime.of(9, 0), Duration.ofMinutes(60));
  }
}
