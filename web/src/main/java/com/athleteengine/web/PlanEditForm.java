package com.athleteengine.web;

import com.athleteengine.engine.BodyRegion;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.Intensity;
import com.athleteengine.engine.Intensity.PercentOfOneRepMax;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.PrescribedExercise;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.SessionType;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.util.MultiValueMap;

/** Keeps the submitted text separate from the domain values we validate at save time. */
public record PlanEditForm(
    String base,
    String session,
    String choice,
    String day,
    String time,
    String minutes,
    List<ExerciseRow> rows) {

  static PlanEditForm open(String base, Optional<PlannedSession> selected) {
    if (selected.isEmpty()) {
      return new PlanEditForm(base, "", "", "", "", "", List.of());
    }
    var planned = selected.get();
    var prescribed = planned instanceof PrescribedSession pre ? pre : null;
    return new PlanEditForm(
        base,
        planned.id(),
        prescribed == null ? key(planned.discipline()) : key(prescribed.type()),
        planned.day().name(),
        planned.time().toString(),
        Long.toString(planned.duration().toMinutes()),
        prescribed == null
            ? List.of()
            : prescribed.prescription().exercises().stream().map(ExerciseRow::from).toList());
  }

  static PlanEditForm submitted(MultiValueMap<String, String> form) {
    var columns =
        List.of("name", "region", "sets", "intensityKind", "intensity").stream()
            .map(key -> form.getOrDefault(key, List.of()))
            .toList();
    int count = columns.stream().mapToInt(List::size).max().orElse(0);
    List<ExerciseRow> rows = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      rows.add(
          new ExerciseRow(
              at(columns.get(0), i),
              at(columns.get(1), i),
              at(columns.get(2), i),
              at(columns.get(3), i),
              at(columns.get(4), i)));
    }
    return new PlanEditForm(
        value(form, "base"),
        value(form, "session"),
        value(form, "choice"),
        value(form, "day"),
        value(form, "time"),
        value(form, "minutes"),
        rows);
  }

  private static String at(List<String> values, int index) {
    return index < values.size() ? values.get(index) : "";
  }

  static String value(MultiValueMap<String, String> form, String key) {
    return form.getFirst(key) == null ? "" : form.getFirst(key);
  }

  Optional<LocalDateTime> baseVersion() {
    try {
      return base.isEmpty() ? Optional.empty() : Optional.of(LocalDateTime.parse(base));
    } catch (DateTimeException e) {
      throw new IllegalArgumentException("Invalid Plan version. Reload the editor before saving.");
    }
  }

  static String key(Discipline discipline) {
    return "fixed:" + discipline.name();
  }

  static String key(SessionType type) {
    // Length prefix keeps the key unambiguous even when a catalog name contains a colon.
    String discipline = type.discipline().name();
    return "type:" + discipline.length() + ":" + discipline + ":" + type.name();
  }

  static int whole(String entered, String message) {
    return Forms.wholeNumber(entered).orElseThrow(() -> new IllegalArgumentException(message));
  }

  DayOfWeek weekday() {
    return selection(DayOfWeek.class, day, "Choose a day of the week.");
  }

  LocalTime start() {
    try {
      return LocalTime.parse(time.strip());
    } catch (DateTimeException e) {
      throw new IllegalArgumentException("Enter a start time such as 09:00.");
    }
  }

  private static <E extends Enum<E>> E selection(Class<E> type, String value, String message) {
    try {
      return Enum.valueOf(type, value);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException(message);
    }
  }

  public record ExerciseRow(
      String name, String region, String sets, String kind, String intensity) {
    public static ExerciseRow blank() {
      return new ExerciseRow("", "", "", "", "");
    }

    static ExerciseRow from(PrescribedExercise exercise) {
      String kind = exercise.intensity() instanceof RepsInReserve ? "RIR" : "PERCENT";
      String intensity =
          switch (exercise.intensity()) {
            case RepsInReserve rir -> Integer.toString(rir.reps());
            case PercentOfOneRepMax percent -> Double.toString(percent.percent());
          };
      return new ExerciseRow(
          exercise.name(),
          exercise.region().name(),
          Integer.toString(exercise.sets()),
          kind,
          intensity);
    }

    PrescribedExercise prescription() {
      return new PrescribedExercise(
          name,
          selection(BodyRegion.class, region, "Choose a body region."),
          whole(sets, "Enter sets as a whole number."),
          target());
    }

    private Intensity target() {
      return switch (kind) {
        case "RIR" -> new RepsInReserve(whole(intensity, "Enter RIR as a whole number."));
        case "PERCENT" -> new PercentOfOneRepMax(percent());
        default -> throw new IllegalArgumentException("Choose RIR or % 1RM.");
      };
    }

    private double percent() {
      try {
        return Double.parseDouble(intensity.strip());
      } catch (NumberFormatException e) {
        throw new IllegalArgumentException("Enter % 1RM as a number.");
      }
    }
  }
}
