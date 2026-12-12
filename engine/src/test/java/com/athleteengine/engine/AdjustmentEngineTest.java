package com.athleteengine.engine;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.tuple;

import com.athleteengine.engine.DemandProfile.Level;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The founder's reference week from the PRD (#1), evaluated right after Thursday's boxing. */
class AdjustmentEngineTest {

  private static final Discipline BOXING = new Discipline("Boxing");
  private static final Discipline GYM = new Discipline("Gym");

  private static final SessionType SPARRING =
      new SessionType(BOXING, "Sparring", new DemandProfile(Level.HIGH, Level.MEDIUM, Level.HIGH));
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
  private static final SessionType LOWER =
      new SessionType(GYM, "Lower", new DemandProfile(Level.MEDIUM, Level.HIGH, Level.LOW));

  private static final Prescription FULL_BODY_PRESCRIPTION =
      new Prescription(
          List.of(
              lower("Back squat", 4),
              lower("Romanian deadlift", 3),
              upper("Bench press", 3),
              upper("Pull-up", 3)));

  private static final FixedSession THU_BOXING = boxing("thu-boxing", THURSDAY);
  private static final PrescribedSession THU_FULL_BODY =
      gym("thu-full-body", THURSDAY, FULL_BODY, FULL_BODY_PRESCRIPTION);
  private static final PrescribedSession SAT_UPPER =
      gym("sat-upper", SATURDAY, UPPER, new Prescription(List.of(upper("Overhead press", 4))));
  private static final PrescribedSession SUN_LOWER =
      gym("sun-lower", SUNDAY, LOWER, new Prescription(List.of(lower("Deadlift", 4))));

  private static final Plan FOUNDERS_WEEK =
      new Plan(
          List.of(
              boxing("mon-boxing", MONDAY),
              boxing("tue-boxing", TUESDAY),
              gym(
                  "tue-upper",
                  TUESDAY,
                  UPPER_AESTHETIC,
                  new Prescription(List.of(upper("Lateral raise", 4)))),
              THU_BOXING,
              THU_FULL_BODY,
              boxing("fri-boxing", FRIDAY),
              SAT_UPPER,
              SUN_LOWER));

  /** A second lower = high gym Session on Thursday, after the Full Body. */
  private static final PrescribedSession THU_EVENING_LOWER =
      new PrescribedSession(
          "thu-evening-lower",
          LOWER,
          THURSDAY,
          LocalTime.of(19, 0),
          Duration.ofMinutes(60),
          new Prescription(List.of(lower("Front squat", 3))));

  private static final LocalDate TUESDAY_DATE = LocalDate.of(2026, 12, 8);
  private static final LocalDate THURSDAY_DATE = LocalDate.of(2026, 12, 10);
  private static final LocalDate SATURDAY_DATE = LocalDate.of(2026, 12, 12);
  private static final LocalDateTime AFTER_THURSDAY_BOXING = THURSDAY_DATE.atTime(10, 30);

  private final AdjustmentEngine engine = new AdjustmentEngine();

