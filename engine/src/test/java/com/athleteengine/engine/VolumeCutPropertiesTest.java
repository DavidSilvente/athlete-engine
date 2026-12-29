package com.athleteengine.engine;

import static com.athleteengine.engine.PropertyFixtures.exercise;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class VolumeCutPropertiesTest {

  private static final int MAX_SETS = 30;

  @ParameterizedTest
  @MethodSource("cuts")
  void eachAffectedExerciseKeepsTheFlooredRemainderButAtLeastOneSet(Fraction cut) {
    for (BodyRegion region : BodyRegion.values()) {
      for (int sets = 1; sets <= MAX_SETS; sets++) {
        Prescription planned = prescriptionWithEveryRegion(sets);

        List<PrescribedExercise> adjusted = cutOf(region, cut).applyTo(planned).exercises();

        String scenario = "cut " + cut + " of " + region + " with " + sets + " sets";
        int flooredRemainder =
            Math.floorDiv(sets * (cut.denominator() - cut.numerator()), cut.denominator());
        int kept = Math.max(1, flooredRemainder);
        assertThat(kept).as(scenario).isBetween(1, sets);
        List<PrescribedExercise> expected = new ArrayList<>();
        for (PrescribedExercise before : planned.exercises()) {
          expected.add(before.region() == region ? before.withSets(kept) : before);
        }
        assertThat(adjusted).as(scenario).containsExactlyElementsOf(expected);
      }
    }
  }

  static List<Fraction> cuts() {
    return PropertyFixtures.properFractions(6);
  }

  private static Prescription prescriptionWithEveryRegion(int sets) {
    return new Prescription(
        List.of(
            exercise("Squat", BodyRegion.LOWER_BODY, sets, new Intensity.RepsInReserve(2)),
            exercise("Bench", BodyRegion.UPPER_BODY, sets, new Intensity.PercentOfOneRepMax(75)),
            exercise("Lunge", BodyRegion.LOWER_BODY, sets, new Intensity.PercentOfOneRepMax(60)),
            exercise("Row", BodyRegion.UPPER_BODY, sets, new Intensity.RepsInReserve(1))));
  }

  private static VolumeCut cutOf(BodyRegion region, Fraction cut) {
    return new VolumeCut(
        new SessionOccurrence(
            PropertyFixtures.MONDAY_DATE,
            PropertyFixtures.gym(
                "gym",
                PropertyFixtures.MONDAY_DATE.getDayOfWeek(),
                PropertyFixtures.FULL_BODY,
                new Prescription(List.of()))),
        region,
        new VolumeCutSize(cut),
        new Prescription(List.of()),
        AdjustmentRule.R1_LOWER_BODY_CLASH,
        "property");
  }
}
