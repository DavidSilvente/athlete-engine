package com.athleteengine.web;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.SessionLog;
import com.athleteengine.engine.SessionType;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/** Logs a Session occurrence, or corrects its log, as entered. */
@Component
public class OccurrenceLogger {

  private final AthleteRepository athletes;
  private final Logbook logbook;
  private final Clock clock;
  private final TransactionOperations transactions;

  OccurrenceLogger(
      AthleteRepository athletes,
      Logbook logbook,
      Clock clock,
      TransactionOperations transactions) {
    this.athletes = athletes;
    this.logbook = logbook;
    this.clock = clock;
    this.transactions = transactions;
  }

  /**
   * Logs the occurrence {@code key} with a listed Session type, {@code typeName}, or with a new one
   * defined by {@code newType} in the same transaction.
   *
   * @throws IllegalArgumentException with the message for the Athlete, when the input is invalid
   * @throws IllegalStateException with that message, when the occurrence's state refuses the log
   */
  public void log(
      AthleteId athlete,
      OccurrenceKey key,
      Optional<Integer> effort,
      Optional<Integer> minutes,
      Optional<String> typeName,
      NewSessionTypeForm newType) {
    LocalDateTime now = LocalDateTime.now(clock);
    write(
        athlete,
        key,
        effort,
        minutes,
        typeName,
        newType,
        log -> logbook.log(athlete, key, log, now));
  }

  /** Corrects the log of the occurrence {@code key}, entered and refused as in {@link #log}. */
  public void correct(
      AthleteId athlete,
      OccurrenceKey key,
      Optional<Integer> effort,
      Optional<Integer> minutes,
      Optional<String> typeName,
      NewSessionTypeForm newType) {
    write(
        athlete,
        key,
        effort,
        minutes,
        typeName,
        newType,
        log -> logbook.correct(athlete, key, log));
  }

  private void write(
      AthleteId athlete,
      OccurrenceKey key,
      Optional<Integer> effort,
      Optional<Integer> minutes,
      Optional<String> typeName,
      NewSessionTypeForm newType,
      Consumer<SessionLog> save) {
    Optional<String> refusal = new Forms.EffortAndMinutes(effort, minutes).refusal();
    if (refusal.isPresent()) {
      throw new IllegalArgumentException(refusal.get());
    }
    if (typeName.isPresent() && !newType.isBlank()) {
      throw new IllegalArgumentException(
          "Choose a listed Session type or define a new one, not both.");
    }
    Optional<SessionType> type =
        typeName.flatMap(name ->
            logbook.sessionTypesOf(athlete, key).stream()
                .filter(t -> t.name().equals(name))
                .findFirst());
    if (typeName.isPresent() && type.isEmpty()) {
      throw new IllegalArgumentException("Unknown Session type: " + typeName.get());
    }
    int rating = effort.orElseThrow();
    int duration = minutes.orElseThrow();
    if (newType.isBlank()) {
      save.accept(new SessionLog(rating, duration, type));
      return;
    }
    if (!(logbook.occurrence(athlete, key).planned() instanceof FixedSession fixed)) {
      throw new IllegalArgumentException(
          "Only a Fixed session can define a new Session type here.");
    }
    SessionType proposed =
        new NewSessionTypeForm(
                fixed.discipline().name(),
                newType.name(),
                newType.systemic(),
                newType.lowerBody(),
                newType.upperBodyImpact())
            .sessionType();
    transactions.executeWithoutResult(status -> {
      SessionType defined = athletes.defineSessionType(athlete, proposed);
      save.accept(new SessionLog(rating, duration, Optional.of(defined)));
    });
  }
}