  @Test
  void hardConditioningExchangesThursdayFullBodyWithSaturdayUpper() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            SessionExchange.class,
            exchange -> {
              assertThat(exchange.target())
                  .isEqualTo(new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY));
              assertThat(exchange.partner())
                  .isEqualTo(new SessionOccurrence(SATURDAY_DATE, SAT_UPPER));
              assertThat(exchange.rule()).isEqualTo(AdjustmentRule.R1_LOWER_BODY_CLASH);
              assertThat(exchange.reason()).contains("Boxing · Conditioning", "effort 8");
            });
  }

  @Test
  void hardSparringDoesNotTriggerLowerBodyClash() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(SPARRING, 8)),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).isEmpty();
    assertThat(evaluation.missingLogs()).isEmpty();
  }

  @Test
  void conditioningBelowHardThresholdProposesNothing() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 6)),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).isEmpty();
    assertThat(evaluation.missingLogs()).isEmpty();
  }

  @Test
  void hardConditioningWithoutLaterLowerBodyLightSessionCutsLowerBodySets() {
    Plan weekWithoutLaterUpper =
        new Plan(
            FOUNDERS_WEEK.sessions().stream()
                .filter(session -> !session.equals(SAT_UPPER))
                .toList());

    Evaluation evaluation =
        engine.evaluate(
            weekWithoutLaterUpper,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target())
                  .isEqualTo(new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY));
              assertThat(cut.rule()).isEqualTo(AdjustmentRule.R1_LOWER_BODY_CLASH);
              assertThat(cut.adjusted())
                  .isEqualTo(
                      new Prescription(
                          List.of(
                              lower("Back squat", 2),
                              lower("Romanian deadlift", 2),
                              upper("Bench press", 3),
                              upper("Pull-up", 3))));
              assertThat(cut.reason()).contains("Boxing · Conditioning", "effort 8");
            });
  }

  @Test
  void volumeCutKeepsTwoThirdsOfLowerBodySetsFlooredWithAtLeastOne() {
    PrescribedSession fullBody =
        gym(
            "thu-full-body",
            THURSDAY,
            FULL_BODY,
            new Prescription(
                List.of(lower("Back squat", 4), lower("Lunge", 2), upper("Bench press", 3))));

    Evaluation evaluation =
        engine.evaluate(
            weekWithoutLaterUpperAndThursdayFullBody(fullBody),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut ->
                assertThat(cut.adjusted())
                    .isEqualTo(
                        new Prescription(
                            List.of(
                                lower("Back squat", 2),
                                lower("Lunge", 1),
                                upper("Bench press", 3)))));
  }

  @Test
  void volumeCutThatChangesNoSetsIsNotProposedWhenLowerBodyExercisesHaveOneSet() {
    PrescribedSession fullBody =
        gym(
            "thu-full-body",
            THURSDAY,
            FULL_BODY,
            new Prescription(
                List.of(
                    lower("Back squat", 1),
                    lower("Romanian deadlift", 1),
                    upper("Bench press", 3))));

    Evaluation evaluation =
        engine.evaluate(
            weekWithoutLaterUpperAndThursdayFullBody(fullBody),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).isEmpty();
    assertThat(evaluation.missingLogs()).isEmpty();
  }

  @Test
  void volumeCutThatChangesNoSetsIsNotProposedWhenPrescriptionHasNoLowerBodyExercises() {
    PrescribedSession fullBody =
        gym(
            "thu-full-body",
            THURSDAY,
            FULL_BODY,
            new Prescription(List.of(upper("Bench press", 3), upper("Pull-up", 3))));

    Evaluation evaluation =
        engine.evaluate(
            weekWithoutLaterUpperAndThursdayFullBody(fullBody),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).isEmpty();
    assertThat(evaluation.missingLogs()).isEmpty();
  }

  @Test
  void missingThursdayLogProposesNothingAndAsksForTheLog() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).isEmpty();
    assertThat(evaluation.missingLogs())
        .containsExactly(
            new MissingLog(
                THURSDAY_DATE.atTime(9, 0),
                Optional.of(BOXING),
                Set.of(MissingLog.Field.EFFORT, MissingLog.Field.SESSION_TYPE)));
  }

  @Test
  void thursdayLoggedWithoutEffortProposesNothingAndAsksForTheEffort() {
    LoggedSession withoutEffort =
        new LoggedSession(
            THURSDAY_DATE.atTime(9, 0),
            60,
            Optional.of(CONDITIONING),
            OptionalInt.empty(),
            Optional.of(THU_BOXING.id()));

    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(withoutEffort),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).isEmpty();
    assertThat(evaluation.missingLogs())
        .containsExactly(
            new MissingLog(
                THURSDAY_DATE.atTime(9, 0), Optional.of(BOXING), Set.of(MissingLog.Field.EFFORT)));
  }

  @Test
  void skippedTuesdayUpperInTheWindowIsNoMissingLogAndAdjustmentsStillCome() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(new SkippedSession("tue-upper", TUESDAY_DATE)),
            twoDayWindow(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            SessionExchange.class,
            exchange -> {
              assertThat(exchange.target())
                  .isEqualTo(new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY));
              assertThat(exchange.partner())
                  .isEqualTo(new SessionOccurrence(SATURDAY_DATE, SAT_UPPER));
            });
  }

  @Test
  void tuesdayUpperNeitherLoggedNorSkippedIsStillAMissingLog() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            twoDayWindow(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).isEmpty();
    assertThat(evaluation.missingLogs())
        .containsExactly(
            new MissingLog(
                TUESDAY_DATE.atTime(17, 0), Optional.of(GYM), Set.of(MissingLog.Field.EFFORT)));
  }

  @Test
  void skippedThursdayBoxingIsNoMissingLog() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(),
            List.of(new SkippedSession(THU_BOXING.id(), THURSDAY_DATE)),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void skippedThursdayFullBodyGetsNoAdjustment() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(new SkippedSession(THU_FULL_BODY.id(), THURSDAY_DATE)),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void skippedSaturdayUpperIsNoExchangePartnerSoTheNextLowerBodyLightOneIs() {
    PrescribedSession friUpper =
        gym("fri-upper", FRIDAY, UPPER, new Prescription(List.of(upper("Row", 4))));
    Plan weekWithTwoLaterUppers =
        new Plan(Stream.concat(FOUNDERS_WEEK.sessions().stream(), Stream.of(friUpper)).toList());

    Evaluation evaluation =
        engine.evaluate(
            weekWithTwoLaterUppers,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(new SkippedSession(friUpper.id(), THURSDAY_DATE.plusDays(1))),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            SessionExchange.class,
            exchange ->
                assertThat(exchange.partner())
                    .isEqualTo(new SessionOccurrence(SATURDAY_DATE, SAT_UPPER)));
  }

  @Test
  void skippedSaturdayUpperLeavesNoExchangePartnerSoLowerBodySetsAreCut() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(new SkippedSession(SAT_UPPER.id(), SATURDAY_DATE)),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut ->
                assertThat(cut.target())
                    .isEqualTo(new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY)));
  }

  @Test
  void twoTargetsExchangeWithDifferentPartnersEarliestTargetChoosingFirst() {
    PrescribedSession friUpper =
        gym("fri-upper", FRIDAY, UPPER, new Prescription(List.of(upper("Row", 4))));
    Plan week =
        new Plan(
            Stream.concat(FOUNDERS_WEEK.sessions().stream(), Stream.of(THU_EVENING_LOWER, friUpper))
                .toList());

    Evaluation evaluation =
        engine.evaluate(
            week,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .allSatisfy(adjustment -> assertThat(adjustment).isInstanceOf(SessionExchange.class))
        .map(adjustment -> (SessionExchange) adjustment)
        .extracting(SessionExchange::target, SessionExchange::partner)
        .containsExactly(
            tuple(
                new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY),
                new SessionOccurrence(THURSDAY_DATE.plusDays(1), friUpper)),
            tuple(
                new SessionOccurrence(THURSDAY_DATE, THU_EVENING_LOWER),
                new SessionOccurrence(SATURDAY_DATE, SAT_UPPER)));
  }

  @Test
  void twoTargetsWithOnePartnerLeaveTheLaterTargetAVolumeCut() {
    Plan week =
        new Plan(
            Stream.concat(FOUNDERS_WEEK.sessions().stream(), Stream.of(THU_EVENING_LOWER))
                .toList());

    Evaluation evaluation =
        engine.evaluate(
            week,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            RuleSettings.founderDefaults(),
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).hasSize(2);
    assertThat(evaluation.adjustments().get(0))
        .isInstanceOfSatisfying(
            SessionExchange.class,
            exchange -> {
              assertThat(exchange.target())
                  .isEqualTo(new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY));
              assertThat(exchange.partner())
                  .isEqualTo(new SessionOccurrence(SATURDAY_DATE, SAT_UPPER));
            });
    assertThat(evaluation.adjustments().get(1))
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target())
                  .isEqualTo(new SessionOccurrence(THURSDAY_DATE, THU_EVENING_LOWER));
              assertThat(cut.adjusted())
                  .isEqualTo(new Prescription(List.of(lower("Front squat", 2))));
            });
  }

  @Test
  void anOccurrenceBothLoggedAndSkippedIsRejected() {
    assertRejected(List.of(new SkippedSession(THU_BOXING.id(), THURSDAY_DATE)));
  }

  @Test
  void aSkippedSessionOfAnUnknownPlannedSessionIsRejected() {
    assertRejected(List.of(new SkippedSession("wed-yoga", THURSDAY_DATE.minusDays(1))));
  }

  @Test
  void aSkippedSessionOnAnotherDayThanItsPlannedSessionIsRejected() {
    assertRejected(List.of(new SkippedSession(SAT_UPPER.id(), THURSDAY_DATE)));
  }

  private void assertRejected(List<SkippedSession> skipped) {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            engine.evaluate(
                FOUNDERS_WEEK,
                List.of(thursdayBoxingLogged(CONDITIONING, 8)),
                skipped,
                RuleSettings.founderDefaults(),
                AFTER_THURSDAY_BOXING));
  }

  private static RuleSettings twoDayWindow() {
    RuleSettings defaults = RuleSettings.founderDefaults();
    return new RuleSettings(
        defaults.activeRules(),
        defaults.hardEffortThreshold(),
        Duration.ofDays(2),
        defaults.leversByAxis(),
        defaults.volumeCut());
  }

  /** The founder's week with no lower = low partner after Thursday, and the given Full Body. */
  private static Plan weekWithoutLaterUpperAndThursdayFullBody(PrescribedSession fullBody) {
    return new Plan(
        FOUNDERS_WEEK.sessions().stream()
            .filter(session -> !session.equals(SAT_UPPER))
            .map(session -> session.equals(THU_FULL_BODY) ? fullBody : session)
            .toList());
  }

  private static LoggedSession thursdayBoxingLogged(SessionType type, int effort) {
    return new LoggedSession(
        THURSDAY_DATE.atTime(9, 0),
        60,
        Optional.of(type),
        OptionalInt.of(effort),
        Optional.of(THU_BOXING.id()));
  }

  private static FixedSession boxing(String id, DayOfWeek day) {
    return new FixedSession(id, BOXING, day, LocalTime.of(9, 0), Duration.ofMinutes(60));
  }

  private static PrescribedSession gym(
      String id, DayOfWeek day, SessionType type, Prescription prescription) {
    return new PrescribedSession(
        id, type, day, LocalTime.of(17, 0), Duration.ofMinutes(75), prescription);
  }

  private static PrescribedExercise lower(String name, int sets) {
    return new PrescribedExercise(name, BodyRegion.LOWER_BODY, sets, 2);
  }

  private static PrescribedExercise upper(String name, int sets) {
    return new PrescribedExercise(name, BodyRegion.UPPER_BODY, sets, 2);
  }
}
