package com.athleteengine.engine;

import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static org.assertj.core.api.Assertions.assertThat;

import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Intensity.RepsInReserve;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Which Session occurrences an Adjustment changes, matched by planned Session id and date. */
class AdjustmentTest {

  private static final SessionType FULL_BODY =
      new SessionType(
          new Discipline("Gym"),
          "Full Body",
          new DemandProfile(Level.MEDIUM, Level.HIGH, Level.MEDIUM));
  private static final Prescription PRESCRIPTION =
      new Prescription(
          List.of(
              new PrescribedExercise(
                  "Back squat", BodyRegion.LOWER_BODY, 4, new RepsInReserve(2))));

  private static final SessionOccurrence THURSDAY_FULL_BODY =
      occurrence("thu-full-body", THURSDAY, LocalDate.of(2026, 12, 17));
  private static final SessionOccurrence SATURDAY_UPPER =
      occurrence("sat-upper", SATURDAY, LocalDate.of(2026, 12, 19));
  private static final SessionOccurrence TUESDAY_UPPER =
      occurrence("tue-upper", TUESDAY, LocalDate.of(2026, 12, 15));

  private static final Adjustment CUT =
      new IntensityCut(
          THURSDAY_FULL_BODY,
          new IntensityCutSize(2, new Fraction(1, 10)),
          PRESCRIPTION,
          AdjustmentRule.R3_SYSTEMIC,
          "Hard conditioning this morning");
  private static final Adjustment EXCHANGE =
      new SessionExchange(
          THURSDAY_FULL_BODY,
          SATURDAY_UPPER,
          AdjustmentRule.R1_LOWER_BODY_CLASH,
          "Lower-body clash after this morning's conditioning");

  @Test
  void aCutChangesOnlyItsTarget() {
    assertThat(CUT.changes(THURSDAY_FULL_BODY.key())).isTrue();
    assertThat(CUT.changes(SATURDAY_UPPER.key())).isFalse();
  }

  @Test
  void anExchangeChangesBothItsTargetAndItsPartner() {
    assertThat(EXCHANGE.changes(THURSDAY_FULL_BODY.key())).isTrue();
    assertThat(EXCHANGE.changes(SATURDAY_UPPER.key())).isTrue();
  }

  @Test
  void neitherChangesAnUnrelatedOccurrence() {
    assertThat(CUT.changes(TUESDAY_UPPER.key())).isFalse();
    assertThat(EXCHANGE.changes(TUESDAY_UPPER.key())).isFalse();
  }

  @Test
  void anOccurrenceOfTheSameSessionOnAnotherDateIsUnrelated() {
    OccurrenceKey nextThursday =
        new OccurrenceKey(THURSDAY_FULL_BODY.key().plannedSessionId(), LocalDate.of(2026, 12, 24));

    assertThat(CUT.changes(nextThursday)).isFalse();
  }

  private static SessionOccurrence occurrence(String id, DayOfWeek day, LocalDate date) {
    return new SessionOccurrence(
        date,
        new PrescribedSession(
            id, FULL_BODY, day, LocalTime.of(17, 0), Duration.ofMinutes(75), PRESCRIPTION));
  }
}
