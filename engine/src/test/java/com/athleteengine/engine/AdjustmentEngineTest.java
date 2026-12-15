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

import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The founder's reference week from the PRD (#1), evaluated right after Thursday's boxing. */
class AdjustmentEngineTest {

  private static final Discipline BOXING = new Discipline("Boxing");
  private static final Discipline GYM = new Discipline("Gym");

  private static final DisciplinePriority BOXING_FIRST =
      new DisciplinePriority(List.of(BOXING, GYM));
  private static final DisciplinePriority GYM_FIRST = new DisciplinePriority(List.of(GYM, BOXING));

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

  private static final PrescribedSession TUE_UPPER =
      gym(
          "tue-upper",
          TUESDAY,
          UPPER_AESTHETIC,
          new Prescription(List.of(upper("Lateral raise", 4))));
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
              TUE_UPPER,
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
  private static final LocalDate FRIDAY_DATE = LocalDate.of(2026, 12, 11);
  private static final LocalDate SATURDAY_DATE = LocalDate.of(2026, 12, 12);
  private static final LocalDateTime AFTER_THURSDAY_BOXING = THURSDAY_DATE.atTime(10, 30);

  /** Saturday's gym Session starts within 24 h; Thursday's gym Session is out of the window. */
  private static final LocalDateTime FRIDAY_EVENING = FRIDAY_DATE.atTime(18, 0);

