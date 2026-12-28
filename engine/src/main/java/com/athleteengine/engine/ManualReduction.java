package com.athleteengine.engine;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/** One exercise as shown to the Athlete. Never trust a submitted index or dose. */
public record ManualReduction(int index, String choice) {

  static List<ManualReduction> choices(
      OccurrenceKey key, SessionContent content, List<AdjustmentKey> applied) {
    String sequence = sequence(applied);
    var exercises = content.prescription().exercises();
    return IntStream.range(0, exercises.size())
        .filter(i -> exercises.get(i).sets() > 1)
        .mapToObj(i -> new ManualReduction(i, sequence + ":" + choice(key, content, i)))
        .toList();
  }

  /** Encode each stable decision key in order, target first. Base64 IDs cannot contain dots. */
  private static String sequence(List<AdjustmentKey> applied) {
    var fields = new ArrayList<String>();
    for (AdjustmentKey decision : applied) {
      fields.add(decision.rule().name());
      fields.add(decision.lever().name());
      fields.add(Integer.toString(decision.occurrences().size()));
      for (OccurrenceKey side : decision.occurrences()) {
        fields.add(encode(side.plannedSessionId()));
        fields.add(side.date().toString());
      }
    }
    return String.join(".", fields);
  }

  private static String encode(String value) {
    return Base64.getUrlEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
  }

  /** Include position for repeated exercises, and identity and dose for stale forms and replay. */
  private static String choice(OccurrenceKey key, SessionContent content, int index) {
    var exercise = content.prescription().exercises().get(index);
    String intensity =
        switch (exercise.intensity()) {
          case Intensity.RepsInReserve rir -> "rir:" + rir.reps();
          case Intensity.PercentOfOneRepMax percent -> "percent:" + percent.percent();
        };
    String fields =
        String.join(
            "\0",
            key.plannedSessionId(),
            key.date().toString(),
            content.type().discipline().name(),
            content.type().name(),
            Integer.toString(index),
            exercise.name(),
            exercise.region().name(),
            Integer.toString(exercise.sets()),
            intensity);
    return encode(fields);
  }

  static Optional<SessionContent> apply(
      OccurrenceKey key, SessionContent content, List<AdjustmentKey> applied, String choice) {
    for (ManualReduction reduction : choices(key, content, applied)) {
      if (reduction.choice().equals(choice)) {
        var exercises = new ArrayList<>(content.prescription().exercises());
        var exercise = exercises.get(reduction.index());
        exercises.set(reduction.index(), exercise.withSets(exercise.sets() - 1));
        return Optional.of(content.withPrescription(new Prescription(exercises)));
      }
    }
    return Optional.empty();
  }
}
