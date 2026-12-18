package com.athleteengine.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.OccurrenceConflictException;
import com.athleteengine.engine.SkippedSession;
import com.athleteengine.engine.SkippedSessionRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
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
 * Concurrent requests for one Session occurrence: it ends up either logged or skipped, never both,
 * and logged at most once. Each save commits on its own, so this test deletes the occurrence's rows
 * after each round.
 */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
  JdbcLoggedSessionRepository.class,
  JdbcSkippedSessionRepository.class,
  JdbcAthleteRepository.class
})
class ConcurrentOccurrenceIT {

  private static final int REQUESTS = 8;
  private static final int ROUNDS = 20;
  private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 17);
  private static final LocalDateTime THURSDAY_9 = THURSDAY.atTime(9, 0);

  @Autowired LoggedSessionRepository logs;
  @Autowired SkippedSessionRepository skips;
  @Autowired AthleteRepository athletes;
  @Autowired JdbcClient jdbc;

  private AthleteId founder;

  @BeforeEach
  void findFounder() {
    founder = athletes.soleAthlete();
  }

  @AfterEach
  void forgetTheOccurrence() {
    jdbc.sql(
            """
            delete from logged_session
            where athlete_id = ? and planned_session_id = 'thu-boxing' and started_at::date = ?
            """)
        .params(founder.value(), THURSDAY)
        .update();
    jdbc.sql(
            """
            delete from skipped_session
            where athlete_id = ? and planned_session_id = 'thu-boxing' and date = ?
            """)
        .params(founder.value(), THURSDAY)
        .update();
  }

  @Test
  void concurrentLogsOfOneOccurrenceStoreOneAndRefuseTheRest() throws Exception {
    for (int round = 0; round < ROUNDS; round++) {
      List<Outcome> outcomes =
          race(REQUESTS, request -> () -> logs.save(founder, thursdayBoxingLog(request)));

      assertThat(outcomes).filteredOn(Outcome.SAVED::equals).hasSize(1);
      assertThat(outcomes).filteredOn(Outcome.LOGGED_CONFLICT::equals).hasSize(REQUESTS - 1);
      assertThat(logs.startedBetween(founder, THURSDAY_9, THURSDAY_9.plusDays(1))).hasSize(1);
      forgetTheOccurrence();
    }
  }

  @Test
  void racingLogsAndSkipsOfOneOccurrenceLeaveItLoggedOrSkippedNeverBoth() throws Exception {
    for (int round = 0; round < ROUNDS; round++) {
      List<Outcome> outcomes =
          race(
              REQUESTS,
              request ->
                  request % 2 == 0
                      ? () -> logs.save(founder, thursdayBoxingLog(request))
                      : () -> skips.save(founder, new SkippedSession("thu-boxing", THURSDAY)));

      boolean logged = !logs.startedBetween(founder, THURSDAY_9, THURSDAY_9.plusDays(1)).isEmpty();
      boolean skipped = !skips.datedBetween(founder, THURSDAY, THURSDAY.plusDays(1)).isEmpty();
      assertThat(logged).as("logged xor skipped, round %d", round).isNotEqualTo(skipped);
      if (logged) {
        assertThat(outcomes)
            .as("one log wins, every other request is refused")
            .containsOnlyOnce(Outcome.SAVED)
            .doesNotContain(Outcome.SKIPPED_CONFLICT);
      } else {
        assertThat(outcomes)
            .as("the skips win, every log is refused")
            .doesNotContain(Outcome.LOGGED_CONFLICT)
            .filteredOn(Outcome.SKIPPED_CONFLICT::equals)
            .hasSize(REQUESTS / 2);
      }
      forgetTheOccurrence();
    }
  }

  private static LoggedSession thursdayBoxingLog(int request) {
    return new LoggedSession(
        THURSDAY_9, 60, Optional.empty(), OptionalInt.of(request % 11), Optional.of("thu-boxing"));
  }

  private enum Outcome {
    SAVED,
    LOGGED_CONFLICT,
    SKIPPED_CONFLICT
  }

  /** Runs {@code requests} saves at once, released together by a latch, and reports each one. */
  private static List<Outcome> race(int requests, IntFunction<Runnable> save)
      throws InterruptedException, ExecutionException {
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(requests)) {
      List<Future<Outcome>> futures = new ArrayList<>();
      for (int request = 0; request < requests; request++) {
        Runnable action = save.apply(request);
        Callable<Outcome> task =
            () -> {
              start.await();
              try {
                action.run();
                return Outcome.SAVED;
              } catch (OccurrenceConflictException e) {
                return switch (e.existing()) {
                  case LOGGED -> Outcome.LOGGED_CONFLICT;
                  case SKIPPED -> Outcome.SKIPPED_CONFLICT;
                };
              }
            };
        futures.add(pool.submit(task));
      }
      start.countDown();
      List<Outcome> outcomes = new ArrayList<>();
      for (Future<Outcome> future : futures) {
        outcomes.add(future.get());
      }
      return outcomes;
    }
  }
}
