package com.athleteengine.engine;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static java.time.DayOfWeek.WEDNESDAY;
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

  private static final LocalDate MONDAY_DATE = LocalDate.of(2026, 12, 7);
  private static final LocalDate WEDNESDAY_DATE = LocalDate.of(2026, 12, 9);

  /** When the Plan's first version applies from: long before any evaluated span. */
  private static final LocalDateTime LONG_AGO = LocalDate.of(2026, 1, 1).atStartOfDay();

  private final AdjustmentEngine engine = new AdjustmentEngine();

  @Test
  void removingTuesdayUpperFromWednesdayKeepsThisWeeksTuesdayOccurrenceAMissingLog() {
    Evaluation evaluation =
        engine.evaluate(
            history(FOUNDERS_WEEK, WEDNESDAY_DATE.atTime(12, 0), withoutSession(TUE_UPPER)),
            List.of(boxingLogged("tue-boxing", TUESDAY_DATE, SPARRING, 5)),
            List.of(),
            List.of(),
            twoDayWindow(),
            BOXING_FIRST,
            WEDNESDAY_DATE.atTime(18, 0));

    assertThat(evaluation.missingLogs())
        .containsExactly(
            new MissingLog(
                TUESDAY_DATE.atTime(17, 0),
                Optional.of(GYM),
                Set.of(MissingLog.Field.EFFORT),
                Optional.of(new SessionOccurrence(TUESDAY_DATE, TUE_UPPER))));
  }

  @Test
  void removingTuesdayUpperFromWednesdayKeepsLastWeeksTuesdayOccurrenceAMissingLog() {
    LocalDate lastTuesday = TUESDAY_DATE.minusWeeks(1);

    Evaluation evaluation =
        engine.evaluate(
            history(
                FOUNDERS_WEEK, lastTuesday.plusDays(1).atTime(12, 0), withoutSession(TUE_UPPER)),
            List.of(),
            List.of(),
            List.of(),
            onlyLowerBodyClash().toBuilder().lookBackWindow(Duration.ofDays(6)).build(),
            BOXING_FIRST,
            MONDAY_DATE.atTime(8, 0));

    assertThat(evaluation.missingLogs())
        .contains(
            new MissingLog(
                lastTuesday.atTime(17, 0),
                Optional.of(GYM),
                Set.of(MissingLog.Field.EFFORT),
                Optional.of(new SessionOccurrence(lastTuesday, TUE_UPPER))))
        .noneMatch(missing -> missing.sessionStart().equals(TUESDAY_DATE.atTime(17, 0)));
  }

  @Test
  void aRemovedSessionHasNoOccurrenceNextWeek() {
    SessionOccurrence nextTuesdayUpper =
        new SessionOccurrence(TUESDAY_DATE.plusWeeks(1), TUE_UPPER);
    VolumeCut cut = volumeCut(nextTuesdayUpper, BodyRegion.UPPER_BODY, R2);

    // Two accepted cuts of one rule on one occurrence would be invalid input if it existed.
    Evaluation evaluation =
        engine.evaluate(
            history(FOUNDERS_WEEK, WEDNESDAY_DATE.atTime(12, 0), withoutSession(TUE_UPPER)),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.accepted(cut), DecidedAdjustment.accepted(cut)),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.adjustments()).singleElement().isInstanceOf(SessionExchange.class);
  }

  @Test
  void aSessionMovedFromMondayToThursdayOnWednesdayOccursOnBothDaysThisWeek() {
    PlannedSession monday = gym("gym", MONDAY, UPPER, new Prescription(List.of()));
    PlannedSession thursday = gym("gym", THURSDAY, SPARRING, new Prescription(List.of()));

    Evaluation evaluation =
        engine.evaluate(
            history(
                new Plan(List.of(monday)),
                WEDNESDAY_DATE.atTime(12, 0),
                new Plan(List.of(thursday))),
            List.of(),
            List.of(),
            List.of(),
            fourDayWindow(),
            BOXING_FIRST,
            FRIDAY_DATE.atTime(8, 0));

    assertThat(evaluation.missingLogs())
        .extracting(MissingLog::sessionStart, MissingLog::discipline)
        .containsExactly(
            tuple(MONDAY_DATE.atTime(17, 0), Optional.of(GYM)),
            tuple(THURSDAY_DATE.atTime(17, 0), Optional.of(BOXING)));
  }

  @Test
  void aSessionMovedFromThursdayToTuesdayOnWednesdayDoesNotOccurThisWeek() {
    PlannedSession thursday = gym("gym", THURSDAY, UPPER, new Prescription(List.of()));
    PlannedSession tuesday = gym("gym", TUESDAY, UPPER, new Prescription(List.of()));

    Evaluation evaluation =
        engine.evaluate(
            history(
                new Plan(List.of(thursday)),
                WEDNESDAY_DATE.atTime(12, 0),
                new Plan(List.of(tuesday))),
            List.of(),
            List.of(),
            List.of(),
            fourDayWindow(),
            BOXING_FIRST,
            FRIDAY_DATE.atTime(8, 0));

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).isEmpty();
  }

  @Test
  void anOccurrenceStartingBeforeAnEditOnItsDayKeepsTheEarlierVersion() {
    Plan before = new Plan(List.of(gym("gym", WEDNESDAY, UPPER, new Prescription(List.of()))));
    Plan after = new Plan(List.of(gym("gym", WEDNESDAY, SPARRING, new Prescription(List.of()))));

    // Wednesday's occurrence starts at 17:00.
    assertThat(missingLogDisciplines(history(before, WEDNESDAY_DATE.atTime(17, 1), after)))
        .containsExactly(Optional.of(GYM));
    assertThat(missingLogDisciplines(history(before, WEDNESDAY_DATE.atTime(17, 0), after)))
        .containsExactly(Optional.of(BOXING));
  }

  @Test
  void aSessionWhoseTimeMovesLaterOnTheDayOfTheEditOccursOnlyAtItsEarlierTime() {
    Plan morning = new Plan(List.of(wednesdayUpperAt(LocalTime.of(9, 0))));
    Plan evening = new Plan(List.of(wednesdayUpperAt(LocalTime.of(18, 0))));

    Evaluation evaluation =
        engine.evaluate(
            history(morning, WEDNESDAY_DATE.atTime(12, 0), evening),
            List.of(),
            List.of(),
            List.of(),
            twoDayWindow(),
            BOXING_FIRST,
            THURSDAY_DATE.atTime(8, 0));

    assertThat(evaluation.missingLogs())
        .extracting(MissingLog::sessionStart)
        .containsExactly(WEDNESDAY_DATE.atTime(9, 0));
  }

  @Test
  void daysBeforeTheFirstVersionHaveNoOccurrencesAndNoMissingLogs() {
    Evaluation evaluation =
        engine.evaluate(
            new PlanHistory(List.of(new PlanVersion(WEDNESDAY_DATE.atTime(12, 0), FOUNDERS_WEEK))),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(),
            onlyLowerBodyClash().toBuilder().lookBackWindow(Duration.ofDays(6)).build(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).singleElement().isInstanceOf(SessionExchange.class);
  }

  @Test
  void removingTheFutureSideOfAnAcceptedExchangeLeavesThePastSideWithTheContentItTook() {
    // Exchanged on Monday; Thursday's Full Body was removed on Wednesday.
    assertThat(
            tuesdaySparringExchangedWithThursdayFullBodyThen(
                WEDNESDAY_DATE.atTime(12, 0),
                tuesdaySparringWeek().sessions().stream()
                    .filter(session -> !session.equals(THU_FULL_BODY))
                    .toList()))
        .containsExactly(Optional.of(GYM));
  }

  @Test
  void makingTheFutureSideOfAnAcceptedExchangeFixedLeavesThePastSideWithTheContentItTook() {
    FixedSession fixedFullBody =
        new FixedSession("thu-full-body", GYM, THURSDAY, LocalTime.of(17, 0), Duration.ofHours(1));

    assertThat(
            tuesdaySparringExchangedWithThursdayFullBodyThen(
                WEDNESDAY_DATE.atTime(12, 0),
                withSession(tuesdaySparringWeek(), fixedFullBody).sessions()))
        .containsExactly(Optional.of(GYM));
  }

  @Test
  void removingAPartnerBeforeBothSidesOfAnAcceptedExchangeStartGivesTheOtherItsOwnContentBack() {
    // Thursday's Full Body was removed on Monday, before Tuesday started: Tuesday stays Sparring.
    assertThat(
            tuesdaySparringExchangedWithThursdayFullBodyThen(
                MONDAY_DATE.atTime(12, 0),
                tuesdaySparringWeek().sessions().stream()
                    .filter(session -> !session.equals(THU_FULL_BODY))
                    .toList()))
        .containsExactly(Optional.of(BOXING));
  }

  @Test
  void removingThePastSideOfAnAcceptedExchangeGivesTheFutureSideItsOwnContentBack() {
    SessionOccurrence tuesdayUpper = new SessionOccurrence(TUESDAY_DATE, TUE_UPPER);

    // Exchanged on Monday; Tuesday's Upper, already done, was removed on Wednesday.
    Evaluation evaluation =
        engine.evaluate(
            history(FOUNDERS_WEEK, WEDNESDAY_DATE.atTime(12, 0), withoutSession(TUE_UPPER)),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(DecidedAdjustment.accepted(exchange(tuesdayUpper, THURSDAY_FULL_BODY))),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    // Thursday is a Full Body again, changed by no Adjustment, so R1 exchanges it with Saturday.
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            SessionExchange.class,
            exchange -> {
              assertThat(exchange.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(exchange.partner()).isEqualTo(SATURDAY_UPPER);
            });
  }

  /**
   * The disciplines of the Missing logs on Thursday morning, two days back, when Tuesday's Sparring
   * was exchanged with Thursday's Full Body on Monday and the Plan became {@code edited} at {@code
   * editedAt}: Tuesday's log, without Session type, has the discipline of its Effective content.
   */
  private List<Optional<Discipline>> tuesdaySparringExchangedWithThursdayFullBodyThen(
      LocalDateTime editedAt, List<PlannedSession> edited) {
    PrescribedSession tuesdaySparring = tuesdaySparring();
    LoggedSession tuesdayWithoutTypeOrEffort =
        new LoggedSession(
            TUESDAY_DATE.atTime(17, 0),
            75,
            Optional.empty(),
            OptionalInt.empty(),
            Optional.of(tuesdaySparring.id()));
    return engine
        .evaluate(
            history(tuesdaySparringWeek(), editedAt, new Plan(edited)),
            List.of(thursdayBoxingLogged(CONDITIONING, 8), tuesdayWithoutTypeOrEffort),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(
                    exchange(
                        new SessionOccurrence(TUESDAY_DATE, tuesdaySparring), THURSDAY_FULL_BODY))),
            twoDayWindow(),
            BOXING_FIRST,
            THURSDAY_DATE.atTime(10, 30))
        .missingLogs()
        .stream()
        .map(MissingLog::discipline)
        .toList();
  }

  /** The founder's week with Tuesday's Upper replaced by a prescribed Sparring Session. */
  private static Plan tuesdaySparringWeek() {
    return withSession(FOUNDERS_WEEK, tuesdaySparring());
  }

  private static PrescribedSession tuesdaySparring() {
    return gym("tue-upper", TUESDAY, SPARRING, new Prescription(List.of()));
  }

  @Test
  void editingTheFutureSideOfAnAcceptedExchangeLeavesThePastSidesContentUnchanged() {
    PrescribedSession thursdayNowSparring =
        gym("thu-full-body", THURSDAY, SPARRING, FULL_BODY_PRESCRIPTION);
    SessionOccurrence tuesdayUpper = new SessionOccurrence(TUESDAY_DATE, TUE_UPPER);
    LoggedSession tuesdayUpperWithoutTypeOrEffort =
        new LoggedSession(
            TUESDAY_DATE.atTime(17, 0),
            75,
            Optional.empty(),
            OptionalInt.empty(),
            Optional.of(TUE_UPPER.id()));

    // Accepted on Monday; Thursday's Session became Sparring on Wednesday.
    Evaluation evaluation =
        engine.evaluate(
            history(
                FOUNDERS_WEEK,
                WEDNESDAY_DATE.atTime(12, 0),
                withSession(FOUNDERS_WEEK, thursdayNowSparring)),
            List.of(thursdayBoxingLogged(CONDITIONING, 8), tuesdayUpperWithoutTypeOrEffort),
            List.of(),
            List.of(DecidedAdjustment.accepted(exchange(tuesdayUpper, THURSDAY_FULL_BODY))),
            twoDayWindow(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    // Tuesday took Thursday's Full Body as it was on Tuesday, so its log is a Gym Session.
    assertThat(evaluation.missingLogs())
        .containsExactly(
            new MissingLog(
                TUESDAY_DATE.atTime(17, 0),
                Optional.of(GYM),
                Set.of(MissingLog.Field.EFFORT),
                Optional.empty()));
  }

  @Test
  void acceptedCutsOnAnOccurrenceApplyOverThePrescriptionOfItsOwnVersion() {
    // The engine takes any instant; an edit at 18:00 leaves Thursday's 17:00 occurrence as it was.
    Evaluation evaluation =
        engine.evaluate(
            history(
                weekWithoutLaterUpperAndThursdayFullBody(THU_FULL_BODY),
                THURSDAY_DATE.atTime(18, 0),
                weekWithoutLaterUpperAndThursdayFullBody(thursdayFullBodyWithFiveSquatSets())),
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
                                lower("Back squat", 2, 4),
                                lower("Romanian deadlift", 2, 4),
                                upper("Bench press", 3, 4),
                                upper("Pull-up", 3, 4)))));
  }

  @Test
  void aLogOfASessionPlannedOnlyInAnEarlierVersionMatchesItsPastOccurrence() {
    LoggedSession tuesdayUpperLogged =
        new LoggedSession(
            TUESDAY_DATE.atTime(17, 0),
            75,
            Optional.empty(),
            OptionalInt.of(4),
            Optional.of(TUE_UPPER.id()));

    Evaluation evaluation =
        engine.evaluate(
            history(FOUNDERS_WEEK, WEDNESDAY_DATE.atTime(12, 0), withoutSession(TUE_UPPER)),
            List.of(thursdayBoxingLogged(CONDITIONING, 8), tuesdayUpperLogged),
            List.of(),
            List.of(),
            twoDayWindow(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).singleElement().isInstanceOf(SessionExchange.class);
  }

  /** The disciplines of the Missing logs on Thursday morning, two days back. */
  private List<Optional<Discipline>> missingLogDisciplines(PlanHistory history) {
    return engine
        .evaluate(
            history,
            List.of(),
            List.of(),
            List.of(),
            twoDayWindow(),
            BOXING_FIRST,
            THURSDAY_DATE.atTime(8, 0))
        .missingLogs()
        .stream()
        .map(MissingLog::discipline)
        .toList();
  }

  private static PrescribedSession wednesdayUpperAt(LocalTime time) {
    return new PrescribedSession(
        "gym", UPPER, WEDNESDAY, time, Duration.ofMinutes(60), new Prescription(List.of()));
  }

  @Test
  void mondayLowerDoesNotAffectWednesdayRegardlessOfWhenTuesdayIsEvaluated() {
    LoggedSession monday =
        new LoggedSession(
            TUESDAY_DATE.minusDays(1).atTime(18, 0),
            60,
            Optional.of(LOWER),
            OptionalInt.of(8),
            Optional.empty());
    PrescribedSession wednesday =
        new PrescribedSession(
            "wed-lower",
            LOWER,
            WEDNESDAY,
            LocalTime.of(16, 0),
            Duration.ofMinutes(60),
            SUN_LOWER.prescription());

    for (LocalDateTime now : List.of(TUESDAY_DATE.atTime(17, 0), TUESDAY_DATE.atTime(18, 1))) {
      Evaluation evaluation =
          evaluate(
              new Plan(List.of(wednesday)),
              List.of(monday),
              List.of(),
              List.of(),
              onlyLowerBodyClash(),
              GYM_FIRST,
              now);

      assertThat(evaluation.missingLogs()).isEmpty();
      assertThat(evaluation.adjustments()).isEmpty();
    }
  }

  @Test
  void aSessionExactlyOneWindowBeforeTheFirstTargetCountsOnlyForThatTarget() {
    LoggedSession wednesday =
        new LoggedSession(
            THURSDAY_DATE.minusDays(1).atTime(17, 0),
            60,
            Optional.of(LOWER),
            OptionalInt.of(7),
            Optional.empty());

    Evaluation evaluation =
        evaluate(
            new Plan(List.of(THU_FULL_BODY, THU_EVENING_LOWER)),
            List.of(wednesday),
            List.of(),
            List.of(),
            onlyLowerBodyClash(),
            GYM_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .extracting(Adjustment::target)
        .containsExactly(THURSDAY_FULL_BODY);
  }

  @Test
  void hardConditioningExchangesThursdayFullBodyWithSaturdayUpper() {
    Evaluation evaluation =
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
                Set.of(MissingLog.Field.EFFORT, MissingLog.Field.SESSION_TYPE),
                Optional.of(new SessionOccurrence(THURSDAY_DATE, THU_BOXING))));
  }

  @Test
  void missingThursdayLogNamesTheOccurrenceSoTheAthleteCanLogOrSkipIt() {
    Evaluation evaluation =
        evaluate(
            FOUNDERS_WEEK,
            List.of(),
            List.of(),
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs())
        .singleElement()
        .extracting(MissingLog::unlogged)
        .isEqualTo(Optional.of(new SessionOccurrence(THURSDAY_DATE, THU_BOXING)));
  }

  @Test
  void anIncompleteLogIsNoUnloggedOccurrence() {
    LoggedSession withoutEffort =
        new LoggedSession(
            THURSDAY_DATE.atTime(9, 0),
            60,
            Optional.of(CONDITIONING),
            OptionalInt.empty(),
            Optional.of(THU_BOXING.id()));

    Evaluation evaluation =
        evaluate(
            FOUNDERS_WEEK,
            List.of(withoutEffort),
            List.of(),
            List.of(),
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs())
        .singleElement()
        .extracting(MissingLog::unlogged)
        .isEqualTo(Optional.empty());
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
        evaluate(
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
                THURSDAY_DATE.atTime(9, 0),
                Optional.of(BOXING),
                Set.of(MissingLog.Field.EFFORT),
                Optional.empty()));
  }

  @Test
  void skippedTuesdayUpperInTheWindowIsNoMissingLogAndAdjustmentsStillCome() {
    Evaluation evaluation =
        evaluate(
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
        evaluate(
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
                TUESDAY_DATE.atTime(17, 0),
                Optional.of(GYM),
                Set.of(MissingLog.Field.EFFORT),
                Optional.of(new SessionOccurrence(TUESDAY_DATE, TUE_UPPER))));
  }

  @Test
  void skippedThursdayBoxingIsNoMissingLog() {
    Evaluation evaluation =
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
            FOUNDERS_WEEK,
            thursdayGymAndFridayConditioning(),
            List.of(),
            List.of(DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            morningToNextEveningWindow(),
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
        evaluate(
            week,
            thursdayGymAndFridayConditioning(),
            List.of(),
            List.of(DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER))),
            morningToNextEveningWindow(),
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
        evaluate(
            FOUNDERS_WEEK,
            thursdayGymAndFridayConditioning(),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(exchange(THURSDAY_FULL_BODY, SATURDAY_UPPER)),
                DecidedAdjustment.accepted(intensityCut(THURSDAY_FULL_BODY))),
            morningToNextEveningWindow(),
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
  void thursdayFullBodyWithAnAcceptedIntensityCutCanStillBeExchanged() {
    Evaluation evaluation =
        evaluate(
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
            SessionExchange.class,
            exchange -> {
              assertThat(exchange.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(exchange.partner()).isEqualTo(SATURDAY_UPPER);
            });
  }

  @Test
  void saturdayUpperWithAnAcceptedVolumeCutCanStillBeAnExchangePartner() {
    Evaluation evaluation =
        evaluate(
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
            SessionExchange.class,
            exchange -> {
              assertThat(exchange.target()).isEqualTo(THURSDAY_FULL_BODY);
              assertThat(exchange.partner()).isEqualTo(SATURDAY_UPPER);
            });
  }

  @Test
  void anAlreadyExchangedOccurrenceIsNoExchangePartnerEvenWhenNowLowerBodyLight() {
    SessionOccurrence sundayLower = new SessionOccurrence(SATURDAY_DATE.plusDays(1), SUN_LOWER);

    Evaluation evaluation =
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
            edited,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            decided,
            RuleSettings.founderDefaults(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);
    Evaluation onSaturday =
        evaluate(
            edited,
            thursdayGymAndFridayConditioning(),
            List.of(),
            decided,
            morningToNextEveningWindow(),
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
        evaluate(
            withSession(FOUNDERS_WEEK, movedToFriday),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(),
            List.of(
                DecidedAdjustment.accepted(
                    volumeCut(THURSDAY_FULL_BODY, BodyRegion.LOWER_BODY, R1))),
            morningToNextEveningWindow(),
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
        evaluate(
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
        evaluate(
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
        evaluate(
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
  void aSkippedSessionOfASessionNoVersionPlannedIsInvalidInput() {
    assertInvalidInput(List.of(new SkippedSession("wed-yoga", WEDNESDAY_DATE)));
  }

  @Test
  void aLogOnAnotherDayThanItsSessionTakesThatSessionsTypeAsThenPlanned() {
    LoggedSession saturdayUpperDoneOnWednesday =
        new LoggedSession(
            WEDNESDAY_DATE.atTime(17, 0),
            75,
            Optional.empty(),
            OptionalInt.of(3),
            Optional.of(SAT_UPPER.id()));

    Evaluation evaluation =
        evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8), saturdayUpperDoneOnWednesday),
            List.of(new SkippedSession(TUE_UPPER.id(), TUESDAY_DATE)),
            List.of(),
            twoDayWindow(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
  }

  @Test
  void aSkippedSessionOnAnotherDayThanItsPlannedSessionIsIgnored() {
    // Saturday's Upper stays the exchange partner: no Thursday occurrence of it was skipped.
    assertSkippedIgnored(new SkippedSession(SAT_UPPER.id(), THURSDAY_DATE));
  }

  @Test
  void aSkippedSessionOfARemovedSessionIsIgnored() {
    // Tuesday's Upper was removed on Monday, so Tuesday has no occurrence of it to skip.
    Evaluation evaluation =
        engine.evaluate(
            history(
                FOUNDERS_WEEK, TUESDAY_DATE.minusDays(1).atStartOfDay(), withoutSession(TUE_UPPER)),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(new SkippedSession(TUE_UPPER.id(), TUESDAY_DATE)),
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).singleElement().isInstanceOf(SessionExchange.class);
  }

  @Test
  void aSkippedSessionStillMarksItsOccurrenceAfterItsPrescriptionIsEdited() {
    PrescribedSession editedTuesday =
        gym("tue-upper", TUESDAY, UPPER_AESTHETIC, new Prescription(List.of(upper("Curl", 3))));

    // Skipped on Tuesday before the edit; the occurrence still exists, so it stays skipped.
    Evaluation evaluation =
        engine.evaluate(
            history(
                FOUNDERS_WEEK,
                TUESDAY_DATE.atTime(8, 0),
                withSession(FOUNDERS_WEEK, editedTuesday)),
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(new SkippedSession(TUE_UPPER.id(), TUESDAY_DATE)),
            List.of(),
            twoDayWindow(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments()).singleElement().isInstanceOf(SessionExchange.class);
  }

  private void assertSkippedIgnored(SkippedSession skip) {
    Evaluation evaluation =
        evaluate(
            FOUNDERS_WEEK,
            List.of(thursdayBoxingLogged(CONDITIONING, 8)),
            List.of(skip),
            List.of(),
            onlyLowerBodyClash(),
            BOXING_FIRST,
            AFTER_THURSDAY_BOXING);

    assertThat(evaluation.missingLogs()).isEmpty();
    assertThat(evaluation.adjustments())
        .singleElement()
        .isInstanceOfSatisfying(
            SessionExchange.class,
            exchange -> assertThat(exchange.partner()).isEqualTo(SATURDAY_UPPER));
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
        evaluate(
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
            evaluate(
                FOUNDERS_WEEK,
                List.of(thursdayBoxingLogged(CONDITIONING, 8)),
                skipped,
                decided,
                RuleSettings.founderDefaults(),
                BOXING_FIRST,
                AFTER_THURSDAY_BOXING));
  }

  /** Evaluates a Plan with a single version applying from before the evaluated span. */
  private Evaluation evaluate(
      Plan plan,
      List<LoggedSession> sessions,
      List<SkippedSession> skipped,
      List<DecidedAdjustment> decided,
      RuleSettings settings,
      DisciplinePriority priority,
      LocalDateTime now) {
    return engine.evaluate(
        new PlanHistory(List.of(new PlanVersion(LONG_AGO, plan))),
        sessions,
        skipped,
        decided,
        settings,
        priority,
        now);
  }

  /** {@code first} from long ago, then {@code edited} from {@code editedAt}. */
  private static PlanHistory history(Plan first, LocalDateTime editedAt, Plan edited) {
    return new PlanHistory(
        List.of(new PlanVersion(LONG_AGO, first), new PlanVersion(editedAt, edited)));
  }

  /** The founder's week without {@code removed}. */
  private static Plan withoutSession(PlannedSession removed) {
    return new Plan(
        FOUNDERS_WEEK.sessions().stream().filter(session -> !session.equals(removed)).toList());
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

  /** From boxing at 09:00 to the next day's gym Session at 17:00. */
  private static RuleSettings morningToNextEveningWindow() {
    return onlyLowerBodyClash().toBuilder().lookBackWindow(Duration.ofHours(32)).build();
  }

  private static List<LoggedSession> thursdayGymAndFridayConditioning() {
    LoggedSession thursdayGym =
        new LoggedSession(
            THURSDAY_DATE.atTime(17, 0),
            75,
            Optional.empty(),
            OptionalInt.of(5),
            Optional.of(THU_FULL_BODY.id()));
    return List.of(thursdayGym, boxingLogged("fri-boxing", FRIDAY_DATE, CONDITIONING, 8));
  }

  private static RuleSettings fourDayWindow() {
    return onlyLowerBodyClash().toBuilder().lookBackWindow(Duration.ofDays(4)).build();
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
