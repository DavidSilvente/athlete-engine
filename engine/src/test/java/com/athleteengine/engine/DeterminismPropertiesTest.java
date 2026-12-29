package com.athleteengine.engine;

import static com.athleteengine.engine.PropertyFixtures.BOXING_FIRST;
import static com.athleteengine.engine.PropertyFixtures.CONDITIONING;
import static com.athleteengine.engine.PropertyFixtures.FULL_BODY;
import static com.athleteengine.engine.PropertyFixtures.MONDAY_DATE;
import static com.athleteengine.engine.PropertyFixtures.UPPER;
import static com.athleteengine.engine.PropertyFixtures.boxing;
import static com.athleteengine.engine.PropertyFixtures.exercise;
import static com.athleteengine.engine.PropertyFixtures.gym;
import static com.athleteengine.engine.PropertyFixtures.shuffled;
import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class DeterminismPropertiesTest {

  private static final int SEEDS = 50;
  private static final LocalDate TUESDAY_DATE = MONDAY_DATE.plusDays(1);
  private static final LocalDate THURSDAY_DATE = MONDAY_DATE.plusDays(3);
  private static final LocalDateTime NOW = THURSDAY_DATE.atTime(10, 30);

  private static final PrescribedSession TUE_GYM = gym("tue-gym", TUESDAY, UPPER, sets(4));
  private static final PrescribedSession THU_GYM = gym("thu-gym", THURSDAY, FULL_BODY, sets(4));
  private static final PrescribedSession SAT_GYM = gym("sat-gym", SATURDAY, UPPER, sets(3));
  private static final PrescribedSession SUN_GYM = gym("sun-gym", SUNDAY, UPPER, sets(2));

  private static final List<PlannedSession> PLAN =
      List.of(
          boxing("tue-boxing", TUESDAY),
          TUE_GYM,
          boxing("thu-boxing", THURSDAY),
          THU_GYM,
          boxing("fri-boxing", FRIDAY),
          SAT_GYM,
          SUN_GYM);

  private static final List<LoggedSession> LOGS =
      List.of(
          log(TUESDAY_DATE.atTime(9, 0), 9, Optional.of("tue-boxing")),
          log(TUESDAY_DATE.plusDays(1).atTime(18, 0), 4, Optional.empty()),
          log(THURSDAY_DATE.atTime(9, 0), 8, Optional.of("thu-boxing")));

  private static final List<SkippedSession> SKIPPED =
      List.of(
          new SkippedSession(TUE_GYM.id(), TUESDAY_DATE),
          new SkippedSession("fri-boxing", MONDAY_DATE.plusDays(4)));

  /** Decisions on different occurrences, so their acceptance order cannot matter. */
  private static final List<DecidedAdjustment> DECIDED =
      List.of(
          DecidedAdjustment.accepted(volumeCut(SAT_GYM, 5, AdjustmentRule.R2_UPPER_BODY_CLASH)),
          DecidedAdjustment.accepted(volumeCut(SUN_GYM, 6, AdjustmentRule.R2_UPPER_BODY_CLASH)),
          DecidedAdjustment.rejected(volumeCut(THU_GYM, 3, AdjustmentRule.R1_LOWER_BODY_CLASH)));

  private final AdjustmentEngine engine = new AdjustmentEngine();

  @Test
  void theSameInputsGiveEqualEvaluations() {
    Evaluation evaluation = evaluate(PLAN, LOGS, SKIPPED, DECIDED);

    assertThat(evaluation.adjustments()).isNotEmpty();
    assertThat(evaluate(PLAN, LOGS, SKIPPED, DECIDED)).isEqualTo(evaluation);
  }

  @Test
  void theOrderOfThePlanSessionsDoesNotMatter() {
    Evaluation evaluation = evaluate(PLAN, LOGS, SKIPPED, DECIDED);

    for (long seed = 0; seed < SEEDS; seed++) {
      assertThat(evaluate(shuffled(PLAN, seed), LOGS, SKIPPED, DECIDED))
          .as("seed %d", seed)
          .isEqualTo(evaluation);
    }
  }

  @Test
  void theOrderOfTheSkippedSessionsDoesNotMatter() {
    Evaluation evaluation = evaluate(PLAN, LOGS, SKIPPED, DECIDED);

    for (long seed = 0; seed < SEEDS; seed++) {
      assertThat(evaluate(PLAN, LOGS, shuffled(SKIPPED, seed), DECIDED))
          .as("seed %d", seed)
          .isEqualTo(evaluation);
    }
  }

  @Test
  void theOrderOfDecisionsOnDifferentOccurrencesDoesNotMatter() {
    Evaluation evaluation = evaluate(PLAN, LOGS, SKIPPED, DECIDED);

    for (long seed = 0; seed < SEEDS; seed++) {
      assertThat(evaluate(PLAN, LOGS, SKIPPED, shuffled(DECIDED, seed)))
          .as("seed %d", seed)
          .isEqualTo(evaluation);
    }
  }

  @Test
  void theOrderOfTheLoggedSessionsDoesNotMatter() {
    Evaluation evaluation = evaluate(PLAN, LOGS, SKIPPED, DECIDED);

    for (long seed = 0; seed < SEEDS; seed++) {
      assertThat(evaluate(PLAN, shuffled(LOGS, seed), SKIPPED, DECIDED))
          .as("seed %d", seed)
          .isEqualTo(evaluation);
    }
  }

  private Evaluation evaluate(
      List<PlannedSession> plan,
      List<LoggedSession> logs,
      List<SkippedSession> skipped,
      List<DecidedAdjustment> decided) {
    return engine.evaluate(
        new PlanHistory(
            List.of(new PlanVersion(MONDAY_DATE.minusYears(1).atStartOfDay(), new Plan(plan)))),
        logs,
        skipped,
        decided,
        RuleSettings.founderDefaults().toBuilder().lookBackWindow(Duration.ofDays(3)).build(),
        BOXING_FIRST,
        NOW);
  }

  private static LoggedSession log(LocalDateTime start, int effort, Optional<String> planned) {
    return new LoggedSession(start, 60, Optional.of(CONDITIONING), OptionalInt.of(effort), planned);
  }

  private static VolumeCut volumeCut(
      PrescribedSession session, int daysAfterMonday, AdjustmentRule rule) {
    return new VolumeCut(
        new SessionOccurrence(MONDAY_DATE.plusDays(daysAfterMonday), session),
        BodyRegion.UPPER_BODY,
        RuleSettings.founderDefaults().volumeCut(),
        new Prescription(List.of()),
        rule,
        "decided");
  }

  private static Prescription sets(int sets) {
    return new Prescription(
        List.of(
            exercise("Squat", BodyRegion.LOWER_BODY, sets, new Intensity.RepsInReserve(2)),
            exercise("Press", BodyRegion.UPPER_BODY, sets, new Intensity.PercentOfOneRepMax(70))));
  }
}
