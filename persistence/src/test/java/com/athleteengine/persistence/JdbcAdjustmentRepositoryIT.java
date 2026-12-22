package com.athleteengine.persistence;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.athleteengine.engine.ProposedAdjustment;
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

/** Adjustments on the founder's seeded week, proposed right after Thursday boxing. */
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
            "exchange Full Body with Upper");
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
  void pendingProposalsAreNotDecided() {
    adjustments.replacePending(founder, List.of(exchange, intensityCut), NOW);

    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1))).isEmpty();
  }

  @Test
  void acceptedAdjustmentsComeBackAsProposedInAcceptanceOrder() {
    List<ProposedAdjustment> proposed =
        adjustments.replacePending(founder, List.of(exchange, intensityCut), NOW);

    assertThat(proposed)
        .extracting(ProposedAdjustment::adjustment)
        .containsExactly(exchange, intensityCut);
    assertThat(adjustments.accept(founder, proposed.get(1).id(), NOW.plusMinutes(1))).isTrue();
    assertThat(adjustments.accept(founder, proposed.get(0).id(), NOW.plusMinutes(2))).isTrue();
    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1)))
        .containsExactly(
            DecidedAdjustment.accepted(intensityCut), DecidedAdjustment.accepted(exchange));
  }

  @Test
  void aRejectionKeepsItsReason() {
    long id = adjustments.replacePending(founder, List.of(volumeCut), NOW).getFirst().id();

    assertThat(adjustments.reject(founder, id, Optional.of("I feel fresh"), NOW)).isTrue();
    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1)))
        .containsExactly(DecidedAdjustment.rejected(volumeCut, Optional.of("I feel fresh")));
  }

  @Test
  void theSameProposalKeepsItsIdAndTakesTheLatestReason() {
    long id = adjustments.replacePending(founder, List.of(intensityCut), NOW).getFirst().id();
    IntensityCut restated =
        new IntensityCut(
            intensityCut.target(),
            intensityCut.size(),
            ADJUSTED,
            intensityCut.rule(),
            "cut the intensity, again");

    List<ProposedAdjustment> proposed =
        adjustments.replacePending(founder, List.of(exchange, restated), NOW.plusMinutes(5));

    assertThat(proposed.get(1).id()).isEqualTo(id);
    assertThat(proposed.get(0).id()).isNotEqualTo(id);
    adjustments.accept(founder, id, NOW.plusMinutes(6));
    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1)))
        .containsExactly(DecidedAdjustment.accepted(restated));
  }

  @Test
  void aSupersededProposalCannotBeDecided() {
    long id = adjustments.replacePending(founder, List.of(exchange), NOW).getFirst().id();
    adjustments.replacePending(founder, List.of(), NOW.plusMinutes(5));

    assertThat(adjustments.accept(founder, id, NOW.plusMinutes(6))).isFalse();
    assertThat(adjustments.reject(founder, id, Optional.empty(), NOW.plusMinutes(6))).isFalse();
  }

  @Test
  void aDecidedAdjustmentCannotBeDecidedAgainNorIsSuperseded() {
    long id = adjustments.replacePending(founder, List.of(exchange), NOW).getFirst().id();
    adjustments.reject(founder, id, Optional.empty(), NOW);

    assertThat(adjustments.accept(founder, id, NOW.plusMinutes(1))).isFalse();
    adjustments.replacePending(founder, List.of(), NOW.plusMinutes(5));
    assertThat(adjustments.decidedTargeting(founder, MONDAY, MONDAY.plusWeeks(1)))
        .containsExactly(DecidedAdjustment.rejected(exchange));
  }

  @Test
  void returnsOnlyDecisionsTargetingInsideTheSpan() {
    long id = adjustments.replacePending(founder, List.of(intensityCut), NOW).getFirst().id();
    adjustments.accept(founder, id, NOW);

    assertThat(adjustments.decidedTargeting(founder, MONDAY, THURSDAY)).isEmpty();
    assertThat(adjustments.decidedTargeting(founder, THURSDAY, THURSDAY.plusDays(1))).hasSize(1);
  }

  private static SessionOccurrence occurrence(
      List<SessionOccurrence> week, String sessionId, LocalDate date) {
    return week.stream()
        .filter(o -> o.planned().id().equals(sessionId) && o.date().equals(date))
        .findFirst()
        .orElseThrow();
  }
}
