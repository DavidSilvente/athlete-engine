package com.athleteengine.persistence;

import static com.athleteengine.engine.DemandProfile.Level.HIGH;
import static com.athleteengine.engine.DemandProfile.Level.LOW;
import static com.athleteengine.engine.DemandProfile.Level.MEDIUM;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.UnplannedSessionConflictException;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JdbcLoggedSessionRepository.class, JdbcAthleteRepository.class})
class JdbcLoggedSessionRepositoryIT {

  private static final Discipline BOXING = new Discipline("Boxeo");
  private static final SessionType CONDITIONING =
      new SessionType(BOXING, "Acondicionamiento", new DemandProfile(HIGH, HIGH, MEDIUM));
  private static final LocalDateTime THURSDAY_9 = LocalDateTime.of(2026, 12, 17, 9, 0);

  @Autowired LoggedSessionRepository logs;
  @Autowired AthleteRepository athletes;
  @Autowired JdbcClient jdbc;

  private AthleteId founder;

  @BeforeEach
  void findFounder() {
    founder = athletes.soleAthlete();
  }

  @Test
  void logsComeBackAsSavedInStartOrder() {
    var unplannedRun =
        new LoggedSession(
            THURSDAY_9.plusHours(10), 30, Optional.empty(), OptionalInt.empty(), Optional.empty());
    var conditioning =
        new LoggedSession(
            THURSDAY_9,
            60,
            Optional.of(CONDITIONING),
            OptionalInt.of(8),
            Optional.of("thu-boxing"));
    var restingEffort =
        new LoggedSession(
            THURSDAY_9.plusHours(2), 20, Optional.empty(), OptionalInt.of(0), Optional.empty());

    logs.save(founder, unplannedRun);
    logs.save(founder, conditioning);
    logs.save(founder, restingEffort);

    assertThat(logs.startedBetween(founder, THURSDAY_9, THURSDAY_9.plusDays(1)))
        .containsExactly(conditioning, restingEffort, unplannedRun);
  }

  @Test
  void returnsOnlyLogsStartingInsideTheWindow() {
    var before = log(THURSDAY_9.minusMinutes(1));
    var atStart = log(THURSDAY_9);
    var atEnd = log(THURSDAY_9.plusHours(24));
    logs.save(founder, before);
    logs.save(founder, atStart);
    logs.save(founder, atEnd);

    assertThat(logs.startedBetween(founder, THURSDAY_9, THURSDAY_9.plusHours(24)))
        .containsExactly(atStart);
  }

