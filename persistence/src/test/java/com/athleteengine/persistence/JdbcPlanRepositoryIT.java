package com.athleteengine.persistence;

import static com.athleteengine.engine.BodyRegion.LOWER_BODY;
import static com.athleteengine.engine.BodyRegion.UPPER_BODY;
import static com.athleteengine.engine.DemandProfile.Level.HIGH;
import static com.athleteengine.engine.DemandProfile.Level.LOW;
import static com.athleteengine.engine.DemandProfile.Level.MEDIUM;
import static com.athleteengine.engine.PlanEditConflictException.Reason.EFFECTIVE_TIME_NOT_AVAILABLE;
import static com.athleteengine.engine.PlanEditConflictException.Reason.STALE_BASE;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Intensity.PercentOfOneRepMax;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.Plan;
import com.athleteengine.engine.PlanEditConflictException;
import com.athleteengine.engine.PlanEditRepository;
import com.athleteengine.engine.PlanEditor;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.PlanVersion;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.PrescribedExercise;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.Prescription;
import com.athleteengine.engine.SessionType;
import java.time.Clock;
import java.time.Duration;
import java.time.InstantSource;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JdbcPlanRepository.class, JdbcAthleteRepository.class})
class JdbcPlanRepositoryIT {

  private static final Discipline BOXING = new Discipline("Boxeo");
  private static final Discipline GYM = new Discipline("Gimnasio");
  private static final SessionType FULL_BODY =
      new SessionType(GYM, "Torso y pierna", new DemandProfile(MEDIUM, HIGH, MEDIUM));
  private static final SessionType LOWER =
      new SessionType(GYM, "Pierna", new DemandProfile(MEDIUM, HIGH, LOW));
  private static final LocalDateTime SEEDED_FROM = LocalDateTime.of(2026, 12, 14, 0, 0);

  @Autowired PlanRepository plans;
  @Autowired PlanEditRepository edits;
  @Autowired AthleteRepository athletes;
  @Autowired JdbcClient jdbc;
  @Autowired PlatformTransactionManager transactions;

  private AthleteId founder;

  @BeforeEach
  void findFounder() {
    founder = athletes.soleAthlete();
  }

  @Test
  void theFounderPlansTheirWeekFromTheSeed() {
    var versions = plans.history(founder).versions();

    assertThat(versions).extracting(PlanVersion::appliesFrom).containsExactly(SEEDED_FROM);
    assertThat(versions.getFirst().plan().sessions())
        .extracting(PlannedSession::id)
        .containsExactly(
            "mon-boxing",
            "tue-boxing",
            "tue-upper-aesthetic",
            "thu-boxing",
            "thu-full-body",
            "fri-boxing",
            "sat-upper",
            "sun-lower");
    assertThat(versions.getFirst().plan().sessions())
        .contains(
            new FixedSession("thu-boxing", BOXING, THURSDAY, LocalTime.of(9, 0), minutes(60)),
            new PrescribedSession(
                "thu-full-body",
                FULL_BODY,
                THURSDAY,
                LocalTime.of(17, 0),
                minutes(75),
                new Prescription(
                    List.of(
                        new PrescribedExercise(
                            "Back squat", LOWER_BODY, 4, new PercentOfOneRepMax(80)),
                        new PrescribedExercise(
                            "Romanian deadlift", LOWER_BODY, 3, new RepsInReserve(2)),
                        new PrescribedExercise(
                            "Bench press", UPPER_BODY, 3, new PercentOfOneRepMax(75)),
                        new PrescribedExercise(
                            "Barbell row", UPPER_BODY, 3, new RepsInReserve(2))))));
  }

