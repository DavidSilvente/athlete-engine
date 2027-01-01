package com.athleteengine.web;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.UnplannedSessionLog;
import java.net.URLEncoder;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Logs an Unplanned session as entered on its page or sent to the API, and what it offers. */
@Component
public class UnplannedLogger {

  private final Logbook logbook;
  private final Clock clock;

  UnplannedLogger(Logbook logbook, Clock clock) {
    this.logbook = logbook;
    this.clock = clock;
  }

  /** Now, to the minute: the start offered. */
  public LocalDateTime now() {
    return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
  }

  /** The Athlete's Session types, to list. */
  public List<SessionTypeOption> sessionTypes(AthleteId athlete) {
    return logbook.sessionTypes(athlete).stream().map(SessionTypeOption::of).toList();
  }

  /** The names of the Disciplines of the Athlete's Session types, to suggest. */
  public List<String> disciplines(AthleteId athlete) {
    return logbook.sessionTypes(athlete).stream()
        .map(type -> type.discipline().name())
        .distinct()
        .sorted()
        .toList();
  }

  /**
   * Logs an Unplanned session with a listed Session type, {@code typeName} being its option's
   * value, or with a new one defined by {@code newType}. Logging the same one again stores nothing.
   *
   * @throws IllegalArgumentException with the message for the Athlete, when the input is invalid
   * @throws IllegalStateException with that message, when it has not started yet
   */
  public void log(
      AthleteId athlete,
      Optional<String> date,
      Optional<String> time,
      Optional<Integer> effort,
      Optional<Integer> minutes,
      Optional<String> typeName,
      NewSessionTypeForm newType) {
    LocalDateTime start = start(date, time);
    Optional<String> refusal = new Forms.EffortAndMinutes(effort, minutes).refusal();
    if (refusal.isPresent()) {
      throw new IllegalArgumentException(refusal.get());
    }
    if (typeName.isPresent() && !newType.isBlank()) {
      throw new IllegalArgumentException(
          "Choose a listed Session type or define a new one, not both.");
    }
    SessionType type =
        typeName.isPresent() ? listed(athlete, typeName.get()) : newType.sessionType();
    logbook.logUnplanned(
        athlete,
        new UnplannedSessionLog(start, minutes.orElseThrow(), type, effort.orElseThrow()),
        LocalDateTime.now(clock));
  }

  private SessionType listed(AthleteId athlete, String value) {
    return logbook.sessionTypes(athlete).stream()
        .filter(defined -> SessionTypeOption.valueFor(defined).equals(value))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown Session type: " + value));
  }

  private static LocalDateTime start(Optional<String> date, Optional<String> time) {
    try {
      return LocalDate.parse(date.orElse("").strip())
          .atTime(LocalTime.parse(time.orElse("").strip()));
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("Enter the date and time it started.", e);
    }
  }

  /**
   * A listed Session type: the {@code value} to send back, which names its Discipline and name
   * unambiguously however they are spelled, and the {@code label} shown, its display name.
   */
  public record SessionTypeOption(String value, String label) {

    static SessionTypeOption of(SessionType type) {
      return new SessionTypeOption(valueFor(type), type.displayName());
    }

    /**
     * Its Discipline and name, each URL-encoded, joined by ":", which URL encoding never leaves
     * bare: e.g. "Boxing:Sparring".
     */
    static String valueFor(SessionType type) {
      return URLEncoder.encode(type.discipline().name(), UTF_8)
          + ":"
          + URLEncoder.encode(type.name(), UTF_8);
    }
  }
}