  @Test
  void refusesASessionTypeTheAthleteHasNotDefined() {
    var unknown = new SessionType(BOXING, "Pads", new DemandProfile(LOW, LOW, HIGH));

    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logs.save(
                founder,
                new LoggedSession(
                    THURSDAY_9, 60, Optional.of(unknown), OptionalInt.of(5), Optional.empty())));
  }

  @Test
  void aSecondUnplannedLogStartingInTheSameMinuteIsAConflict() {
    logs.save(founder, log(THURSDAY_9));

    assertThatExceptionOfType(UnplannedSessionConflictException.class)
        .isThrownBy(() -> logs.save(founder, log(THURSDAY_9.plusSeconds(30))))
        .satisfies(conflict -> assertThat(conflict.start()).isEqualTo(THURSDAY_9.plusSeconds(30)));
  }

  @Test
  void unplannedLogsStartingInOtherMinutesAreNotRefused() {
    logs.save(founder, log(THURSDAY_9));
    logs.save(founder, log(THURSDAY_9.plusMinutes(1)));

    assertThat(logs.startedBetween(founder, THURSDAY_9, THURSDAY_9.plusDays(1))).hasSize(2);
  }

  @Test
  void anUnplannedLogMayStartWhenAPlannedLogStarted() {
    logs.save(founder, plannedLog("thu-boxing", THURSDAY_9));
    logs.save(founder, log(THURSDAY_9));

    assertThat(logs.startedBetween(founder, THURSDAY_9, THURSDAY_9.plusDays(1))).hasSize(2);
  }

  @Test
  void theDatabaseRefusesASecondUnplannedLogInAMinuteThatBypassesTheRepository() {
    String insert =
        "insert into logged_session (athlete_id, started_at, minutes) values (?, ?, 60)";
    jdbc.sql(insert).params(founder.value(), THURSDAY_9).update();

    assertThatExceptionOfType(DuplicateKeyException.class)
        .isThrownBy(
            () -> jdbc.sql(insert).params(founder.value(), THURSDAY_9.plusSeconds(59)).update());
  }

  @Test
  void theDatabaseRefusesASecondLogOfOneOccurrenceThatBypassesTheRepository() {
    String insert =
        """
        insert into logged_session (athlete_id, started_at, minutes, planned_session_id)
        values (?, ?, 60, 'thu-boxing')
        """;
    jdbc.sql(insert).params(founder.value(), THURSDAY_9).update();

    assertThatExceptionOfType(DuplicateKeyException.class)
        .isThrownBy(
            () -> jdbc.sql(insert).params(founder.value(), THURSDAY_9.plusHours(8)).update());
  }

  @Test
  void correctsOnlyTheLogOfThatOccurrence() {
    LoggedSession sameSessionAWeekBefore = plannedLog("thu-boxing", THURSDAY_9.minusWeeks(1));
    LoggedSession anotherSession = plannedLog("thu-strength", THURSDAY_9);
    LoggedSession unplanned = log(THURSDAY_9);
    logs.save(founder, sameSessionAWeekBefore);
    logs.save(founder, plannedLog("thu-boxing", THURSDAY_9));
    logs.save(founder, anotherSession);
    logs.save(founder, unplanned);
    LoggedSession corrected =
        new LoggedSession(
            THURSDAY_9,
            45,
            Optional.of(CONDITIONING),
            OptionalInt.of(9),
            Optional.of("thu-boxing"));

    assertThat(logs.correct(founder, corrected)).isTrue();

    assertThat(logs.startedBetween(founder, THURSDAY_9.minusWeeks(1), THURSDAY_9.plusDays(1)))
        .containsExactly(sameSessionAWeekBefore, corrected, anotherSession, unplanned);
  }

  @Test
  void correctingAnOccurrenceWithoutALogStoresNothing() {
    assertThat(logs.correct(founder, plannedLog("thu-boxing", THURSDAY_9))).isFalse();

    assertThat(logs.startedBetween(founder, THURSDAY_9, THURSDAY_9.plusDays(1))).isEmpty();
  }

  @Test
  void correctsAndRemovesOnlyTheUnplannedLogOfThatMinute() {
    LoggedSession planned = plannedLog("thu-boxing", THURSDAY_9);
    LoggedSession another = log(THURSDAY_9.plusMinutes(1));
    logs.save(founder, planned);
    logs.save(founder, log(THURSDAY_9.plusSeconds(30)));
    logs.save(founder, another);
    LoggedSession corrected =
        new LoggedSession(
            THURSDAY_9.plusHours(1),
            45,
            Optional.of(CONDITIONING),
            OptionalInt.of(9),
            Optional.empty());

    assertThat(logs.correctUnplanned(founder, THURSDAY_9, corrected)).isTrue();
    assertThat(logs.startedBetween(founder, THURSDAY_9, THURSDAY_9.plusDays(1)))
        .containsExactly(planned, another, corrected);
    assertThat(logs.correctUnplanned(founder, THURSDAY_9, corrected)).isFalse();

    assertThat(logs.removeUnplanned(founder, THURSDAY_9)).isEmpty();
    assertThat(logs.removeUnplanned(founder, THURSDAY_9.plusHours(1))).contains(corrected);
    assertThat(logs.startedBetween(founder, THURSDAY_9, THURSDAY_9.plusDays(1)))
        .containsExactly(planned, another);
  }

  @Test
  void movingAnUnplannedLogOntoAnotherOneIsAConflict() {
    logs.save(founder, log(THURSDAY_9));
    logs.save(founder, log(THURSDAY_9.plusHours(1)));

    assertThatExceptionOfType(UnplannedSessionConflictException.class)
        .isThrownBy(() -> logs.correctUnplanned(founder, THURSDAY_9, log(THURSDAY_9.plusHours(1))));
  }

  @Test
  void aViolationOfAnotherConstraintByAPlannedLogIsNotTakenForAnOccurrenceConflict() {
    // Rolled back with the test's transaction: a stand-in for any other uniqueness rule.
    jdbc.sql("create unique index one_log_per_start on logged_session (athlete_id, started_at)")
        .update();
    logs.save(founder, plannedLog("thu-boxing", THURSDAY_9));

    assertThatExceptionOfType(DuplicateKeyException.class)
        .isThrownBy(() -> logs.save(founder, plannedLog("thu-strength", THURSDAY_9)));
  }

  private static LoggedSession plannedLog(String plannedSessionId, LocalDateTime start) {
    return new LoggedSession(
        start, 60, Optional.empty(), OptionalInt.of(5), Optional.of(plannedSessionId));
  }

  private static LoggedSession log(LocalDateTime start) {
    return new LoggedSession(start, 60, Optional.empty(), OptionalInt.of(5), Optional.empty());
  }
}
