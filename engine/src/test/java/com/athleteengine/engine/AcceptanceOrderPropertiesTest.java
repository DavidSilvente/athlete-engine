package com.athleteengine.engine;

import static com.athleteengine.engine.PropertyFixtures.BOXING_FIRST;
import static com.athleteengine.engine.PropertyFixtures.CONDITIONING;
import static com.athleteengine.engine.PropertyFixtures.FULL_BODY;
import static com.athleteengine.engine.PropertyFixtures.MONDAY_DATE;
import static com.athleteengine.engine.PropertyFixtures.UPPER;
import static com.athleteengine.engine.PropertyFixtures.boxing;
import static com.athleteengine.engine.PropertyFixtures.exercise;
import static com.athleteengine.engine.PropertyFixtures.gym;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.THURSDAY;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AcceptanceOrderPropertiesTest {

  private static final LocalDate THURSDAY_DATE = MONDAY_DATE.plusDays(3);
  private static final LocalDateTime AFTER_THURSDAY_BOXING = THURSDAY_DATE.atTime(10, 30);

  private final AdjustmentEngine engine = new AdjustmentEngine();

  enum Targets {
    REPS_IN_RESERVE,
    PERCENT,
    MIXED
  }

  @ParameterizedTest(name = "partner={0}, targets={1}, seed={2}")
  @MethodSource("scenarios")
  void acceptingR1AndR3InEitherOrderGivesTheSameWeek(boolean partner, Targets targets, long seed) {
    Random random = PropertyFixtures.random(seed);
    PrescribedSession thursday = gym("thu-gym", THURSDAY, FULL_BODY, prescription(random, targets));
    PrescribedSession saturday = gym("sat-gym", SATURDAY, UPPER, prescription(random, targets));
    List<PlannedSession> sessions = new ArrayList<>(List.of(boxing("thu-boxing", THURSDAY)));
    sessions.add(thursday);
    if (partner) {
      sessions.add(saturday);
    }
    PlanHistory history =
        new PlanHistory(
            List.of(new PlanVersion(MONDAY_DATE.minusYears(1).atStartOfDay(), new Plan(sessions))));
    SessionOccurrence target = new SessionOccurrence(THURSDAY_DATE, thursday);

    Evaluation r1First =
        acceptOneByOne(
            history,
            target,
            AdjustmentRule.R1_LOWER_BODY_CLASH,
            AdjustmentRule.R3_SYSTEMIC,
            partner);
    Evaluation r3First =
        acceptOneByOne(
            history,
            target,
            AdjustmentRule.R3_SYSTEMIC,
            AdjustmentRule.R1_LOWER_BODY_CLASH,
            partner);

    String scenario = "partner " + partner + ", targets " + targets + ", seed " + seed;
    assertThat(r1First.effectiveContents())
        .as(scenario)
        .containsKey(target.key())
        .isEqualTo(r3First.effectiveContents());
    assertThat(r1First.adjustments()).as(scenario).isEmpty();
    assertThat(r3First.adjustments()).as(scenario).isEmpty();
    assertThat(r1First.effectiveContent(target.key()).orElseThrow().prescription())
        .as(scenario)
        .isNotEqualTo(thursday.prescription());
  }

  static Stream<Arguments> scenarios() {
    return Stream.of(true, false)
        .flatMap(partner ->
            Stream.of(Targets.values())
                .flatMap(targets ->
                    Stream.iterate(1L, seed -> seed + 1)
                        .limit(20)
                        .map(seed -> Arguments.of(partner, targets, seed))));
  }

  /**
   * Accepts the proposal of {@code first}, then the one of {@code second} as the engine proposes it
   * after that, and returns the resulting Evaluation.
   */
  private Evaluation acceptOneByOne(
      PlanHistory history,
      SessionOccurrence target,
      AdjustmentRule first,
      AdjustmentRule second,
      boolean partner) {
    assertThat(evaluate(history, List.of()).adjustments())
        .filteredOn(adjustment -> adjustment.target().equals(target))
        .extracting(Adjustment::rule)
        .containsExactly(AdjustmentRule.R1_LOWER_BODY_CLASH, AdjustmentRule.R3_SYSTEMIC);

    List<DecidedAdjustment> decided = new ArrayList<>();
    for (AdjustmentRule rule : List.of(first, second)) {
      Adjustment proposal =
          evaluate(history, decided).adjustments().stream()
              .filter(adjustment -> adjustment.target().equals(target))
              .filter(adjustment -> adjustment.rule() == rule)
              .findFirst()
              .orElseThrow();
      if (rule == AdjustmentRule.R1_LOWER_BODY_CLASH) {
        assertThat(proposal.lever()).isEqualTo(partner ? Lever.EXCHANGE : Lever.CUT_VOLUME);
      }
      decided.add(DecidedAdjustment.accepted(proposal));
    }
    return evaluate(history, decided);
  }

  private Evaluation evaluate(PlanHistory history, List<DecidedAdjustment> decided) {
    LoggedSession hardConditioning =
        new LoggedSession(
            THURSDAY_DATE.atTime(9, 0),
            60,
            Optional.of(CONDITIONING),
            OptionalInt.of(9),
            Optional.of("thu-boxing"));
    return engine.evaluate(
        history,
        List.of(hardConditioning),
        List.of(),
        decided,
        RuleSettings.founderDefaults(),
        BOXING_FIRST,
        AFTER_THURSDAY_BOXING);
  }

  /** A lower-body exercise with sets to spare, then up to three of either region. */
  private static Prescription prescription(Random random, Targets targets) {
    List<PrescribedExercise> exercises = new ArrayList<>();
    int count = 2 + random.nextInt(3);
    for (int i = 0; i < count; i++) {
      boolean percent = targets == Targets.PERCENT || (targets == Targets.MIXED && i % 2 == 1);
      exercises.add(
          exercise(
              "Exercise " + i,
              i == 0 || random.nextBoolean() ? BodyRegion.LOWER_BODY : BodyRegion.UPPER_BODY,
              i == 0 ? 2 + random.nextInt(7) : 1 + random.nextInt(8),
              percent
                  ? new Intensity.PercentOfOneRepMax(40 + random.nextInt(61))
                  : new Intensity.RepsInReserve(random.nextInt(5))));
    }
    return new Prescription(exercises);
  }
}
