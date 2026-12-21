package com.athleteengine.engine;

import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.tuple;

import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.OccurrenceConflictException.Existing;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The core loop over the founder's week of 14 December 2026: log or skip, then evaluate. */
class LogbookTest {

  private static final AthleteId ATHLETE = new AthleteId(UUID.randomUUID());

  private static final Discipline BOXING = new Discipline("Boxing");
  private static final Discipline GYM = new Discipline("Gym");

  private static final SessionType CONDITIONING =
      new SessionType(
          BOXING, "Conditioning", new DemandProfile(Level.HIGH, Level.HIGH, Level.MEDIUM));
  private static final SessionType UPPER_AESTHETIC =
      new SessionType(
          GYM, "Upper (aesthetic)", new DemandProfile(Level.LOW, Level.LOW, Level.HIGH));
  private static final SessionType UPPER =
      new SessionType(GYM, "Upper", new DemandProfile(Level.MEDIUM, Level.LOW, Level.HIGH));
  private static final SessionType FULL_BODY =
      new SessionType(GYM, "Full Body", new DemandProfile(Level.MEDIUM, Level.HIGH, Level.MEDIUM));

  private static final FixedSession THU_BOXING =
      new FixedSession("thu-boxing", BOXING, THURSDAY, LocalTime.of(9, 0), Duration.ofMinutes(60));
  private static final PrescribedSession TUE_UPPER =
      gym("tue-upper", TUESDAY, UPPER_AESTHETIC, BodyRegion.UPPER_BODY);
  private static final PrescribedSession THU_FULL_BODY =
      gym("thu-full-body", THURSDAY, FULL_BODY, BodyRegion.LOWER_BODY);
  private static final PrescribedSession SAT_UPPER =
      gym("sat-upper", SATURDAY, UPPER, BodyRegion.UPPER_BODY);

  private static final LocalDate THURSDAY_DATE = LocalDate.of(2026, 12, 17);
  private static final LocalDate SATURDAY_DATE = LocalDate.of(2026, 12, 19);
  private static final LocalDateTime AFTER_THURSDAY_BOXING = THURSDAY_DATE.atTime(10, 30);

  private static final OccurrenceKey THURSDAY_BOXING =
      new OccurrenceKey(THU_BOXING.id(), THURSDAY_DATE);
  private static final OccurrenceKey THURSDAY_FULL_BODY =
      new OccurrenceKey(THU_FULL_BODY.id(), THURSDAY_DATE);
  private static final SessionLog CONDITIONING_AT_8 =
      new SessionLog(8, 60, Optional.of(CONDITIONING));

  private final InMemoryOccurrences occurrences = new InMemoryOccurrences();
  private final Logbook logbook =
      new Logbook(
          new FoundersAthlete(),
          new FoundersPlan(new Plan(List.of(TUE_UPPER, THU_BOXING, THU_FULL_BODY, SAT_UPPER))),
          occurrences.logs(),
          occurrences.skips(),
          new AdjustmentEngine());

