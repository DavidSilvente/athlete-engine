package com.athleteengine.engine;

import static com.athleteengine.engine.PropertyFixtures.exercise;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ManualReductionPropertiesTest {

  private static final long SEED = 20_261_229L;
  private static final int MAX_SETS = 30;
  private static final OccurrenceKey KEY = new OccurrenceKey("gym", PropertyFixtures.MONDAY_DATE);

  @Test
  void anExerciseIsOfferedIfAndOnlyIfItHasMoreThanOneSetAndLosesExactlyOne() {
    for (List<Integer> sets : setCounts()) {
      SessionContent content = contentWith(sets);

      List<ManualReduction> choices = ManualReduction.choices(KEY, content, List.of());

      String scenario = "seed " + SEED + ", sets " + sets;
      assertThat(choices)
          .as(scenario)
          .extracting(ManualReduction::index)
          .containsExactlyElementsOf(
              IntStream.range(0, sets.size()).filter(i -> sets.get(i) > 1).boxed().toList());
      for (ManualReduction choice : choices) {
        SessionContent reduced =
            ManualReduction.apply(KEY, content, List.of(), choice.choice()).orElseThrow();

        List<PrescribedExercise> expected = new ArrayList<>(content.prescription().exercises());
        PrescribedExercise before = expected.get(choice.index());
        expected.set(choice.index(), before.withSets(before.sets() - 1));
        assertThat(reduced.type()).as(scenario).isEqualTo(content.type());
        assertThat(reduced.prescription().exercises())
            .as(scenario + ", reducing " + choice.index())
            .containsExactlyElementsOf(expected);
      }
    }
  }

  @Test
  void repeatedReductionsStopAtOneSetPerExercise() {
    for (List<Integer> sets : setCounts()) {
      SessionContent content = contentWith(sets);
      int reductions = 0;

      for (List<ManualReduction> choices = ManualReduction.choices(KEY, content, List.of());
          !choices.isEmpty();
          choices = ManualReduction.choices(KEY, content, List.of())) {
        content =
            ManualReduction.apply(KEY, content, List.of(), choices.getFirst().choice())
                .orElseThrow();
        reductions++;
      }

      String scenario = "seed " + SEED + ", sets " + sets;
      assertThat(content.prescription().exercises())
          .as(scenario)
          .hasSize(sets.size())
          .allSatisfy(exercise -> assertThat(exercise.sets()).isEqualTo(1));
      assertThat(reductions)
          .as(scenario)
          .isEqualTo(sets.stream().mapToInt(count -> count - 1).sum());
    }
  }

  /** Every single set count, then seeded mixes of two to five exercises. */
  private static List<List<Integer>> setCounts() {
    List<List<Integer>> counts = new ArrayList<>();
    for (int sets = 1; sets <= MAX_SETS; sets++) {
      counts.add(List.of(sets));
    }
    Random random = new Random(SEED);
    for (int i = 0; i < 200; i++) {
      counts.add(
          IntStream.range(0, 2 + random.nextInt(4))
              .mapToObj(exercise -> 1 + random.nextInt(random.nextBoolean() ? 2 : MAX_SETS))
              .toList());
    }
    return counts;
  }

  private static SessionContent contentWith(List<Integer> sets) {
    return new SessionContent(
        PropertyFixtures.FULL_BODY,
        new Prescription(
            IntStream.range(0, sets.size())
                .mapToObj(i ->
                    exercise(
                        "Exercise " + i,
                        i % 2 == 0 ? BodyRegion.LOWER_BODY : BodyRegion.UPPER_BODY,
                        sets.get(i),
                        new Intensity.RepsInReserve(2)))
                .toList()));
  }
}
