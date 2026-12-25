package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import com.athleteengine.engine.DemandProfile.Axis;
import java.time.DayOfWeek;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * What one week's Logged sessions, planned and Unplanned, add up to. Per ADR 0001 these are counts
 * and sums to show; no Adjustment reads them.
 *
 * @param hardHits one per hard Session and demand axis it hit: its effort reaches the Athlete's
 *     hard threshold and its Session type is high on that axis
 * @param loadByDiscipline the summed Session load of each Discipline with a load logged, by name
 */
public record WeekTraining(List<HardHit> hardHits, SortedMap<String, Integer> loadByDiscipline) {

  /** A hard Session hitting {@code axis}. */
  public record HardHit(Axis axis, DayOfWeek day, int effort) {
    public HardHit {
      requireNonNull(axis);
      requireNonNull(day);
    }
  }

  public WeekTraining {
    hardHits = List.copyOf(hardHits);
    loadByDiscipline = Collections.unmodifiableSortedMap(new TreeMap<>(loadByDiscipline));
  }

  /** The week's load: effort (CR-10) × minutes, summed over its Logged sessions. */
  public int load() {
    return loadByDiscipline.values().stream().mapToInt(Integer::intValue).sum();
  }

  /** The highest effort of the hard Sessions hitting {@code axis} on {@code day}, if any did. */
  public OptionalInt hardEffort(Axis axis, DayOfWeek day) {
    return hardHits.stream()
        .filter(hit -> hit.axis() == axis && hit.day() == day)
        .mapToInt(HardHit::effort)
        .max();
  }

  /** How many hard Sessions hit {@code axis} in the week. */
  public int hardSessions(Axis axis) {
    return (int) hardHits.stream().filter(hit -> hit.axis() == axis).count();
  }
}
