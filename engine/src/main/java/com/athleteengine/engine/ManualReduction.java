package com.athleteengine.engine;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/** One exercise as shown to the Athlete. Never trust a submitted index or dose. */
public record ManualReduction(int index, String choice) {

  static List<ManualReduction> choices(OccurrenceKey key, SessionContent content, int position) {
    var exercises = content.prescription().exercises();
    return IntStream.range(0, exercises.size())
        .filter(i -> exercises.get(i).sets() > 1)
        .mapToObj(i -> new ManualReduction(i, position + ":" + choice(key, content, i)))
        .toList();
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
    return Base64.getUrlEncoder().encodeToString(fields.getBytes(StandardCharsets.UTF_8));
  }

  static Optional<SessionContent> apply(
      OccurrenceKey key, SessionContent content, int position, String choice) {
    // Match only the original point in this occurrence's accepted changes, never a later dose.
    if (!choice.startsWith(position + ":")) {
      return Optional.empty();
    }
    for (ManualReduction reduction : choices(key, content, position)) {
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
