package com.athleteengine.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ManualReductionTest {

  private static final OccurrenceKey KEY =
      new OccurrenceKey("thu-full-body", LocalDate.of(2026, 12, 17));

  @Test
  void repeatedIdenticalExercisesAreChosenByPosition() {
    var squat =
        new PrescribedExercise(
            "Back squat", BodyRegion.LOWER_BODY, 3, new Intensity.RepsInReserve(2));
    var content =
        new SessionContent(
            new SessionType(
                new Discipline("Gym"),
                "Full Body",
                new DemandProfile(
                    DemandProfile.Level.MEDIUM,
                    DemandProfile.Level.MEDIUM,
                    DemandProfile.Level.MEDIUM)),
            new Prescription(List.of(squat, squat)));

    var choices = ManualReduction.choices(KEY, content, List.of());

    assertThat(choices).extracting(ManualReduction::choice).doesNotHaveDuplicates().hasSize(2);
    for (int index = 0; index < 2; index++) {
      var reduced =
          ManualReduction.apply(KEY, content, List.of(), choices.get(index).choice()).orElseThrow();
      assertThat(reduced.prescription().exercises())
          .extracting(PrescribedExercise::sets)
          .containsExactlyElementsOf(index == 0 ? List.of(2, 3) : List.of(3, 2));
    }
  }
}
