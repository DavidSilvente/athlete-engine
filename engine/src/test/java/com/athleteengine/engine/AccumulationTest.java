package com.athleteengine.engine;

import static com.athleteengine.engine.DemandProfile.Level.HIGH;
import static com.athleteengine.engine.DemandProfile.Level.LOW;
import static com.athleteengine.engine.DemandProfile.Level.MEDIUM;
import static org.assertj.core.api.Assertions.assertThat;

import com.athleteengine.engine.DemandProfile.Axis;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class AccumulationTest {

  private static final LocalDateTime START = LocalDateTime.parse("2026-12-24T17:00");
  private static final SessionType GYM =
      new SessionType(new Discipline("Gym"), "Legs", new DemandProfile(HIGH, HIGH, MEDIUM));
  private static final SessionType BOXING =
      new SessionType(new Discipline("Boxing"), "Sparring", new DemandProfile(HIGH, LOW, HIGH));
  private static final PrescribedSession SESSION =
      new PrescribedSession(
          "legs",
          GYM,
          START.getDayOfWeek(),
          START.toLocalTime(),
          Duration.ofHours(1),
          new Prescription(List.of()));
  private static final PlanHistory HISTORY =
      new PlanHistory(List.of(new PlanVersion(START.minusWeeks(3), new Plan(List.of(SESSION)))));

  @Test
  void countsSessionsAcrossDisciplinesOnlyOnHighAxesAndRepeatsOnlyOnTheSameAxis() {
    var logs =
        List.of(
            unplanned(START.minusDays(14).minusMinutes(1), GYM, 8),
            unplanned(START.minusDays(14), GYM, 8),
            unplanned(START.minusDays(7).minusMinutes(1), BOXING, 8),
            new LoggedSession(
                START.minusDays(7), 60, Optional.empty(), OptionalInt.of(8), Optional.of("legs")),
            unplanned(START.minusHours(4), GYM, 8),
            unplanned(START.minusHours(3), BOXING, 8),
            unplanned(START.minusHours(2), BOXING, 8),
            unplanned(START.minusHours(1), GYM, 7));

    assertThat(before(logs, START.minusMinutes(1)))
        .containsExactly(
            new Accumulation(Axis.SYSTEMIC, 4, 2), new Accumulation(Axis.LOWER_BODY, 2, 1));
  }

  @Test
  void anUntypedUnplannedSessionDoesNotHideKnownHardSessions() {
    var logs =
        List.of(
            unplanned(START.minusDays(3), GYM, 8),
            new LoggedSession(
                START.minusDays(2), 60, Optional.empty(), OptionalInt.of(8), Optional.empty()),
            unplanned(START.minusDays(1), BOXING, 8));

    assertThat(before(logs, START.minusMinutes(1)))
        .containsExactly(new Accumulation(Axis.SYSTEMIC, 2, 0));
  }

  @Test
  void oneHardSessionDoesNotPromptEvenWithEarlierHistoryOrFutureLogs() {
    var logs =
        List.of(
            unplanned(START.minusDays(9), GYM, 8),
            unplanned(START.minusDays(8), GYM, 8),
            unplanned(START.minusHours(2), GYM, 8),
            unplanned(START.minusMinutes(1), GYM, 8),
            unplanned(START, GYM, 8));

    assertThat(before(logs, START.minusHours(2))).isEmpty();
    assertThat(before(logs, START.minusMinutes(1)))
        .containsExactly(
            new Accumulation(Axis.SYSTEMIC, 2, 2), new Accumulation(Axis.LOWER_BODY, 2, 2));
    assertThat(before(logs, START)).isEmpty();
  }

  @Test
  void anAcceptedExchangeChangesWhichAxesAreEvaluated() {
    var sparring =
        new PrescribedSession(
            "upper",
            new SessionType(new Discipline("Gym"), "Upper", new DemandProfile(LOW, LOW, HIGH)),
            START.getDayOfWeek().plus(2),
            START.toLocalTime(),
            Duration.ofHours(1),
            new Prescription(List.of()));
    var history =
        new PlanHistory(
            List.of(new PlanVersion(START.minusWeeks(3), new Plan(List.of(SESSION, sparring)))));
    var exchange =
        new SessionExchange(
            new SessionOccurrence(START.toLocalDate(), SESSION),
            new SessionOccurrence(START.toLocalDate().plusDays(2), sparring),
            AdjustmentRule.R1_LOWER_BODY_CLASH,
            "decided");
    var logs =
        List.of(unplanned(START.minusDays(2), BOXING, 8), unplanned(START.minusDays(1), BOXING, 8));
    var key = new OccurrenceKey("legs", START.toLocalDate());

    assertThat(before(logs, START.minusMinutes(1)))
        .containsExactly(new Accumulation(Axis.SYSTEMIC, 2, 0));
    assertThat(
            Accumulation.before(
                key,
                START.minusMinutes(1),
                history,
                logs,
                List.of(DecidedAdjustment.accepted(exchange)),
                8))
        .containsExactly(new Accumulation(Axis.UPPER_BODY_IMPACT, 2, 0));
  }

  @Test
  void anOccurrenceWithoutContentOrAnUnknownKeyHasNoEvidence() {
    var fixed =
        new FixedSession(
            "boxing",
            new Discipline("Boxing"),
            START.getDayOfWeek(),
            START.toLocalTime(),
            Duration.ofHours(1));
    var history =
        new PlanHistory(
            List.of(new PlanVersion(START.minusWeeks(3), new Plan(List.of(SESSION, fixed)))));
    var logs =
        List.of(unplanned(START.minusDays(2), GYM, 8), unplanned(START.minusDays(1), GYM, 8));

    for (String id : List.of("boxing", "unknown")) {
      assertThat(
              Accumulation.before(
                  new OccurrenceKey(id, START.toLocalDate()),
                  START.minusMinutes(1),
                  history,
                  logs,
                  List.of(),
                  8))
          .as(id)
          .isEmpty();
    }
  }

  private static List<Accumulation> before(List<LoggedSession> logs, LocalDateTime now) {
    return Accumulation.before(
        new OccurrenceKey("legs", START.toLocalDate()), now, HISTORY, logs, List.of(), 8);
  }

  private static LoggedSession unplanned(LocalDateTime start, SessionType type, int effort) {
    return new LoggedSession(
        start, 60, Optional.of(type), OptionalInt.of(effort), Optional.empty());
  }
}
