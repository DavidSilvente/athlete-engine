package com.athleteengine.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.tuple;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.AdjustmentEngine;
import com.athleteengine.engine.AdjustmentKey;
import com.athleteengine.engine.AdjustmentRepository;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DecidedAdjustment;
import com.athleteengine.engine.Lever;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.SessionLog;
import com.athleteengine.engine.SkippedSessionRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Concurrent decisions on the founder's seeded week, right after Thursday boxing: deciding one
 * Adjustment checks that the engine still proposes it and stores the decision as one unit, so a
 * decision that conflicts with one stored meanwhile is refused (#66). Each request commits on its
 * own, so this test deletes the Athlete's logs, skips and decisions after each test.
 */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
  JdbcAdjustmentRepository.class,
  JdbcPlanRepository.class,
  JdbcAthleteRepository.class,
  JdbcLoggedSessionRepository.class,
  JdbcSkippedSessionRepository.class
})
class ConcurrentDecisionIT {

  private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 17);
  private static final LocalDateTime NOW = THURSDAY.atTime(10, 30);
  private static final OccurrenceKey THURSDAY_BOXING = new OccurrenceKey("thu-boxing", THURSDAY);
  private static final OccurrenceKey SATURDAY_UPPER =
      new OccurrenceKey("sat-upper", LocalDate.of(2026, 12, 19));

  @Autowired AdjustmentRepository stored;
  @Autowired AthleteRepository athletes;
  @Autowired PlanRepository plans;
  @Autowired LoggedSessionRepository logs;
  @Autowired SkippedSessionRepository skips;
  @Autowired JdbcClient jdbc;

  private AthleteId founder;
  private HeldAdjustments adjustments;
  private Logbook logbook;

  @BeforeEach
  void logThursdayConditioningAtEight() {
    founder = athletes.soleAthlete();
    adjustments = new HeldAdjustments(stored);
    logbook = new Logbook(athletes, plans, logs, skips, adjustments, new AdjustmentEngine());
    logbook.log(
        founder,
        THURSDAY_BOXING,
        new SessionLog(
            8,
            60,
            logbook.sessionTypesOf(founder, THURSDAY_BOXING).stream()
                .filter(type -> type.name().equals("Conditioning"))
                .findFirst()),
        NOW);
  }

  @AfterEach
  void forgetTheWeek() {
    for (String table : List.of("adjustment", "logged_session", "skipped_session")) {
      jdbc.sql("delete from " + table + " where athlete_id = ?").param(founder.value()).update();
    }
  }

  @Test
  void ofTwoConflictingAcceptancesLandingTogetherTheFirstIsStoredAndTheSecondRefused()
      throws Exception {
    AdjustmentKey exchange = proposed(Lever.EXCHANGE).key();
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      // The exchange's acceptance holds the lock, having found the engine still proposes it.
      Future<?> first = pool.submit(() -> logbook.accept(founder, exchange, NOW));
      adjustments.awaitHeld();
      // Skipping Saturday's partner makes Full Body's lower-body clash a volume cut, of the same
      // rule as the exchange on the same target: valid alone, invalid with the exchange accepted.
      logbook.skip(founder, SATURDAY_UPPER);
      AdjustmentKey volumeCut = proposed(Lever.CUT_VOLUME).key();
      Future<?> second = pool.submit(() -> logbook.accept(founder, volumeCut, NOW));
      try {
        awaitADecisionWaitingOnTheLock();
      } finally {
        adjustments.release();
      }
      first.get();

      assertThatExceptionOfType(ExecutionException.class)
          .isThrownBy(second::get)
          .havingCause()
          .isInstanceOf(IllegalStateException.class)
          .withMessage("This Adjustment is no longer proposed");
    }
    assertThat(stored.decidedTargeting(founder, THURSDAY, THURSDAY.plusDays(1)))
        .extracting(decision -> decision.adjustment().key(), DecidedAdjustment::status)
        .containsExactly(tuple(exchange, DecidedAdjustment.Status.ACCEPTED));
    assertThat(logbook.evaluate(founder, NOW)).isNotNull();
  }

  private Adjustment proposed(Lever lever) {
    return logbook.evaluate(founder, NOW).adjustments().stream()
        .filter(adjustment -> adjustment.lever() == lever)
        .findFirst()
        .orElseThrow();
  }

  /**
   * Waits until another connection to this database blocks on an advisory lock: the second
   * decision's.
   */
  private void awaitADecisionWaitingOnTheLock() throws InterruptedException {
    Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
    while (!jdbc.sql(
            """
            select exists (
              select 1 from pg_locks
              where locktype = 'advisory' and not granted and pid <> pg_backend_pid()
                and database = (select oid from pg_database where datname = current_database()))
            """)
        .query(Boolean.class)
        .single()) {
      if (Instant.now().isAfter(deadline)) {
        throw new AssertionError("the second decision never waited on the lock");
      }
      Thread.sleep(10);
    }
  }

  /**
   * The stored Adjustments, holding the first decision inside the lock, once {@code decision} has
   * given it, until the test releases it.
   */
  private static final class HeldAdjustments implements AdjustmentRepository {
    private final AdjustmentRepository stored;
    private final CountDownLatch held = new CountDownLatch(1);
    private final CountDownLatch released = new CountDownLatch(1);

    HeldAdjustments(AdjustmentRepository stored) {
      this.stored = stored;
    }

    @Override
    public boolean decide(
        AthleteId athlete, LocalDateTime now, Supplier<Optional<DecidedAdjustment>> decision) {
      return stored.decide(
          athlete,
          now,
          () -> {
            Optional<DecidedAdjustment> given = decision.get();
            if (held.getCount() > 0) {
              held.countDown();
              awaitUninterruptibly(released);
            }
            return given;
          });
    }

    @Override
    public List<DecidedAdjustment> decidedTargeting(
        AthleteId athlete, LocalDate from, LocalDate to) {
      return stored.decidedTargeting(athlete, from, to);
    }

    void awaitHeld() {
      awaitUninterruptibly(held);
    }

    void release() {
      released.countDown();
    }

    private static void awaitUninterruptibly(CountDownLatch latch) {
      try {
        if (!latch.await(10, TimeUnit.SECONDS)) {
          throw new AssertionError("timed out waiting on a latch");
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(e);
      }
    }
  }
}