  @Test
  void aSavedVersionComesBackAsSavedAfterTheEarlierOnes() {
    var edited =
        new PlanVersion(
            SEEDED_FROM.plusDays(2).withHour(12),
            new Plan(
                List.of(
                    new FixedSession("mon-boxing", BOXING, MONDAY, LocalTime.of(9, 0), minutes(90)),
                    new PrescribedSession(
                        "thu-full-body",
                        LOWER,
                        WEDNESDAY,
                        LocalTime.of(18, 30),
                        minutes(60),
                        new Prescription(
                            List.of(
                                new PrescribedExercise(
                                    "Front squat", LOWER_BODY, 5, new PercentOfOneRepMax(72.5)),
                                new PrescribedExercise(
                                    "Nordic curl", LOWER_BODY, 2, new RepsInReserve(0))))),
                    new PrescribedSession(
                        "sun-lower",
                        LOWER,
                        WEDNESDAY,
                        LocalTime.of(7, 0),
                        minutes(45),
                        new Prescription(List.of())))));

    plans.save(founder, edited);

    var versions = plans.history(founder).versions();
    assertThat(versions)
        .extracting(PlanVersion::appliesFrom)
        .containsExactly(SEEDED_FROM, edited.appliesFrom());
    assertThat(versions.getLast()).isEqualTo(edited);
  }

  @Test
  void refusesASessionTypeTheAthleteHasNotDefined() {
    var unknown = new SessionType(GYM, "Push", new DemandProfile(LOW, LOW, HIGH));
    var version =
        new PlanVersion(
            SEEDED_FROM.plusDays(1),
            new Plan(
                List.of(
                    new PrescribedSession(
                        "tue-push",
                        unknown,
                        WEDNESDAY,
                        LocalTime.of(17, 0),
                        minutes(60),
                        new Prescription(List.of())))));

    assertThatIllegalArgumentException().isThrownBy(() -> plans.save(founder, version));
  }