  private static final SessionOccurrence THURSDAY_FULL_BODY =
      new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY);

  private static final SessionOccurrence SATURDAY_UPPER =
      new SessionOccurrence(SATURDAY_DATE, SAT_UPPER);

  private static final AdjustmentRule R1 = AdjustmentRule.R1_LOWER_BODY_CLASH;
  private static final AdjustmentRule R2 = AdjustmentRule.R2_UPPER_BODY_CLASH;
  private static final AdjustmentRule R3 = AdjustmentRule.R3_SYSTEMIC;

  private final AdjustmentEngine engine = new AdjustmentEngine();

  @Test
  void hardConditioningExchangesThursdayFullBodyWithSaturdayUpper() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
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
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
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
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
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
            List.of(),
            twoDayWindow(),
            BOXING_FIRST,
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
            List.of(),
            twoDayWindow(),
            BOXING_FIRST,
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
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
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
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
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
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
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
  void tuesdaySparringAtSevenCutsUpperBodySetsOfTuesdayUpper() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(boxingLogged("tue-boxing", TUESDAY_DATE, SPARRING, 7)),
            List.of(),
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            TUESDAY_DATE.atTime(10, 30));

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target()).isEqualTo(new SessionOccurrence(TUESDAY_DATE, TUE_UPPER));
              assertThat(cut.rule()).isEqualTo(AdjustmentRule.R2_UPPER_BODY_CLASH);
              assertThat(cut.adjusted())
                  .isEqualTo(new Prescription(List.of(upper("Lateral raise", 2))));
              assertThat(cut.reason()).contains("Boxing · Sparring at effort 7 on Tue 09:00");
            });
  }

  @Test
  void thursdaySparringAtEightOnlyCutsIntensityOfThursdayFullBody() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(SPARRING, 8)),
            List.of(),
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            IntensityCut.class,
            cut -> {
              assertThat(cut.target())
                  .isEqualTo(new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY));
              assertThat(cut.rule()).isEqualTo(AdjustmentRule.R3_SYSTEMIC);
              assertThat(cut.lever()).isEqualTo(Lever.CUT_INTENSITY);
              assertThat(cut.adjusted())
                  .isEqualTo(
                      new Prescription(
                          List.of(
                              lower("Back squat", 4, 4),
                              lower("Romanian deadlift", 3, 4),
                              upper("Bench press", 3, 4),
                              upper("Pull-up", 3, 4))));
              assertThat(cut.reason()).contains("Boxing · Sparring at effort 8 on Thu 09:00");
            });
  }

  @Test
  void thursdayConditioningAtEightExchangesAndCutsIntensityOfThursdayFullBody() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    SessionOccurrence thursdayFullBody = new SessionOccurrence(THURSDAY_DATE, THU_FULL_BODY);
    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .extracting(Adjustment::target, Adjustment::rule, Adjustment::lever)
        .containsExactly(
            tuple(thursdayFullBody, AdjustmentRule.R1_LOWER_BODY_CLASH, Lever.EXCHANGE),
            tuple(thursdayFullBody, AdjustmentRule.R3_SYSTEMIC, Lever.CUT_INTENSITY));
    assertThat(evaluation.adjustments())
        .allSatisfy(adjustment ->
            assertThat(adjustment.reason())
                .contains("Boxing · Conditioning at effort 8 on Thu 09:00"));
  }

  @Test
  void withLowerBodyClashDisabledThursdayFullBodyIsNeitherExchangedNorVolumeCut() {
    RuleSettings withoutR1 =
        RuleSettings.founderDefaults().toBuilder()
            .activeRules(Set.of(AdjustmentRule.R2_UPPER_BODY_CLASH, AdjustmentRule.R3_SYSTEMIC))
            .build();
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
            List.of(),
            withoutR1,
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            IntensityCut.class,
            cut -> assertThat(cut.rule()).isEqualTo(AdjustmentRule.R3_SYSTEMIC));
  }

  @Test
  void gymFirstThursdayConditioningAtSevenIsNotHardForThursdayFullBody() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 7)),
            List.of(),
            List.of(),
            RuleSettings.founderDefaults(),
            GYM_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void gymFirstThursdayConditioningAtEightIsStillHardForThursdayFullBody() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(),
            onlyLowerBodyClash(),
            GYM_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).singleElement().isInstanceOf(SessionExchange.class);
  }

  @Test
  void intensityCutTakesTenPercentOffPercentBasedLoadsAndAddsTwoRepsInReserveElsewhere() {
    PrescribedSession fullBody =
        gym(
            "thu-full-body",
            THURSDAY,
            FULL_BODY,
            new Prescription(
                List.of(
                    new PrescribedExercise(
                        "Back squat",
                        BodyRegion.LOWER_BODY,
                        4,
                        new Intensity.PercentOfOneRepMax(80)),
                    upper("Bench press", 3))));
    Plan week =
        new Plan(
            FOUNDERS_WEEK.sessions().stream()
                .map(session -> session.equals(THU_FULL_BODY) ? fullBody : session)
                .toList());

    Evaluation evaluation =
        engine.evaluate(
            week,
            List.of(thursdayBoxingLogged(SPARRING, 8)),
            List.of(),
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            IntensityCut.class,
            cut ->
                assertThat(cut.adjusted())
                    .isEqualTo(
                        new Prescription(
                            List.of(
                                new PrescribedExercise(
                                    "Back squat",
                                    BodyRegion.LOWER_BODY,
                                    4,
                                    new Intensity.PercentOfOneRepMax(72)),
                                upper("Bench press", 3, 4)))));
  }

  @Test
  void lowerBodyAllowingOnlyVolumeCutsCutsSetsEvenWithALaterLowerBodyLightSession() {
    RuleSettings noExchange =
        onlyLowerBodyClash().toBuilder()
            .leversByAxis(
                Map.of(
                    Axis.SYSTEMIC, Set.of(Lever.CUT_INTENSITY),
                    Axis.LOWER_BODY, Set.of(Lever.CUT_VOLUME),
                    Axis.UPPER_BODY_IMPACT, Set.of(Lever.CUT_VOLUME)))
            .build();

    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(),
            noExchange,
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).singleElement().isInstanceOf(VolumeCut.class);
  }

  @Test
  void aLowerHardThresholdMakesConditioningAtSixHard() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 6)),
            List.of(),
            List.of(),
            onlyLowerBodyClash().toBuilder().hardEffortThreshold(6).build(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).singleElement().isInstanceOf(SessionExchange.class);
  }

  @Test
  void intensityCutThatChangesNothingIsNotProposedWhenPrescriptionHasNoExercises() {
    PrescribedSession emptyFullBody =
        gym("thu-full-body", THURSDAY, FULL_BODY, new Prescription(List.of()));
    Plan week =
        new Plan(
            FOUNDERS_WEEK.sessions().stream()
                .map(session -> session.equals(THU_FULL_BODY) ? emptyFullBody : session)
                .toList());

    Evaluation evaluation =
        engine.evaluate(
            week,
            List.of(thursdayBoxingLogged(SPARRING, 8)),
            List.of(),
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).isEmpty();
    assertThat(evaluation.missingLogs()).isEmpty();
  }

  @Test
  void acceptedLowerBodyVolumeCutIsNotFollowedByAnExchangeEvenWithALaterLowerBodyLightSession() {
    // Saturday's Upper (lower = low) would otherwise be Thursday Full Body's exchange partner.
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void rejectedLowerBodyVolumeCutEndsTheLowerBodyClashForThatOccurrence() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.rejected(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void rejectedExchangeLeavesItsPartnerFreeForTheNextTarget() {
    Plan week =
        new Plan(
            Stream.concat(FOUNDERS_WEEK.sessions().stream(), Stream.of(THU_EVENING_LOWER))
                .toList());

    Evaluation evaluation =
        engine.evaluate(
            week,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.rejected(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).hasSize(2);
    assertThat(evaluation.adjustments().get(0))
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(cut.rule()).isEqualTo(R1);
            });
    assertThat(evaluation.adjustments().get(1))
        .isInstanceOfSatisfying(
            SessionExchange.class,
            exchange -> {
              assertThat(exchange.target())
                  .isEqualTo(new SessionOccurrence(THURSDAY_DATE, THU_EVENING_LOWER));
              assertThat(exchange.partner()).isEqualTo(SATURDAY_UPPER);
            });
  }

  @Test
  void rejectedExchangeEndsExchangesForThatOccurrenceSoAnotherPartnerIsNotProposed() {
    PrescribedSession friUpper =
        gym("fri-upper", FRIDAY, UPPER, new Prescription(List.of(upper("Row", 4))));
    Plan week =
        new Plan(Stream.concat(FOUNDERS_WEEK.sessions().stream(), Stream.of(friUpper)).toList());

    Evaluation evaluation =
        engine.evaluate(
            week,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.rejected(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(cut.rule()).isEqualTo(R1);
            });
  }

  @Test
  void afterAcceptedExchangeSaturdayIsEvaluatedAsFullBodySoLowerBodyClashFiresOnIt() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(boxingLogged("fri-boxing", FRIDAY_DATE, CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            FRIDAY_EVENING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target()).isEqualTo(SATURDAY_UPPER);
              assertThat(cut.rule()).isEqualTo(R1);
              assertThat(cut.reason()).contains("Gym · Full Body loads it too");
            });
  }

  @Test
  void afterAcceptedExchangeSaturdayIsNoExchangePartnerThoughPlannedAsLowerBodyLight() {
    PrescribedSession friEveningLower =
        new PrescribedSession(
            "fri-evening-lower",
            LOWER,
            FRIDAY,
            LocalTime.of(19, 0),
            Duration.ofMinutes(60),
            new Prescription(List.of(lower("Front squat", 3))));
    Plan week =
        new Plan(
            Stream.concat(FOUNDERS_WEEK.sessions().stream(), Stream.of(friEveningLower)).toList());

    Evaluation evaluation =
        engine.evaluate(
            week,
            List.of(boxingLogged("fri-boxing", FRIDAY_DATE, CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            FRIDAY_EVENING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .extracting(Adjustment::lever, Adjustment::target)
        .containsExactly(
            tuple(Lever.CUT_VOLUME, new SessionOccurrence(FRIDAY_DATE, friEveningLower)),
            tuple(Lever.CUT_VOLUME, SATURDAY_UPPER));
  }

  @Test
  void afterAcceptedExchangeAndThursdayIntensityCutSaturdayIsAnUncutFullBody() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(boxingLogged("fri-boxing", FRIDAY_DATE, CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER)),
                DecidedAdjustment.accepted(intensityCut(THURSDAY_FULL_BODY))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            FRIDAY_EVENING);

    // Full Body's exercises at their planned reps in reserve: only R1's own cut of lower-body sets.
    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target()).isEqualTo(SATURDAY_UPPER);
              assertThat(cut.adjusted())
                  .isEqualTo(
                      new Prescription(
                          List.of(
                              lower("Back squat", 2),
                              lower("Romanian deadlift", 2),
                              upper("Bench press", 3),
                              upper("Pull-up", 3))));
            });
  }

  @Test
  void thursdayFullBodyWithAnAcceptedIntensityCutIsNoExchangeTargetSoLowerBodySetsAreCut() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.accepted(intensityCut(THURSDAY_FULL_BODY))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class, cut -> assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY));
  }

  @Test
  void saturdayUpperWithAnAcceptedVolumeCutIsNoExchangePartnerSoLowerBodySetsAreCut() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(volumeCut(SATURDAY_UPPER, BodyRegion.UPPER_BODY, R2))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class, cut -> assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY));
  }

  @Test
  void anAlreadyExchangedOccurrenceIsNoExchangePartnerEvenWhenNowLowerBodyLight() {
    SessionOccurrence sundayLower = new SessionOccurrence(SATURDAY_DATE.plusDays(1), SUN_LOWER);

    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.accepted(exchange(SATURDAY_UPPER, sundayLower))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class, cut -> assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY));
  }

  @Test
  void afterAcceptedExchangeThursdayLoggedWithoutSessionTypeCountsAsUpper() {
    LoggedSession thursdayGym =
        new LoggedSession(
            THURSDAY_DATE.atTime(17, 0),
            75,
            Optional.empty(),
            OptionalInt.of(8),
            Optional.of(THU_FULL_BODY.id()));

    // As Full Body (lower = high) at effort 8, it would clash with Saturday's Full Body under R1.
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayGym, boxingLogged("fri-boxing", FRIDAY_DATE, SPARRING, 5)),
            List.of(),
            List.of(DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            onlyLowerBodyClash().toBuilder().lookBackWindow(Duration.ofHours(26)).build(),
            BOXING_FIRST,
            FRIDAY_EVENING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void twoAcceptedVolumeCutsOnDifferentBodyRegionsCompose() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(SPARRING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1)),
                DecidedAdjustment.accepted(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.UPPER_BODY, R2))),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            IntensityCut.class,
            cut ->
                assertThat(cut.adjusted())
                    .isEqualTo(
                        new Prescription(
                            List.of(
                                lower("Back squat", 2, 4),
                                lower("Romanian deadlift", 2, 4),
                                upper("Bench press", 2, 4),
                                upper("Pull-up", 2, 4)))));
  }

  @Test
  void acceptedExchangeAndIntensityCutLeaveThursdayAnUpperWithCutIntensity() {
    LoggedSession earlySparring =
        new LoggedSession(
            THURSDAY_DATE.atTime(7, 0),
            60,
            Optional.of(SPARRING),
            OptionalInt.of(7),
            Optional.empty());

    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(earlySparring, thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER)),
                DecidedAdjustment.accepted(intensityCut(THURSDAY_FULL_BODY))),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(cut.rule()).isEqualTo(R2);
              assertThat(cut.adjusted())
                  .isEqualTo(new Prescription(List.of(upper("Overhead press", 2, 4))));
            });
  }

  @Test
  void skippingSaturdayAfterAcceptedExchangeKeepsThursdayAsUpper() {
    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(new SkippedSession(SAT_UPPER.id(), SATURDAY_DATE)),
            List.of(DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            IntensityCut.class,
            cut -> {
              assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(cut.adjusted())
                  .isEqualTo(new Prescription(List.of(upper("Overhead press", 4, 4))));
              assertThat(cut.reason()).contains("cut the intensity of Gym · Upper");
            });
  }

  @Test
  void acceptedVolumeCutIsReappliedOverTheEditedPrescription() {
    Evaluation evaluation =
        engine.evaluate(
            weekWithoutLaterUpperAndThursdayFullBody(thursdayFullBodyWithFiveSquatSets()),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1))),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            IntensityCut.class,
            cut ->
                assertThat(cut.adjusted())
                    .isEqualTo(
                        new Prescription(
                            List.of(
                                lower("Back squat", 3, 4),
                                lower("Romanian deadlift", 2, 4),
                                upper("Bench press", 3, 4),
                                upper("Pull-up", 3, 4)))));
  }

  @Test
  void acceptedIntensityCutIsReappliedOverTheEditedPrescription() {
    Evaluation evaluation =
        engine.evaluate(
            weekWithoutLaterUpperAndThursdayFullBody(thursdayFullBodyWithFiveSquatSets()),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.accepted(intensityCut(THURSDAY_FULL_BODY))),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.rule()).isEqualTo(R1);
              assertThat(cut.adjusted())
                  .isEqualTo(
                      new Prescription(
                          List.of(
                              lower("Back squat", 3, 4),
                              lower("Romanian deadlift", 2, 4),
                              upper("Bench press", 3, 4),
                              upper("Pull-up", 3, 4))));
            });
  }

  @Test
  void acceptedVolumeCutOfABodyRegionNoLongerPrescribedChangesNothingButStillEndsItsRule() {
    PrescribedSession upperOnlyFullBody =
        gym(
            "thu-full-body",
            THURSDAY,
            FULL_BODY,
            new Prescription(List.of(upper("Bench press", 3), upper("Pull-up", 3))));

    // Without the accepted cut, R1 would exchange Thursday with Saturday's Upper.
    Evaluation evaluation =
        engine.evaluate(
            withSession(FOUNDERS_WEEK, upperOnlyFullBody),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1))),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            IntensityCut.class,
            cut ->
                assertThat(cut.adjusted())
                    .isEqualTo(
                        new Prescription(
                            List.of(upper("Bench press", 3, 4), upper("Pull-up", 3, 4)))));
  }

  @Test
  void acceptedExchangeSwapsThePlanContentAfterSaturdaysSessionTypeChanges() {
    PrescribedSession aestheticSaturday =
        gym(
            "sat-upper",
            SATURDAY,
            UPPER_AESTHETIC,
            new Prescription(List.of(upper("Lateral raise", 5))));
    Plan edited =
        withSession(
            withSession(FOUNDERS_WEEK, aestheticSaturday), thursdayFullBodyWithFiveSquatSets());
    List<DecidedAdjustment> decided =
        List.of(DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER)));

    Evaluation onThursday =
        engine.evaluate(
            edited,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            decided,
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);
    Evaluation onSaturday =
        engine.evaluate(
            edited,
            List.of(boxingLogged("fri-boxing", FRIDAY_DATE, CONDITIONING, 8)),
            List.of(),
            decided,
            onlyLowerBodyClash(),
            BOXING_FIRST,
            FRIDAY_EVENING);

    assertThat(onThursday.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            IntensityCut.class,
            cut -> {
              assertThat(cut.target().key()).isEqualTo(THURSDAY_FULL_BODY.key());
              assertThat(cut.adjusted())
                  .isEqualTo(new Prescription(List.of(upper("Lateral raise", 5, 4))));
              assertThat(cut.reason()).contains("cut the intensity of Gym · Upper (aesthetic)");
            });
    assertThat(onSaturday.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target().key()).isEqualTo(SATURDAY_UPPER.key());
              assertThat(cut.adjusted())
                  .isEqualTo(
                      new Prescription(
                          List.of(
                              lower("Back squat", 3),
                              lower("Romanian deadlift", 2),
                              upper("Bench press", 3),
                              upper("Pull-up", 3))));
              assertThat(cut.reason()).contains("Gym · Full Body loads it too");
            });
  }

  @Test
  void rejectedIntensityCutIsNotProposedAgainAfterThePrescriptionIsEdited() {
    Evaluation evaluation =
        engine.evaluate(
            withSession(FOUNDERS_WEEK, thursdayFullBodyWithFiveSquatSets()),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.rejected(intensityCut(THURSDAY_FULL_BODY))),
            RuleSettings.founderDefaults().toBuilder().activeRules(Set.of(R3)).build(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void rejectedVolumeCutStillEndsTheLowerBodyClashAfterThePrescriptionIsEdited() {
    Evaluation evaluation =
        engine.evaluate(
            weekWithoutLaterUpperAndThursdayFullBody(thursdayFullBodyWithFiveSquatSets()),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.rejected(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void rejectedExchangeIsNotProposedAgainAfterBothSessionsAreEdited() {
    PrescribedSession editedSaturday =
        gym("sat-upper", SATURDAY, UPPER, new Prescription(List.of(upper("Overhead press", 5))));

    Evaluation evaluation =
        engine.evaluate(
            withSession(
                withSession(FOUNDERS_WEEK, editedSaturday), thursdayFullBodyWithFiveSquatSets()),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.rejected(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> assertThat(cut.target().key()).isEqualTo(THURSDAY_FULL_BODY.key()));
  }

  @Test
  void rejectedExchangeStillEndsExchangesForThatOccurrenceAfterItsPartnerIsRemoved() {
    PrescribedSession friUpper =
        gym("fri-upper", FRIDAY, UPPER, new Prescription(List.of(upper("Row", 4))));
    Plan week =
        new Plan(
            Stream.concat(weekWithoutLaterUpper().sessions().stream(), Stream.of(friUpper))
                .toList());

    Evaluation evaluation =
        engine.evaluate(
            week,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.rejected(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(cut.rule()).isEqualTo(R1);
            });
  }

  @Test
  void aDecidedAdjustmentOnARemovedSessionIsIgnored() {
    Evaluation evaluation =
        engine.evaluate(
            weekWithoutLaterUpper(),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(volumeCut(SATURDAY_UPPER, BodyRegion.UPPER_BODY, R2))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class, cut -> assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY));
  }

  @Test
  void aDecidedAdjustmentOnASessionMovedToAnotherDayIsIgnored() {
    PrescribedSession movedToFriday =
        gym("thu-full-body", FRIDAY, FULL_BODY, FULL_BODY_PRESCRIPTION);

    // The cut was accepted on Thursday; Friday's occurrence of the moved Session is a new one.
    Evaluation evaluation =
        engine.evaluate(
            withSession(FOUNDERS_WEEK, movedToFriday),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            THURSDAY_DATE.atTime(18, 0));

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            SessionExchange.class,
            exchange -> {
              assertThat(exchange.target())
                  .isEqualTo(new SessionOccurrence(FRIDAY_DATE, movedToFriday));
              assertThat(exchange.partner()).isEqualTo(SATURDAY_UPPER);
            });
  }

  @Test
  void aDecidedAdjustmentOnASessionThatBecameFixedIsIgnored() {
    FixedSession fixedFullBody =
        new FixedSession("thu-full-body", GYM, THURSDAY, LocalTime.of(17, 0), Duration.ofHours(1));

    Evaluation evaluation =
        engine.evaluate(
            withSession(FOUNDERS_WEEK, fixedFullBody),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1))),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void anAcceptedExchangeWithARemovedPartnerIsIgnoredAndThursdayKeepsItsOwnContent() {
    Evaluation evaluation =
        engine.evaluate(
            weekWithoutLaterUpper(),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    // Still a Full Body, and changed by no accepted Adjustment, so R1 cuts its lower-body sets.
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            VolumeCut.class,
            cut -> {
              assertThat(cut.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(cut.reason()).contains("Gym · Full Body loads it too");
            });
  }

  @Test
  void decidedAdjustmentsOutsideLastThisAndNextWeekAreIgnored() {
    SessionOccurrence longAgo = new SessionOccurrence(THURSDAY_DATE.minusWeeks(2), THU_FULL_BODY);
    SessionOccurrence farAhead = new SessionOccurrence(THURSDAY_DATE.plusWeeks(2), THU_FULL_BODY);

    Evaluation evaluation =
        engine.evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(volumeCut(longAgo, BodyRegion.LOWER_BODY, R1)),
                DecidedAdjustment.accepted(volumeCut(longAgo, BodyRegion.LOWER_BODY, R1)),
                DecidedAdjustment.rejected(exchange(farAhead, SATURDAY_UPPER))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            SessionExchange.class,
            exchange -> {
              assertThat(exchange.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(exchange.partner()).isEqualTo(SATURDAY_UPPER);
            });
  }

  @Test
  void anOccurrenceBothLoggedAndSkippedIsInvalidInput() {
    assertInvalidInput(List.of(new SkippedSession(THU_BOXING.id(), THURSDAY_DATE)));
  }

  @Test
  void aSkippedSessionOfAnUnknownPlannedSessionIsInvalidInput() {
    assertInvalidInput(List.of(new SkippedSession("wed-yoga", THURSDAY_DATE.minusDays(1))));
  }

  @Test
  void aSkippedSessionOnAnotherDayThanItsPlannedSessionIsInvalidInput() {
    assertInvalidInput(List.of(new SkippedSession(SAT_UPPER.id(), THURSDAY_DATE)));
  }

  @Test
  void twoAcceptedExchangesSharingAnOccurrenceAreInvalidInput() {
    SessionOccurrence sundayLower = new SessionOccurrence(SATURDAY_DATE.plusDays(1), SUN_LOWER);

    assertDecidedInvalidInput(
        List.of(
            DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER)),
            DecidedAdjustment.accepted(exchange(SATURDAY_UPPER, sundayLower))));
  }

  @Test
  void twoAcceptedAdjustmentsOfOneRuleOnOneOccurrenceAreInvalidInput() {
    VolumeCut cut = volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1);

    assertDecidedInvalidInput(
        List.of(DecidedAdjustment.accepted(cut), DecidedAdjustment.accepted(cut)));
  }

  @Test
  void twoAcceptedExchangesSharingAnOccurrenceAreValidWhenOneHasLapsed() {
    SessionOccurrence sundayLower = new SessionOccurrence(SATURDAY_DATE.plusDays(1), SUN_LOWER);
    Plan withoutSunday =
        new Plan(
            FOUNDERS_WEEK.sessions().stream()
                .filter(session -> !session.equals(SUN_LOWER))
                .toList());

    // Thursday is exchanged with Saturday, so it is an Upper and R1 has nothing to say.
    Evaluation evaluation =
        engine.evaluate(
            withoutSunday,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER)),
                DecidedAdjustment.accepted(exchange(SATURDAY_UPPER, sundayLower))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void twoAcceptedExchangesSharingAnOccurrenceAreInvalidInputEvenWithDifferentSnapshots() {
    SessionOccurrence sundayLower = new SessionOccurrence(SATURDAY_DATE.plusDays(1), SUN_LOWER);
    SessionOccurrence staleSaturday =
        new SessionOccurrence(
            SATURDAY_DATE,
            gym("sat-upper", SATURDAY, UPPER, new Prescription(List.of(upper("Row", 3)))));

    assertDecidedInvalidInput(
        List.of(
            DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER)),
            DecidedAdjustment.accepted(exchange(staleSaturday, sundayLower))));
  }

  @Test
  void twoAcceptedAdjustmentsOfOneRuleOnOneOccurrenceAreInvalidInputEvenWithDifferentSnapshots() {
    SessionOccurrence staleThursday =
        new SessionOccurrence(THURSDAY_DATE, thursdayFullBodyWithFiveSquatSets());

    assertDecidedInvalidInput(
        List.of(
            DecidedAdjustment.accepted(volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1)),
            DecidedAdjustment.accepted(volumeCut(staleThursday, BodyRegion.LOWER_BODY, R1))));
  }

  private void assertInvalidInput(List<SkippedSession> skipped) {
    assertInvalidInput(skipped, List.of());
  }

  private void assertDecidedInvalidInput(List<DecidedAdjustment> decided) {
    assertInvalidInput(List.of(), decided);
  }

  private void assertInvalidInput(List<SkippedSession> skipped, List<DecidedAdjustment> decided) {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            engine.evaluate(
                FOUNDERS_WEEK,
                List.of(thursdayBoxingLogged(CONDITIONING, 8)),
                skipped,
                decided,
                RuleSettings.founderDefaults(),
                BOXING_FIRST,
                AFTER_THURSDAY_BOXING));
  }

  private static Plan weekWithoutLaterUpper() {
    return new Plan(
        FOUNDERS_WEEK.sessions().stream().filter(session -> !session.equals(SAT_UPPER)).toList());
  }

  /** {@code plan} with the Session of the same id as {@code edited} replaced by it. */
  private static Plan withSession(Plan plan, PlannedSession edited) {
    return new Plan(
        plan.sessions().stream()
            .map(session -> session.id().equals(edited.id()) ? edited : session)
            .toList());
  }

  /** Thursday's Full Body edited after a decision: 5 sets of back squat instead of 4. */
  private static PrescribedSession thursdayFullBodyWithFiveSquatSets() {
    return gym(
        "thu-full-body",
        THURSDAY,
        FULL_BODY,
        new Prescription(
            List.of(
                lower("Back squat", 5),
                lower("Romanian deadlift", 3),
                upper("Bench press", 3),
                upper("Pull-up", 3))));
  }

  /** A volume cut as the Athlete decided it; its displayed Prescription is irrelevant here. */
  private static VolumeCut volumeCut(
      SessionOccurrence target, BodyRegion region, AdjustmentRule rule) {
    return new VolumeCut(
        target,
        region,
        RuleSettings.founderDefaults().volumeCut(),
        new Prescription(List.of()),
        rule,
        "decided");
  }

  private static IntensityCut intensityCut(SessionOccurrence target) {
    return new IntensityCut(
        target,
        RuleSettings.founderDefaults().intensityCut(),
        new Prescription(List.of()),
        R3,
        "decided");
  }

  private static SessionExchange exchange(SessionOccurrence target, SessionOccurrence partner) {
    return new SessionExchange(target, partner, R1, "decided");
  }

  private static RuleSettings twoDayWindow() {
    return onlyLowerBodyClash().toBuilder().lookBackWindow(Duration.ofDays(2)).build();
  }

  /** The founder's defaults with only R1 active, to observe R1 alone. */
  private static RuleSettings onlyLowerBodyClash() {
    return RuleSettings.founderDefaults().toBuilder()
        .activeRules(Set.of(AdjustmentRule.R1_LOWER_BODY_CLASH))
        .build();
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
    return boxingLogged(THU_BOXING.id(), THURSDAY_DATE, type, effort);
  }

  private static LoggedSession boxingLogged(
      String boxingId, LocalDate date, SessionType type, int effort) {
    return new LoggedSession(
        date.atTime(9, 0), 60, Optional.of(type), OptionalInt.of(effort), Optional.of(boxingId));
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
    return lower(name, sets, 2);
  }

  private static PrescribedExercise lower(String name, int sets, int repsInReserve) {
    return new PrescribedExercise(
        name, BodyRegion.LOWER_BODY, sets, new Intensity.RepsInReserve(repsInReserve));
  }

  private static PrescribedExercise upper(String name, int sets) {
    return upper(name, sets, 2);
  }

  private static PrescribedExercise upper(String name, int sets, int repsInReserve) {
    return new PrescribedExercise(
        name, BodyRegion.UPPER_BODY, sets, new Intensity.RepsInReserve(repsInReserve));
  }
}
