package com.athleteengine.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.athleteengine.engine.AdjustmentEngine;
import com.athleteengine.engine.AdjustmentKey;
import com.athleteengine.engine.AdjustmentRepository;
import com.athleteengine.engine.AdjustmentRepository.Decision;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DecidedAdjustment;
import com.athleteengine.engine.Lever;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.ManualReductionRepository;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.SessionLog;
import com.athleteengine.engine.SkippedSessionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Manual set reductions on the founder's seeded week. Each request commits on its own, so this test
 * deletes the Athlete's rows after each test.
 */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
  JdbcManualReductionRepository.class,
  JdbcAdjustmentRepository.class,
  JdbcPlanRepository.class,
  JdbcAthleteRepository.class,
  JdbcLoggedSessionRepository.class,
  JdbcSkippedSessionRepository.class
})
class JdbcManualReductionRepositoryIT {

  private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 17);
  private static final LocalDateTime NOW = THURSDAY.atTime(10, 30);
  private static final Clock CLOCK = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
  private static final OccurrenceKey FULL_BODY = new OccurrenceKey("thu-full-body", THURSDAY);

  @Autowired ManualReductionRepository reductions;
  @Autowired AdjustmentRepository adjustments;
  @Autowired AthleteRepository athletes;
  @Autowired PlanRepository plans;
  @Autowired LoggedSessionRepository logs;
  @Autowired SkippedSessionRepository skips;
  @Autowired JdbcClient jdbc;
  @Autowired PlatformTransactionManager transactions;

  private final CountDownLatch held = new CountDownLatch(1);
  private final CountDownLatch released = new CountDownLatch(1);

  private AthleteId founder;
  private Logbook logbook;

  @BeforeEach
  void findFounder() {
    founder = athletes.soleAthlete();
    logbook = logbook(adjustments, reductions);
  }

  @AfterEach
  void forgetTheWeek() {
    for (String table :
        List.of("manual_reduction", "adjustment", "logged_session", "skipped_session")) {
      jdbc.sql("delete from " + table + " where athlete_id = ?").param(founder.value()).update();
    }
  }

  @Test
  void ofTwoRemovalsLandingTogetherOnlyTheFirstApplies() throws Exception {
    String choice = firstChoice();
    Logbook holding = logbook(adjustments, holdingReductions());
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Future<?> first = pool.submit(() -> holding.removeSet(founder, FULL_BODY, choice, CLOCK));
      await(held);
      Future<?> second = pool.submit(() -> logbook.removeSet(founder, FULL_BODY, choice, CLOCK));
      releaseOnceWaiting();
      first.get();
      assertRefused(second);
    }
    assertThat(stored()).isEqualTo(Map.of(FULL_BODY, choice));
    assertThat(
            logbook
                .evaluate(founder, NOW)
                .effectiveContent(FULL_BODY)
                .orElseThrow()
                .prescription()
                .exercises())
        .extracting(exercise -> exercise.sets())
        .containsExactly(3, 3, 3, 3);
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void aRemovalWaitsForALogOrSkipInFlightAndIsThenRefused(boolean logged) throws Exception {
    String choice = firstChoice();
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Future<?> write =
          pool.submit(() ->
              new TransactionTemplate(transactions)
                  .executeWithoutResult(status -> {
                    if (logged) {
                      logbook.log(
                          founder,
                          FULL_BODY,
                          new SessionLog(8, 60, Optional.empty()),
                          THURSDAY.atTime(19, 0));
                    } else {
                      logbook.skip(founder, FULL_BODY);
                    }
                    held.countDown();
                    await(released);
                  }));
      await(held);
      Future<?> removal = pool.submit(() -> logbook.removeSet(founder, FULL_BODY, choice, CLOCK));
      releaseOnceWaiting();
      write.get();
      assertRefused(removal);
    }
    assertThat(logbook.loggedSession(founder, FULL_BODY).isPresent()).isEqualTo(logged);
    assertThat(logbook.isSkipped(founder, FULL_BODY)).isNotEqualTo(logged);
    assertThat(stored()).isEmpty();
  }

  @Test
  void aRemovalWaitsForAnAcceptanceInFlightAndItsStaleChoiceIsRefused() throws Exception {
    OccurrenceKey boxing = new OccurrenceKey("thu-boxing", THURSDAY);
    logbook.log(
        founder,
        boxing,
        new SessionLog(
            8,
            60,
            logbook.sessionTypesOf(founder, boxing).stream()
                .filter(type -> type.name().equals("Acondicionamiento"))
                .findFirst()),
        NOW);
    String choice = firstChoice();
    AdjustmentKey exchange =
        logbook.evaluate(founder, NOW).adjustments().stream()
            .filter(adjustment -> adjustment.lever() == Lever.EXCHANGE)
            .findFirst()
            .orElseThrow()
            .key();
    Logbook holding = logbook(holdingAdjustments(), reductions);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Future<?> acceptance = pool.submit(() -> holding.accept(founder, exchange, NOW));
      await(held);
      Future<?> removal = pool.submit(() -> logbook.removeSet(founder, FULL_BODY, choice, CLOCK));
      releaseOnceWaiting();
      acceptance.get();
      assertRefused(removal);
    }
    assertThat(adjustments.decidedTargeting(founder, THURSDAY, THURSDAY.plusDays(1))).hasSize(1);
    assertThat(stored()).isEmpty();
  }

  @Test
  void replacingALapsedChoiceUpdatesOnlyThatOccurrencesRow() {
    OccurrenceKey nextWeek = new OccurrenceKey("thu-full-body", THURSDAY.plusWeeks(1));
    OccurrenceKey sameDay = new OccurrenceKey("thu-boxing", THURSDAY);
    for (OccurrenceKey key : List.of(FULL_BODY, nextWeek, sameDay)) {
      assertThat(reductions.saveIfCurrent(founder, key, "lapsed", () -> true)).isTrue();
    }

    assertThat(reductions.saveIfCurrent(founder, FULL_BODY, "current", () -> true)).isTrue();

    assertThat(stored())
        .isEqualTo(Map.of(FULL_BODY, "current", nextWeek, "lapsed", sameDay, "lapsed"));
  }

  private Logbook logbook(AdjustmentRepository adjustments, ManualReductionRepository reductions) {
    return new Logbook(
        athletes, plans, logs, skips, adjustments, new AdjustmentEngine(), Optional.of(reductions));
  }

  private String firstChoice() {
    return logbook.evaluate(founder, NOW).choices(FULL_BODY).getFirst().choice();
  }

  private Map<OccurrenceKey, String> stored() {
    return reductions.datedBetween(founder, THURSDAY, THURSDAY.plusWeeks(2));
  }

  /** The stored reductions, holding a removal inside the locks, once checked, until released. */
  private ManualReductionRepository holdingReductions() {
    return new ManualReductionRepository() {
      @Override
      public Map<OccurrenceKey, String> datedBetween(
          AthleteId athlete, LocalDate from, LocalDate to) {
        return reductions.datedBetween(athlete, from, to);
      }

      @Override
      public boolean saveIfCurrent(
          AthleteId athlete, OccurrenceKey key, String choice, BooleanSupplier current) {
        return reductions.saveIfCurrent(
            athlete,
            key,
            choice,
            () -> {
              boolean result = current.getAsBoolean();
              held.countDown();
              await(released);
              return result;
            });
      }
    };
  }

  /** The stored Adjustments, holding a decision inside the lock, once made, until released. */
  private AdjustmentRepository holdingAdjustments() {
    return new AdjustmentRepository() {
      @Override
      public boolean decide(AthleteId athlete, LocalDateTime now, Decision decision) {
        return adjustments.decide(
            athlete,
            now,
            () -> {
              Optional<DecidedAdjustment> made = decision.make();
              held.countDown();
              await(released);
              return made;
            });
      }

      @Override
      public List<DecidedAdjustment> decidedTargeting(
          AthleteId athlete, LocalDate from, LocalDate to) {
        return adjustments.decidedTargeting(athlete, from, to);
      }
    };
  }

  private static void assertRefused(Future<?> removal) {
    assertThatExceptionOfType(ExecutionException.class)
        .isThrownBy(removal::get)
        .havingCause()
        .isInstanceOf(IllegalStateException.class)
        .withMessage("You can no longer remove a set from that exercise.");
  }

  /** Releases the held write once another connection to this database blocks on a lock. */
  private void releaseOnceWaiting() throws InterruptedException {
    Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
    try {
      while (!jdbc.sql(
              """
              select exists (
                select 1 from pg_stat_activity
                where pid <> pg_backend_pid() and datname = current_database()
                  and wait_event_type = 'Lock')
              """)
          .query(Boolean.class)
          .single()) {
        if (Instant.now().isAfter(deadline)) {
          throw new AssertionError("the second request never waited on a lock");
        }
        Thread.sleep(10);
      }
    } finally {
      released.countDown();
    }
  }

  private static void await(CountDownLatch latch) {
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
