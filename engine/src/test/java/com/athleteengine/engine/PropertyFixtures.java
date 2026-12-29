package com.athleteengine.engine;

import com.athleteengine.engine.DemandProfile.Level;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/** Shared scenario pieces of the property tests. */
final class PropertyFixtures {

  static final Discipline BOXING = new Discipline("Boxing");
  static final Discipline GYM = new Discipline("Gym");
  static final DisciplinePriority BOXING_FIRST = new DisciplinePriority(List.of(BOXING, GYM));

  static final SessionType CONDITIONING =
      new SessionType(
          BOXING, "Conditioning", new DemandProfile(Level.HIGH, Level.HIGH, Level.MEDIUM));
  static final SessionType FULL_BODY =
      new SessionType(GYM, "Full Body", new DemandProfile(Level.MEDIUM, Level.HIGH, Level.MEDIUM));
  static final SessionType UPPER =
      new SessionType(GYM, "Upper", new DemandProfile(Level.MEDIUM, Level.LOW, Level.HIGH));

  static final LocalDate MONDAY_DATE = LocalDate.of(2026, 12, 7);

  private PropertyFixtures() {}

  /** Every proper, non-zero fraction with a denominator up to {@code maxDenominator}. */
  static List<Fraction> properFractions(int maxDenominator) {
    return IntStream.rangeClosed(2, maxDenominator)
        .boxed()
        .flatMap(denominator ->
            IntStream.range(1, denominator)
                .mapToObj(numerator -> new Fraction(numerator, denominator)))
        .toList();
  }

  static PrescribedExercise exercise(
      String name, BodyRegion region, int sets, Intensity intensity) {
    return new PrescribedExercise(name, region, sets, intensity);
  }

  static PrescribedSession gym(
      String id, DayOfWeek day, SessionType type, Prescription prescription) {
    return new PrescribedSession(
        id, type, day, LocalTime.of(17, 0), Duration.ofMinutes(75), prescription);
  }

  static FixedSession boxing(String id, DayOfWeek day) {
    return new FixedSession(id, BOXING, day, LocalTime.of(9, 0), Duration.ofMinutes(60));
  }

  /** Scrambled, because {@code new Random} of small seeds starts with almost the same values. */
  static Random random(long seed) {
    return new Random(new Random(seed).nextLong());
  }

  static <T> List<T> shuffled(List<T> list, long seed) {
    List<T> copy = new ArrayList<>(list);
    Collections.shuffle(copy, random(seed));
    return copy;
  }
}
