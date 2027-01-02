package com.athleteengine.web;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.UnplannedSessionLog;
import com.athleteengine.web.OccurrenceViews.DemandView;
import java.net.URLEncoder;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Logs, corrects and removes an Unplanned session as entered, and offers what to choose from. */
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
    logbook.logUnplanned(
        athlete,
        entered(athlete, date, time, effort, minutes, typeName, newType),
        LocalDateTime.now(clock));
  }

  /**
   * Replaces the Unplanned session starting at {@code start}, entered and refused as in {@link
   * #log}, and returns it as it is now.
   *
   * @throws NoSuchElementException when there is none
   */
  public UnplannedView correct(
      AthleteId athlete,
      LocalDateTime start,
      Optional<String> date,
      Optional<String> time,
      Optional<Integer> effort,
      Optional<Integer> minutes,
      Optional<String> typeName,
      NewSessionTypeForm newType) {
    UnplannedSessionLog log = entered(athlete, date, time, effort, minutes, typeName, newType);
    return view(logbook.correctUnplanned(athlete, start, log, LocalDateTime.now(clock)));
  }

  /**
   * Deletes the Unplanned session starting at {@code start} and returns what it was.
   *
   * @throws NoSuchElementException when there is none
   */
  public UnplannedView remove(AthleteId athlete, LocalDateTime start) {
    return view(logbook.removeUnplanned(athlete, start));
  }

  /**
   * The Unplanned session starting at {@code start}.
   *
   * @throws NoSuchElementException when there is none
   */
  public UnplannedView view(AthleteId athlete, LocalDateTime start) {
    return view(logbook.unplannedSession(athlete, start));
  }

  private static UnplannedView view(LoggedSession logged) {
    Optional<SessionType> type = logged.type();
    return new UnplannedView(
        logged.start().toLocalDate(),
        logged.start().toLocalTime().truncatedTo(ChronoUnit.MINUTES).toString(),
        logged.minutes(),
        logged.effort().isPresent() ? logged.effort().getAsInt() : null,
        type.map(SessionTypeOption::valueFor).orElse(null),
        type.map(SessionType::displayName).orElse(null),
        type.map(OccurrenceViews::demand).orElse(null));
  }

  private UnplannedSessionLog entered(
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
    return new UnplannedSessionLog(start, minutes.orElseThrow(), type, effort.orElseThrow());
  }

  private SessionType listed(AthleteId athlete, String value) {
    return logbook.sessionTypes(athlete).stream()
        .filter(defined -> SessionTypeOption.valueFor(defined).equals(value))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown Session type: " + value));
  }

  /** To the minute, which is what tells one Unplanned session from another. */
  private static LocalDateTime start(Optional<String> date, Optional<String> time) {
    try {
      return LocalDate.parse(date.orElse("").strip())
          .atTime(LocalTime.parse(time.orElse("").strip()).truncatedTo(ChronoUnit.MINUTES));
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("Enter the date and time it started.", e);
    }
  }

  /**
   * An Unplanned session as logged.
   *
   * @param effort null when it was logged without one
   * @param sessionType its option's value; null, like {@code title} and {@code demand}, when it was
   *     logged without one
   */
  public record UnplannedView(
      LocalDate date,
      String time,
      int minutes,
      Integer effort,
      String sessionType,
      String title,
      DemandView demand) {}

  /**
   * A listed Session type: the {@code value} to send back, which names its Discipline and name
   * unambiguously however they are spelled, the {@code label} shown, its display name, and what
   * both are made of.
   */
  public record SessionTypeOption(
      String value, String label, String discipline, String name, DemandView demand) {

    static SessionTypeOption of(SessionType type) {
      return new SessionTypeOption(
          valueFor(type),
          type.displayName(),
          type.discipline().name(),
          type.name(),
          OccurrenceViews.demand(type));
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
