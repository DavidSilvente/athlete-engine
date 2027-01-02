package com.athleteengine.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.AdjustmentRepository;
import com.athleteengine.engine.AdjustmentRule;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.BodyRegion;
import com.athleteengine.engine.DecidedAdjustment;
import com.athleteengine.engine.Fraction;
import com.athleteengine.engine.Intensity.PercentOfOneRepMax;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.IntensityCut;
import com.athleteengine.engine.IntensityCutSize;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.PrescribedExercise;
import com.athleteengine.engine.Prescription;
import com.athleteengine.engine.SessionExchange;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.engine.VolumeCut;
import com.athleteengine.engine.VolumeCutSize;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;

/** Adjustments on the founder's seeded week, decided right after Thursday boxing. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JdbcAdjustmentRepository.class, JdbcPlanRepository.class, JdbcAthleteRepository.class})
class JdbcAdjustmentRepositoryIT {

  private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
  private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 17);
  private static final LocalDate SATURDAY = LocalDate.of(2026, 12, 19);
  private static final LocalDateTime NOW = THURSDAY.atTime(10, 30);

  /** Thursday Full Body with one exercise prescribed each way. */
  private static final Prescription ADJUSTED =
      new Prescription(
          List.of(
              new PrescribedExercise(
                  "Back squat", BodyRegion.LOWER_BODY, 2, new PercentOfOneRepMax(72.5)),
              new PrescribedExercise(
                  "Barbell \"Pendlay\" row", BodyRegion.UPPER_BODY, 3, new RepsInReserve(4))));

  @Autowired AdjustmentRepository adjustments;
  @Autowired PlanRepository plans;
  @Autowired AthleteRepository athletes;

  private AthleteId founder;
  private SessionExchange exchange;
  private VolumeCut volumeCut;
  private IntensityCut intensityCut;

  @BeforeEach
  void proposeOnThursdayFullBody() {
    founder = athletes.soleAthlete();
    List<SessionOccurrence> week =
        plans.history(founder).occurrencesBetween(MONDAY, MONDAY.plusWeeks(1));
    SessionOccurrence fullBody = occurrence(week, "thu-full-body", THURSDAY);
    exchange =
        new SessionExchange(
            fullBody,
            occurrence(week, "sat-upper", SATURDAY),
            AdjustmentRule.R1_LOWER_BODY_CLASH,
            "exchange Torso y pierna with Torso");
    volumeCut =
        new VolumeCut(
            fullBody,
            BodyRegion.LOWER_BODY,
            new VolumeCutSize(new Fraction(1, 3)),
            ADJUSTED,
            AdjustmentRule.R1_LOWER_BODY_CLASH,
            "cut the lower-body volume");
    intensityCut =
        new IntensityCut(
            fullBody,
            new IntensityCutSize(2, new Fraction(1, 10)),
            ADJUSTED,
            AdjustmentRule.R3_SYSTEMIC,
            "cut the intensity");
  }

  @Test
  void acceptedAdjustmentsComeBackInAcceptanceOrder() {
    assertThat(accept(intensityCut, NOW.plusMinutes(1))).isTrue();
    assertThat(accept(exchange, NOW.plusMinutes(2))).isTrue();

    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1)))
        .containsExactly(
            DecidedAdjustment.accepted(intensityCut), DecidedAdjustment.accepted(exchange));
  }

  @Test
  void acceptancesAtTheSameTimeComeBackInAcceptanceOrder() {
    assertThat(accept(exchange, NOW)).isTrue();
    assertThat(accept(intensityCut, NOW)).isTrue();

    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1)))
        .containsExactly(
            DecidedAdjustment.accepted(exchange), DecidedAdjustment.accepted(intensityCut));
  }

  @Test
  void acceptanceOrderIsTheOrderOfAcceptingNotTheTimeEachCarries() {
    assertThat(accept(intensityCut, NOW.plusMinutes(2))).isTrue();
    assertThat(accept(exchange, NOW.plusMinutes(1))).isTrue();

    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1)))
        .containsExactly(
            DecidedAdjustment.accepted(intensityCut), DecidedAdjustment.accepted(exchange));
  }

  @Test
  void aRejectionKeepsItsReason() {
    assertThat(reject(volumeCut, Optional.of("I feel fresh"), NOW)).isTrue();

    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1)))
        .containsExactly(DecidedAdjustment.rejected(volumeCut, Optional.of("I feel fresh")));
  }

  @Test
  void aDecidedAdjustmentCannotBeDecidedAgainEvenRestated() {
    reject(exchange, Optional.empty(), NOW);
    IntensityCut restated =
        new IntensityCut(
            intensityCut.target(),
            intensityCut.size(),
            ADJUSTED,
            intensityCut.rule(),
            "cut the intensity, again");
    accept(intensityCut, NOW);

    assertThat(accept(exchange, NOW.plusMinutes(1))).isFalse();
    assertThat(reject(restated, Optional.empty(), NOW.plusMinutes(1))).isFalse();
    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1)))
        .containsExactlyInAnyOrder(
            DecidedAdjustment.accepted(intensityCut), DecidedAdjustment.rejected(exchange));
  }

  @Test
  void anotherAdjustmentOfTheSameOccurrenceCanStillBeDecided() {
    reject(exchange, Optional.empty(), NOW);

    assertThat(accept(volumeCut, NOW.plusMinutes(1))).isTrue();
  }

  @Test
  void returnsOnlyDecisionsTargetingInsideTheSpan() {
    accept(intensityCut, NOW);

    assertThat(adjustments.decidedTargeting(founder, MONDAY, THURSDAY)).isEmpty();
    assertThat(adjustments.decidedTargeting(founder, THURSDAY, THURSDAY.plusDays(1))).hasSize(1);
  }

  private boolean accept(Adjustment adjustment, LocalDateTime now) {
    return adjustments.decide(
        founder, now, () -> Optional.of(DecidedAdjustment.accepted(adjustment)));
  }

  private boolean reject(Adjustment adjustment, Optional<String> reason, LocalDateTime now) {
    return adjustments.decide(
        founder, now, () -> Optional.of(DecidedAdjustment.rejected(adjustment, reason)));
  }

  private static SessionOccurrence occurrence(
      List<SessionOccurrence> week, String sessionId, LocalDate date) {
    return week.stream()
        .filter(o -> o.planned().id().equals(sessionId) && o.date().equals(date))
        .findFirst()
        .orElseThrow();
  }
}
