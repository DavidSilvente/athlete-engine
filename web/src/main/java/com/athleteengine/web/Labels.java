package com.athleteengine.web;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Intensity;
import com.athleteengine.engine.Intensity.PercentOfOneRepMax;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.IntensityCut;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.PrescribedExercise;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.Prescription;
import com.athleteengine.engine.SessionContent;
import com.athleteengine.engine.SessionExchange;
import com.athleteengine.engine.VolumeCut;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** How the pages name days, Sessions and Prescriptions. */
public final class Labels {

  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

  private Labels() {}

  /** E.g. "Thu 17 Dec". */
  static String day(LocalDate date) {
    return DAY.format(date);
  }

  /** A demand axis, as accumulation.html names it. */
  public static String axis(Axis axis) {
    return switch (axis) {
      case SYSTEMIC -> "Systemic";
      case LOWER_BODY -> "Lower body";
      case UPPER_BODY_IMPACT -> "Upper body / impact";
    };
  }

  /** The Lever of an Adjustment, as the pages name it. */
  static String lever(Adjustment adjustment) {
    return switch (adjustment) {
      case SessionExchange exchange -> "Exchange";
      case VolumeCut cut -> "Cut volume";
      case IntensityCut cut -> "Cut intensity";
    };
  }

  /** The Discipline's first two letters, e.g. "BO". */
  static String badge(PlannedSession planned, Optional<SessionContent> effective) {
    String discipline =
        effective.map(content -> content.type().discipline()).orElseGet(planned::discipline).name();
    return discipline.substring(0, Math.min(2, discipline.length())).toUpperCase(Locale.ENGLISH);
  }

  /** E.g. "Boxing" for a Fixed session, "Gym · Full Body" for a planned one. */
  static String title(PlannedSession planned) {
    return switch (planned) {
      case FixedSession fixed -> fixed.discipline().name();
      case PrescribedSession prescribed -> prescribed.type().displayName();
    };
  }

  /**
   * The title of an occurrence as it will be done: its Effective content's Session type, or the
   * Plan's when it has none (a Fixed session, or one outside last, this and next week).
   */
  static String title(PlannedSession planned, Optional<SessionContent> effective) {
    return effective.map(content -> content.type().displayName()).orElseGet(() -> title(planned));
  }

  /** The exercises of an occurrence as it will be done: its Effective content's, or the Plan's. */
  static List<ExerciseView> exercises(PlannedSession planned, Optional<SessionContent> effective) {
    return effective
        .map(SessionContent::prescription)
        .or(() ->
            planned instanceof PrescribedSession prescribed
                ? Optional.of(prescribed.prescription())
                : Optional.empty())
        .map(Labels::exercises)
        .orElse(List.of());
  }

  /** The page of a Session occurrence, e.g. "/sessions/thu-boxing/2026-12-17". */
  static String path(OccurrenceKey key) {
    return "/sessions/" + key.plannedSessionId() + "/" + key.date();
  }

  static List<ExerciseView> exercises(Prescription prescription) {
    return prescription.exercises().stream().map(Labels::exercise).toList();
  }

  /** E.g. "Back squat: 4 × 80% 1RM" or "Romanian deadlift: 3 × RIR 2". */
  private static ExerciseView exercise(PrescribedExercise exercise) {
    return new ExerciseView(
        exercise.name(), exercise.sets() + " × " + intensity(exercise.intensity()));
  }

  private static String intensity(Intensity intensity) {
    return switch (intensity) {
      case RepsInReserve rir -> "RIR " + rir.reps();
      case PercentOfOneRepMax percent ->
          BigDecimal.valueOf(percent.percent()).stripTrailingZeros().toPlainString() + "% 1RM";
    };
  }

  public record ExerciseView(String name, String dose) {}
}