  @Test
  void loggingThursdayConditioningAtEightProposesTheExchangeAndTheIntensityCut() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    Evaluation evaluation = logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .extracting(Adjustment::lever, Adjustment::occurrences)
        .containsExactly(
            tuple(
                Lever.EXCHANGE,
                List.of(
                    new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY),
                    new SessionOccurrence(SATURDAY_DATE, SAT_UPPER))),
            tuple(
                Lever.CUT_INTENSITY, List.of(new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY))));
  }

  @Test
  void skippingTheUnloggedThursdayBoxingLeavesNoMissingLog() {
    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).missingLogs()).hasSize(1);

    logbook.skip(ATHLETE, THURSDAY_BOXING);

    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).missingLogs()).isEmpty();
  }

  @Test
  void aSkippedOccurrenceCannotBeLogged() {
    logbook.skip(ATHLETE, THURSDAY_BOXING);

    assertThatIllegalStateException()
        .isThrownBy(
            () -> logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING));
    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).adjustments()).isEmpty();
  }

  @Test
  void aLoggedOccurrenceCannotBeSkipped() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    assertThatIllegalStateException().isThrownBy(() -> logbook.skip(ATHLETE, THURSDAY_BOXING));
    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).adjustments()).isNotEmpty();
  }

  @Test
  void aLoggedOccurrenceCannotBeLoggedAgain() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    assertThatIllegalStateException()
        .isThrownBy(() ->
            logbook.log(
                ATHLETE,
                THURSDAY_BOXING,
                new SessionLog(3, 60, Optional.of(CONDITIONING)),
                AFTER_THURSDAY_BOXING));
  }

  @Test
  void aSkipLandingWhileTheOccurrenceIsBeingLoggedRefusesTheLog() {
    occurrences.beforeNextWrite(() ->
        occurrences.skips().save(ATHLETE, new SkippedSession(THU_BOXING.id(), THURSDAY_DATE)));

    assertThatIllegalStateException()
        .isThrownBy(
            () -> logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING))
        .withMessage("thu-boxing on 2026-12-17 is skipped, so it cannot be logged");
    assertThat(logbook.loggedSession(ATHLETE, THURSDAY_BOXING)).isEmpty();
  }

  @Test
  void aSecondLogLandingWhileTheOccurrenceIsBeingLoggedRefusesTheLog() {
    occurrences.beforeNextWrite(() ->
        logbook.log(
            ATHLETE,
            THURSDAY_BOXING,
            new SessionLog(3, 60, Optional.of(CONDITIONING)),
            AFTER_THURSDAY_BOXING));

    assertThatIllegalStateException()
        .isThrownBy(
            () -> logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING))
        .withMessage("thu-boxing on 2026-12-17 is already logged");
    assertThat(logbook.loggedSession(ATHLETE, THURSDAY_BOXING))
        .map(LoggedSession::effort)
        .contains(OptionalInt.of(3));
  }

  @Test
  void aLogLandingWhileTheOccurrenceIsBeingSkippedRefusesTheSkip() {
    occurrences.beforeNextWrite(
        () -> logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING));

    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.skip(ATHLETE, THURSDAY_BOXING))
        .withMessage("thu-boxing on 2026-12-17 is logged, so it cannot be skipped");
    assertThat(logbook.isSkipped(ATHLETE, THURSDAY_BOXING)).isFalse();
  }

  @Test
  void anOccurrenceCannotBeLoggedBeforeItStarts() {
    assertThatIllegalStateException()
        .isThrownBy(() ->
            logbook.log(
                ATHLETE,
                THURSDAY_FULL_BODY,
                new SessionLog(6, 75, Optional.empty()),
                THURSDAY_DATE.atTime(16, 59)));
  }

  @Test
  void anUpcomingOccurrenceCanBeSkippedInAdvance() {
    logbook.skip(ATHLETE, THURSDAY_FULL_BODY);
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).adjustments()).isEmpty();
  }

  @Test
  void aFixedSessionIsLoggedWithItsSessionType() {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logbook.log(
                ATHLETE,
                THURSDAY_BOXING,
                new SessionLog(8, 60, Optional.empty()),
                AFTER_THURSDAY_BOXING));
  }

  @Test
  void theSessionTypeMustBeOfTheOccurrencesDiscipline() {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logbook.log(
                ATHLETE,
                THURSDAY_BOXING,
                new SessionLog(8, 60, Optional.of(UPPER)),
                AFTER_THURSDAY_BOXING));
  }

  @Test
  void aSessionHasNoOccurrenceOnAnotherDay() {
    OccurrenceKey wednesdayBoxing = new OccurrenceKey(THU_BOXING.id(), THURSDAY_DATE.minusDays(1));

    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> logbook.skip(ATHLETE, wednesdayBoxing))
        .withMessage("thu-boxing has no occurrence on 2026-12-16");
  }

  @Test
  void aFixedBoxingSessionIsLoggedWithABoxingSessionType() {
    assertThat(logbook.sessionTypesOf(ATHLETE, THURSDAY_BOXING)).containsExactly(CONDITIONING);
  }

  private static PrescribedSession gym(
      String id, DayOfWeek day, SessionType type, BodyRegion region) {
    return new PrescribedSession(
        id,
        type,
        day,
        LocalTime.of(17, 0),
        Duration.ofMinutes(75),
        new Prescription(
            List.of(new PrescribedExercise("Exercise", region, 4, new RepsInReserve(2)))));
  }

  private static final class FoundersAthlete implements AthleteRepository {
    @Override
    public AthleteId soleAthlete() {
      return ATHLETE;
    }

    @Override
    public RuleSettings ruleSettings(AthleteId athlete) {
      return RuleSettings.founderDefaults();
    }

    @Override
    public DisciplinePriority disciplinePriority(AthleteId athlete) {
      return new DisciplinePriority(List.of());
    }

    @Override
    public List<SessionType> sessionTypes(AthleteId athlete) {
      return List.of(CONDITIONING, UPPER_AESTHETIC, UPPER, FULL_BODY);
    }
  }

  private record FoundersPlan(Plan plan) implements PlanRepository {
    @Override
    public PlanHistory history(AthleteId athlete) {
      return new PlanHistory(
          List.of(new PlanVersion(LocalDate.of(2026, 1, 1).atStartOfDay(), plan)));
    }

    @Override
    public void save(AthleteId athlete, PlanVersion version) {
      throw new UnsupportedOperationException();
    }
  }

  /**
   * The saved logs and skips behind both repository doubles. It holds the ports' conflict rule
   * once: a Session occurrence is logged or skipped, never both, and logged at most once; skipping
   * it again changes nothing. {@link #beforeNextWrite} lands a concurrent request between the
   * Logbook's up-front checks and the next write, whether a log or a skip.
   */
  private static final class InMemoryOccurrences {
    private enum Write {
      LOG,
      SKIP
    }

    private final List<LoggedSession> logs = new ArrayList<>();
    private final Set<SkippedSession> skips = new LinkedHashSet<>();
    private Runnable beforeNextWrite = () -> {};

    void beforeNextWrite(Runnable concurrentRequest) {
      beforeNextWrite = concurrentRequest;
    }

    LoggedSessionRepository logs() {
      return new LoggedSessionRepository() {
        @Override
        public void save(AthleteId athlete, LoggedSession session) {
          landConcurrentRequest();
          session.occurrenceKey().ifPresent(key -> claim(key, Write.LOG));
          logs.add(session);
        }

        @Override
        public List<LoggedSession> startedBetween(
            AthleteId athlete, LocalDateTime from, LocalDateTime to) {
          return logs.stream()
              .filter(s -> !s.start().isBefore(from) && s.start().isBefore(to))
              .sorted(Comparator.comparing(LoggedSession::start))
              .toList();
        }
      };
    }

    SkippedSessionRepository skips() {
      return new SkippedSessionRepository() {
        @Override
        public void save(AthleteId athlete, SkippedSession skipped) {
          landConcurrentRequest();
          claim(skipped.occurrenceKey(), Write.SKIP);
          skips.add(skipped);
        }

        @Override
        public List<SkippedSession> datedBetween(AthleteId athlete, LocalDate from, LocalDate to) {
          return skips.stream()
              .filter(s -> !s.date().isBefore(from) && s.date().isBefore(to))
              .toList();
        }
      };
    }

    private void landConcurrentRequest() {
      Runnable concurrentRequest = beforeNextWrite;
      beforeNextWrite = () -> {};
      concurrentRequest.run();
    }

    /** Anything already there refuses a log; only a log refuses a skip. */
    private void claim(OccurrenceKey key, Write write) {
      stateOf(key)
          .filter(state -> write == Write.LOG || state == Existing.LOGGED)
          .ifPresent(state -> {
            throw new OccurrenceConflictException(key, state);
          });
    }

    private Optional<Existing> stateOf(OccurrenceKey key) {
      if (logs.stream().anyMatch(log -> log.occurrenceKey().equals(Optional.of(key)))) {
        return Optional.of(Existing.LOGGED);
      }
      if (skips.stream().anyMatch(skip -> skip.occurrenceKey().equals(key))) {
        return Optional.of(Existing.SKIPPED);
      }
      return Optional.empty();
    }
  }
}
