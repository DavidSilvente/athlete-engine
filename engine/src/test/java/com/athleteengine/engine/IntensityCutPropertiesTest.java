package com.athleteengine.engine;

import static com.athleteengine.engine.PropertyFixtures.exercise;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class IntensityCutPropertiesTest {

  private static final long SEED = 20_261_229L;

  @ParameterizedTest
  @MethodSource("loadCuts")
  void anRirTargetGainsExactlyTheAddedRepsInReserve(Fraction loadCut) {
    for (int added = 1; added <= 10; added++) {
      for (int reps = 0; reps <= 10; reps++) {
        PrescribedExercise planned =
            exercise("Squat", BodyRegion.LOWER_BODY, 3, new Intensity.RepsInReserve(reps));

        Prescription adjusted =
            cutOf(new IntensityCutSize(added, loadCut)).applyTo(new Prescription(List.of(planned)));

        assertThat(adjusted.exercises())
            .as("+%d RIR on %d", added, reps)
            .containsExactly(planned.withIntensity(new Intensity.RepsInReserve(reps + added)));
      }
    }
  }

  @ParameterizedTest
  @MethodSource("loadCuts")
  void aPercentTargetLosesTheLoadCutShareAndStaysAPercentage(Fraction loadCut) {
    for (double percent : percents()) {
      PrescribedExercise planned =
          exercise("Bench", BodyRegion.UPPER_BODY, 3, new Intensity.PercentOfOneRepMax(percent));

      PrescribedExercise adjusted =
          cutOf(new IntensityCutSize(2, loadCut))
              .applyTo(new Prescription(List.of(planned)))
              .exercises()
              .getFirst();

      String scenario = "seed " + SEED + ", cut " + loadCut + " of " + percent + " %";
      assertThat(adjusted).as(scenario).isEqualTo(planned.withIntensity(adjusted.intensity()));
      assertThat(adjusted.intensity())
          .as(scenario)
          .isInstanceOfSatisfying(
              Intensity.PercentOfOneRepMax.class,
              intensity ->
                  assertThat(intensity.percent())
                      .as(scenario)
                      .isCloseTo(
                          percent * (1 - (double) loadCut.numerator() / loadCut.denominator()),
                          within(1e-9))
                      .isLessThan(percent)
                      .isGreaterThan(0)
                      .isLessThanOrEqualTo(100));
    }
  }

  static List<Fraction> loadCuts() {
    return PropertyFixtures.properFractions(10);
  }

  /** Every whole percentage, then seeded fractional ones in [1, 100). */
  private static List<Double> percents() {
    List<Double> percents = new ArrayList<>();
    for (int percent = 1; percent <= 100; percent++) {
      percents.add((double) percent);
    }
    Random random = new Random(SEED);
    for (int i = 0; i < 100; i++) {
      percents.add(1 + 99 * random.nextDouble());
    }
    return percents;
  }

  private static IntensityCut cutOf(IntensityCutSize size) {
    return new IntensityCut(
        new SessionOccurrence(
            PropertyFixtures.MONDAY_DATE,
            PropertyFixtures.gym(
                "gym",
                PropertyFixtures.MONDAY_DATE.getDayOfWeek(),
                PropertyFixtures.FULL_BODY,
                new Prescription(List.of()))),
        size,
        new Prescription(List.of()),
        AdjustmentRule.R3_SYSTEMIC,
        "property");
  }
}
