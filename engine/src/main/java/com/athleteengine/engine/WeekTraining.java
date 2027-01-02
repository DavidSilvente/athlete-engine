package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import com.athleteengine.engine.DemandProfile.Axis;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * What some days' Logged sessions, planned and Unplanned, add up to; usually one week's. Per ADR
 * 0001 these are counts and sums to show; no Adjustment reads them.
 *
 * @param hits one per Session and demand axis it loaded
 * @param loadByDiscipline the summed Session load of each Discipline with a load logged, by name
 * @param sessions the Logged sessions with an effort, from the first to the last
 */
public record WeekTraining(
    List<Hit> hits, SortedMap<String, Integer> loadByDiscipline, List<Done> sessions) {

  /**
   * How much a Session loaded an axis, weakest first. Hard: its effort reaches the Athlete's hard
   * threshold and its Session type is high on the axis. Moderate: only one of high, or medium with
   * an effort reaching the threshold.
   */
  public enum Level {
    MODERATE,
    HARD
  }

  /** A Session loading {@code axis}. */
  public record Hit(Axis axis, DayOfWeek day, int effort, Level level) {
    public Hit {
      requireNonNull(axis);
      requireNonNull(day);
      requireNonNull(level);
    }
  }

  /**
   * A Logged session, named after its Session type, or its Discipline when that is unknown.
   *
   * @param occurrence the occurrence it is the log of; empty for an Unplanned session
   * @param loads how much it loaded each axis it loaded
   */
  public record Done(
      LocalDateTime start,
      int minutes,
      String title,
      int effort,
      Optional<OccurrenceKey> occurrence,
      Map<Axis, Level> loads) {
    public Done {
      requireNonNull(start);
      requireNonNull(title);
      requireNonNull(occurrence);
      loads = Map.copyOf(loads);
    }
  }

  public WeekTraining {
    hits = List.copyOf(hits);
    sessions = sessions.stream().sorted(Comparator.comparing(Done::start)).toList();
    loadByDiscipline = Collections.unmodifiableSortedMap(new TreeMap<>(loadByDiscipline));
  }

  /** The week's load: effort (CR-10) × minutes, summed over its Logged sessions. */
  public int load() {
    return loadByDiscipline.values().stream().mapToInt(Integer::intValue).sum();
  }

  /** The minutes trained in the week's {@code sessions}. */
  public int minutes() {
    return sessions.stream().mapToInt(Done::minutes).sum();
  }

  /**
   * The strongest load on {@code axis} on {@code day}, if any: hard beats moderate, then the
   * highest effort.
   */
  public Optional<Hit> strongest(Axis axis, DayOfWeek day) {
    return hits.stream()
        .filter(hit -> hit.axis() == axis && hit.day() == day)
        .max(Comparator.comparing(Hit::level).thenComparingInt(Hit::effort));
  }

  /** The highest effort of the hard Sessions hitting {@code axis} on {@code day}, if any did. */
  public OptionalInt hardEffort(Axis axis, DayOfWeek day) {
    return hits.stream()
        .filter(hit -> hit.axis() == axis && hit.day() == day && hit.level() == Level.HARD)
        .mapToInt(Hit::effort)
        .max();
  }

  /** How many hard Sessions hit {@code axis} in the week. */
  public int hardSessions(Axis axis) {
    return sessions(axis, Level.HARD);
  }

  /** How many Sessions loaded {@code axis} moderately in the week. */
  public int moderateSessions(Axis axis) {
    return sessions(axis, Level.MODERATE);
  }

  private int sessions(Axis axis, Level level) {
    return (int) hits.stream().filter(hit -> hit.axis() == axis && hit.level() == level).count();
  }
}