  @Test
  void removalWaitingAcrossTheStartKeepsTheOccurrence() throws Exception {
    var start = SEEDED_FROM.withHour(9);
    var zone = ZoneOffset.ofHours(-3);
    var now = new AtomicReference<>(start.minusSeconds(1).toInstant(zone));
    InstantSource source = now::get;
    var editor = new PlanEditor(athletes, edits, source.withZone(zone));
    var locked = new CompletableFuture<Integer>();
    var release = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(2)) {
      var holder =
          pool.submit(() ->
              new TransactionTemplate(transactions)
                  .executeWithoutResult(status -> {
                    locked.complete(
                        jdbc.sql("select pg_backend_pid() from athlete where id = ? for update")
                            .param(founder.value())
                            .query(Integer.class)
                            .single());
                    await(release);
                  }));
      try {
        int pid = locked.get(5, TimeUnit.SECONDS);
        var advance =
            pool.submit(() -> {
              try {
                awaitBlockedBy(pid, holder);
                now.set(start.plusSeconds(1).toInstant(zone));
              } finally {
                release.countDown();
              }
              return null;
            });
        var saved = editor.remove(founder, Optional.of(SEEDED_FROM), "mon-boxing");
        advance.get(5, TimeUnit.SECONDS);
        holder.get(5, TimeUnit.SECONDS);
        assertRemovalKeptMonday(saved, start.plusSeconds(1));
      } finally {
        release.countDown();
      }
    }
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void removalBlockedOnVersionInsertKeepsTheOccurrenceVisibleAcrossCommit() throws Exception {
    var start = SEEDED_FROM.withHour(9);
    var zone = ZoneOffset.UTC;
    var now = new AtomicReference<>(start.minusSeconds(1).toInstant(zone));
    InstantSource source = now::get;
    var editor = new PlanEditor(athletes, edits, source.withZone(zone));
    var locked = new CompletableFuture<Integer>();
    var release = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(2)) {
      var holder =
          pool.submit(() ->
              new TransactionTemplate(transactions)
                  .executeWithoutResult(status -> {
                    jdbc.sql("lock table plan_version in share mode").update();
                    locked.complete(
                        jdbc.sql("select pg_backend_pid()").query(Integer.class).single());
                    await(release);
                  }));
      int pid = locked.get(5, TimeUnit.SECONDS);
      var writer =
          pool.submit(() -> editor.remove(founder, Optional.of(SEEDED_FROM), "mon-boxing"));
      try {
        awaitBlockedBy(pid, writer);
        now.set(start.plusSeconds(1).toInstant(zone));
        var monday = start.toLocalDate();
        assertThat(plans.history(founder).occurrencesBetween(monday, monday.plusDays(1)))
            .extracting(occurrence -> occurrence.planned().id())
            .containsExactly("mon-boxing");
      } finally {
        release.countDown();
      }
      holder.get(5, TimeUnit.SECONDS);
      assertRemovalKeptMonday(writer.get(5, TimeUnit.SECONDS), start.plusSeconds(1));
    } finally {
      jdbc.sql("delete from plan_version where athlete_id = ? and applies_from in (?, ?)")
          .params(founder.value(), start.minusSeconds(1), start.plusSeconds(1))
          .update();
    }
  }

  @Test
  void removalHalfAMicrosecondAfterTheStartKeepsTheOccurrence() {
    var start = SEEDED_FROM.withHour(9);
    var editor = new PlanEditor(athletes, edits, clockAt(start.plusNanos(500)));
    var saved = editor.remove(founder, Optional.of(SEEDED_FROM), "mon-boxing");
    assertRemovalKeptMonday(saved, start.plusNanos(1000));
  }

  private void assertRemovalKeptMonday(PlanVersion saved, LocalDateTime effective) {
    var monday = SEEDED_FROM.toLocalDate();
    var history = plans.history(founder);
    assertThat(history.occurrencesBetween(monday, monday.plusDays(1)))
        .extracting(occurrence -> occurrence.planned().id())
        .containsExactly("mon-boxing");
    assertThat(history.occurrencesBetween(monday.plusWeeks(1), monday.plusDays(8))).isEmpty();
    assertThat(history.versions().getLast()).isEqualTo(saved);
    assertThat(saved.appliesFrom()).isEqualTo(effective);
  }

  private static Clock clockAt(LocalDateTime time) {
    return Clock.fixed(time.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
  }

  @Test
  void guardedAndLegacySavesShareHistoryAndSubMicrosecondInstantsRoundUp() {
    var before = plans.history(founder).versions().getFirst();
    var proposed = SEEDED_FROM.plusDays(2).withNano(123_456_789);
    var plan = new Plan(List.of());
    var saved = edits.appendEdit(founder, Optional.of(SEEDED_FROM), plan, clockAt(proposed));

    assertThat(saved.appliesFrom()).isEqualTo(proposed.withNano(123_457_000));
    for (var instant : List.of(proposed, saved.appliesFrom(), LocalDateTime.MAX)) {
      assertThatExceptionOfType(PlanEditConflictException.class)
          .isThrownBy(() ->
              edits.appendEdit(founder, Optional.of(saved.appliesFrom()), plan, clockAt(instant)))
          .satisfies(e -> assertThat(e.reason()).isEqualTo(EFFECTIVE_TIME_NOT_AVAILABLE));
    }
    assertThat(plans.history(founder).versions()).containsExactly(before, saved);

    var legacy = new PlanVersion(SEEDED_FROM.plusDays(3), before.plan());
    plans.save(founder, legacy);
    assertThatExceptionOfType(PlanEditConflictException.class)
        .isThrownBy(() ->
            edits.appendEdit(
                founder,
                Optional.of(saved.appliesFrom()),
                saved.plan(),
                clockAt(SEEDED_FROM.plusDays(4))))
        .satisfies(e -> assertThat(e.reason()).isEqualTo(STALE_BASE));
    assertThat(plans.history(founder).versions()).containsExactly(before, saved, legacy);
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void aFailedSnapshotInsertRollsBackTheVersionAndItsSessions() {
    var before = plans.history(founder);
    var invalid =
        new PlanVersion(
            SEEDED_FROM.plusDays(1),
            new Plan(
                List.of(
                    new FixedSession("valid", BOXING, MONDAY, LocalTime.NOON, minutes(60)),
                    new FixedSession(
                        "invalid",
                        new Discipline("Unknown"),
                        MONDAY,
                        LocalTime.NOON,
                        minutes(60)))));

    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            edits.appendEdit(
                founder, Optional.of(SEEDED_FROM), invalid.plan(), clockAt(invalid.appliesFrom())))
        .withMessage("unknown Discipline: Unknown");
    assertThat(plans.history(founder)).isEqualTo(before);
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void competingAppendsSerializePerAthleteAndOnlyOneUsesTheSameBase() throws Exception {
    var firstAthlete = createAthlete();
    var otherAthlete = createAthlete();
    var winner = new PlanVersion(SEEDED_FROM.plusDays(1), new Plan(List.of()));
    var loser = new PlanVersion(SEEDED_FROM.plusDays(2), new Plan(List.of()));
    var holdingBackend = new CompletableFuture<Integer>();
    var release = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(3)) {
      var first =
          pool.submit(() ->
              new TransactionTemplate(transactions)
                  .execute(status -> {
                    var saved =
                        edits.appendEdit(
                            firstAthlete,
                            Optional.empty(),
                            winner.plan(),
                            clockAt(winner.appliesFrom()));
                    holdingBackend.complete(
                        jdbc.sql("select pg_backend_pid()").query(Integer.class).single());
                    await(release);
                    return saved;
                  }));
      try {
        int pid = holdingBackend.get(5, TimeUnit.SECONDS);
        var second =
            pool.submit(() ->
                edits.appendEdit(
                    firstAthlete, Optional.empty(), loser.plan(), clockAt(loser.appliesFrom())));
        awaitBlockedBy(pid, second);
        assertThat(
                pool.submit(() ->
                        edits.appendEdit(
                            otherAthlete,
                            Optional.empty(),
                            loser.plan(),
                            clockAt(loser.appliesFrom())))
                    .get(5, TimeUnit.SECONDS))
            .isEqualTo(loser);
        release.countDown();

        assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo(winner);
        assertThatExceptionOfType(ExecutionException.class)
            .isThrownBy(() -> second.get(5, TimeUnit.SECONDS))
            .withCauseInstanceOf(PlanEditConflictException.class)
            .satisfies(e ->
                assertThat(((PlanEditConflictException) e.getCause()).reason())
                    .isEqualTo(STALE_BASE));
      } finally {
        release.countDown();
      }
      assertThat(plans.history(firstAthlete).versions()).containsExactly(winner);
      assertThat(plans.history(otherAthlete).versions()).containsExactly(loser);
    } finally {
      for (var athlete : List.of(firstAthlete, otherAthlete)) {
        jdbc.sql("delete from plan_version where athlete_id = ?").param(athlete.value()).update();
        jdbc.sql("delete from athlete where id = ?").param(athlete.value()).update();
      }
    }
  }

  private void awaitBlockedBy(int pid, Future<?> competing) throws InterruptedException {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (!jdbc.sql(
            """
            select exists (select 1 from pg_stat_activity where ? = any (pg_blocking_pids(pid)))
            """)
        .param(pid)
        .query(Boolean.class)
        .single()) {
      assertThat(competing.isDone()).as("competing writer completed before waiting").isFalse();
      assertThat(System.nanoTime() - deadline).as("competing writer never waited").isNegative();
      Thread.sleep(10);
    }
  }

  private AthleteId createAthlete() {
    return new AthleteId(
        jdbc.sql("insert into athlete (name) values (?) returning id")
            .param("Plan edit test Athlete")
            .query(UUID.class)
            .single());
  }

  private static void await(CountDownLatch latch) {
    try {
      assertThat(latch.await(10, TimeUnit.SECONDS)).as("latch released").isTrue();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
  }

  private static Duration minutes(int minutes) {
    return Duration.ofMinutes(minutes);
  }
}
