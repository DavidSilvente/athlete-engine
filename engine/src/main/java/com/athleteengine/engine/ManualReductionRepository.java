package com.athleteengine.engine;

import java.time.LocalDate;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Athlete choices, independent of decisions about engine proposals. */
public interface ManualReductionRepository {
  Map<OccurrenceKey, String> datedBetween(AthleteId athlete, LocalDate from, LocalDate to);

  /** Revalidate and store one choice under the Plan, decision and occurrence locks. */
  boolean saveIfCurrent(
      AthleteId athlete, OccurrenceKey key, String choice, BooleanSupplier current);
}
