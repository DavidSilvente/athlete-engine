package com.athleteengine.engine;

import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;

import com.athleteengine.engine.DemandProfile.Axis;
import com.athleteengine.engine.DemandProfile.Level;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.OccurrenceConflictException.Existing;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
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

  private static final SessionType LOWER =
      new SessionType(GYM, "Lower", new DemandProfile(Level.MEDIUM, Level.HIGH, Level.LOW));
  private static final PrescribedSession SUN_LOWER =
      gym("sun-lower", SUNDAY, LOWER, BodyRegion.LOWER_BODY);
  private static final LocalDate SUNDAY_DATE = LocalDate.of(2026, 12, 20);
  private static final LocalDateTime AFTER_SUNDAY_MATCH = SUNDAY_DATE.atTime(11, 30);

  private static final SessionType FOOTBALL_MATCH =
      new SessionType(
          new Discipline("Football"),
          "Match",
          new DemandProfile(Level.MEDIUM, Level.HIGH, Level.LOW));
  private static final UnplannedSessionLog SUNDAY_MORNING_MATCH_AT_8 =
      new UnplannedSessionLog(SUNDAY_DATE.atTime(9, 0), 90, FOOTBALL_MATCH, 8);

  private final FoundersAthlete athletes = new FoundersAthlete();
  private final InMemoryOccurrences occurrences = new InMemoryOccurrences();
  private final InMemoryAdjustments adjustments = new InMemoryAdjustments();
  private final Logbook logbook =
      logbookFor(new Plan(List.of(TUE_UPPER, THU_BOXING, THU_FULL_BODY, SAT_UPPER)));

  /** A Logbook over the same Athlete, logs, skips and decisions, following {@code plan}. */
  private Logbook logbookFor(Plan plan) {
    return new Logbook(
        athletes,
        new FoundersPlan(plan),
        occurrences.logs(),
        occurrences.skips(),
        adjustments,
        new AdjustmentEngine());
  }

  @Test
  void anUnplannedSundayMorningMatchCutsTheLowerBodySetsOfThatEveningsLower() {
    Logbook withSundayLower =
        logbookFor(new Plan(List.of(TUE_UPPER, THU_BOXING, THU_FULL_BODY, SAT_UPPER, SUN_LOWER)));
    withSundayLower.skip(ATHLETE, new OccurrenceKey(SAT_UPPER.id(), SATURDAY_DATE));

    withSundayLower.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);

    Evaluation week = withSundayLower.evaluate(ATHLETE, AFTER_SUNDAY_MATCH);
    assertThat(week.missingLogs()).isEmpty();
    assertThat(week.adjustments())
        .singleElement()
        .satisfies(adjustment -> {
          assertThat(adjustment.rule()).isEqualTo(AdjustmentRule.R1_LOWER_BODY_CLASH);
          assertThat(adjustment.lever()).isEqualTo(Lever.CUT_VOLUME);
          assertThat(adjustment.occurrences())
              .containsExactly(new SessionOccurrence(SUNDAY_DATE, SUN_LOWER));
          assertThat(adjustment.reason())
              .startsWith("Football · Match at effort 8 on Sun 09:00 loaded the lower body");
        });
  }

  @Test
  void loggingAnUnplannedSessionOfANewSessionTypeDefinesIt() {
    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);

    assertThat(logbook.sessionTypes(ATHLETE)).contains(FOOTBALL_MATCH);
  }

  @Test
  void anUnplannedSessionTypedAsAnExistingSessionTypeInAnotherCaseIsLoggedWithTheExistingOne() {
    SessionType conditioningInLowerCase =
        new SessionType(new Discipline("boxing"), "conditioning", CONDITIONING.demandProfile());

    logbook.logUnplanned(
        ATHLETE,
        new UnplannedSessionLog(SUNDAY_DATE.atTime(9, 0), 60, conditioningInLowerCase, 6),
        AFTER_SUNDAY_MATCH);

    assertThat(occurrences.logs)
        .singleElement()
        .satisfies(logged -> assertThat(logged.type()).contains(CONDITIONING));
    assertThat(logbook.sessionTypes(ATHLETE)).doesNotContain(conditioningInLowerCase);
  }

  @Test
  void loggingTheSameUnplannedSessionAgainStoresItOnce() {
    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);

    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);

    assertThat(
            logbook.unplannedSessionsBetween(
                ATHLETE, SUNDAY_DATE.atStartOfDay(), SUNDAY_DATE.plusDays(1).atStartOfDay()))
        .singleElement()
        .satisfies(logged -> assertThat(logged.sessionLoad()).hasValue(720));
  }

  @Test
  void anotherUnplannedSessionStartingTheSameMinuteIsRefusedAndDefinesNothing() {
    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);
    SessionType padel =
        new SessionType(
            new Discipline("Padel"),
            "Match",
            new DemandProfile(Level.MEDIUM, Level.MEDIUM, Level.LOW));

    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logbook.logUnplanned(
                ATHLETE,
                new UnplannedSessionLog(SUNDAY_DATE.atTime(9, 0, 30), 90, padel, 8),
                AFTER_SUNDAY_MATCH))
        .withMessage("An Unplanned session starting at Sun 20 Dec 09:00 is already logged");
    assertThat(occurrences.logs).containsExactly(loggedMatchAt8());
    assertThat(logbook.sessionTypes(ATHLETE)).doesNotContain(padel);
  }

  @Test
  void anUnplannedSessionStartingTheSameMinuteWithOtherMinutesOrEffortIsRefused() {
    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);
    LocalDateTime nine = SUNDAY_DATE.atTime(9, 0);

    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logbook.logUnplanned(
                ATHLETE, new UnplannedSessionLog(nine, 60, FOOTBALL_MATCH, 8), AFTER_SUNDAY_MATCH));
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logbook.logUnplanned(
                ATHLETE, new UnplannedSessionLog(nine, 90, FOOTBALL_MATCH, 7), AFTER_SUNDAY_MATCH));
    assertThat(occurrences.logs).containsExactly(loggedMatchAt8());
  }

  @Test
  void theSameUnplannedSessionWithItsSessionTypeInAnotherCaseIsTheSameSubmission() {
    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);
    SessionType matchInLowerCase =
        new SessionType(new Discipline("football"), "match", FOOTBALL_MATCH.demandProfile());

    logbook.logUnplanned(
        ATHLETE,
        new UnplannedSessionLog(SUNDAY_DATE.atTime(9, 0), 90, matchInLowerCase, 8),
        AFTER_SUNDAY_MATCH);

    assertThat(occurrences.logs).containsExactly(loggedMatchAt8());
  }

  @Test
  void theSameUnplannedSessionLandingWhileItIsBeingLoggedIsStoredOnce() {
    occurrences.beforeNextWrite(
        () -> logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH));

    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);

    assertThat(occurrences.logs).containsExactly(loggedMatchAt8());
  }

  @Test
  void anotherUnplannedSessionLandingWhileOneIsBeingLoggedAtTheSameStartRefusesIt() {
    occurrences.beforeNextWrite(
        () -> logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH));

    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logbook.logUnplanned(
                ATHLETE,
                new UnplannedSessionLog(SUNDAY_DATE.atTime(9, 0), 60, CONDITIONING, 6),
                AFTER_SUNDAY_MATCH))
        .withMessage("An Unplanned session starting at Sun 20 Dec 09:00 is already logged");
    assertThat(occurrences.logs).containsExactly(loggedMatchAt8());
  }

  @Test
  void correctingAnUnplannedSessionReplacesAllOfIt() {
    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);
    LocalDateTime eight = SUNDAY_DATE.atTime(8, 0);

    LoggedSession corrected =
        logbook.correctUnplanned(
            ATHLETE,
            SUNDAY_DATE.atTime(9, 0),
            new UnplannedSessionLog(eight, 45, CONDITIONING, 5),
            AFTER_SUNDAY_MATCH);

    assertThat(corrected)
        .isEqualTo(
            new LoggedSession(
                eight, 45, Optional.of(CONDITIONING), OptionalInt.of(5), Optional.empty()));
    assertThat(occurrences.logs).containsExactly(corrected);
  }

  @Test
  void removingAnUnplannedSessionAnswersWhatItWasWhenDeleted() {
    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);
    LocalDateTime nine = SUNDAY_DATE.atTime(9, 0);
    LoggedSession corrected =
        new LoggedSession(nine, 45, Optional.of(CONDITIONING), OptionalInt.of(5), Optional.empty());
    occurrences.beforeNextWrite(() ->
        logbook.correctUnplanned(
            ATHLETE, nine, new UnplannedSessionLog(nine, 45, CONDITIONING, 5), AFTER_SUNDAY_MATCH));

    assertThat(logbook.removeUnplanned(ATHLETE, nine)).isEqualTo(corrected);
    assertThat(occurrences.logs).isEmpty();
  }

  @Test
  void correctingAnUnplannedSessionThatIsNotLoggedIsRefusedAndDefinesNothing() {
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() ->
            logbook.correctUnplanned(
                ATHLETE, SUNDAY_DATE.atTime(9, 0), SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH))
        .withMessage("No Unplanned session starts at Sun 20 Dec 09:00");
    assertThat(occurrences.logs).isEmpty();
    assertThat(logbook.sessionTypes(ATHLETE)).doesNotContain(FOOTBALL_MATCH);
  }

  @Test
  void anUnplannedSessionCannotBeMovedOntoAnotherOneNorIntoTheFuture() {
    logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH);
    LocalDateTime seven = SUNDAY_DATE.atTime(7, 0);
    logUnplanned(seven, CONDITIONING, 30, 4);

    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logbook.correctUnplanned(ATHLETE, seven, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH))
        .withMessage("An Unplanned session starting at Sun 20 Dec 09:00 is already logged");
    assertThatIllegalStateException()
        .isThrownBy(() ->
            logbook.correctUnplanned(
                ATHLETE,
                seven,
                new UnplannedSessionLog(SUNDAY_DATE.atTime(20, 0), 30, CONDITIONING, 4),
                AFTER_SUNDAY_MATCH))
        .withMessage("Boxing · Conditioning on 2026-12-20 at 20:00 has not started yet");
    assertThat(occurrences.logs).hasSize(2).contains(loggedMatchAt8());
  }

  @Test
  void anUnplannedSessionLandingWhereOneIsBeingMovedRefusesTheMove() {
    LocalDateTime seven = SUNDAY_DATE.atTime(7, 0);
    logUnplanned(seven, CONDITIONING, 30, 4);
    occurrences.beforeNextWrite(
        () -> logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, AFTER_SUNDAY_MATCH));

    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logbook.correctUnplanned(
                ATHLETE,
                seven,
                new UnplannedSessionLog(SUNDAY_DATE.atTime(9, 0), 30, CONDITIONING, 4),
                AFTER_SUNDAY_MATCH))
        .withMessage("An Unplanned session starting at Sun 20 Dec 09:00 is already logged");
    assertThat(occurrences.logs).hasSize(2).contains(loggedMatchAt8());
  }

  @Test
  void removingAnUnplannedSessionLeavesThePlannedOneOfThatStart() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    LocalDateTime nine = THURSDAY_DATE.atTime(9, 0);
    logUnplanned(nine, FOOTBALL_MATCH, 45, 5);

    logbook.removeUnplanned(ATHLETE, nine);

    assertThat(occurrences.logs)
        .extracting(LoggedSession::occurrenceKey)
        .containsExactly(Optional.of(THURSDAY_BOXING));
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> logbook.removeUnplanned(ATHLETE, nine))
        .withMessage("No Unplanned session starts at Thu 17 Dec 09:00");
  }

  @Test
  void anUnplannedSessionMayStartWhenALoggedPlannedOccurrenceStarted() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    logbook.logUnplanned(
        ATHLETE,
        new UnplannedSessionLog(THURSDAY_DATE.atTime(9, 0), 45, FOOTBALL_MATCH, 5),
        AFTER_THURSDAY_BOXING);

    assertThat(occurrences.logs).hasSize(2);
  }

  @Test
  void anUnplannedSessionCannotBeLoggedBeforeItStarts() {
    LocalDateTime beforeTheMatch = SUNDAY_DATE.atTime(8, 0);

    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.logUnplanned(ATHLETE, SUNDAY_MORNING_MATCH_AT_8, beforeTheMatch))
        .withMessage("Football · Match on 2026-12-20 at 09:00 has not started yet");
    assertThat(logbook.sessionTypes(ATHLETE)).doesNotContain(FOOTBALL_MATCH);
    assertThat(occurrences.logs).isEmpty();
  }

  @Test
  void anUnplannedSessionWithAnEffortOffTheScaleIsRefusedAndDefinesNothing() {
    UnplannedSessionLog atEleven =
        new UnplannedSessionLog(SUNDAY_DATE.atTime(9, 0), 90, FOOTBALL_MATCH, 11);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> logbook.logUnplanned(ATHLETE, atEleven, AFTER_SUNDAY_MATCH))
        .withMessage("effort must be on the CR-10 scale: 11");
    assertThat(logbook.sessionTypes(ATHLETE)).doesNotContain(FOOTBALL_MATCH);
  }

  @Test
  void anUnplannedSessionTypedAsAnExistingSessionTypeWithAnotherDemandProfileIsRefused() {
    SessionType lighterConditioning =
        new SessionType(BOXING, "Conditioning", new DemandProfile(Level.LOW, Level.LOW, Level.LOW));

    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            logbook.logUnplanned(
                ATHLETE,
                new UnplannedSessionLog(SUNDAY_DATE.atTime(9, 0), 60, lighterConditioning, 6),
                AFTER_SUNDAY_MATCH));
    assertThat(occurrences.logs).isEmpty();
  }

  @Test
  void loggingThursdayConditioningAtEightProposesTheExchangeAndTheIntensityCut() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    Evaluation week = logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING);

    assertThat(week.missingLogs()).isEmpty();
    assertThat(week.adjustments())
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
  void acceptingTheIntensityCutEasesThursdayFullBodyAndTheEngineProposesItNoMore() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    logbook.accept(ATHLETE, proposed(Lever.CUT_INTENSITY).key(), AFTER_THURSDAY_BOXING);

    Evaluation week = logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING);
    assertThat(week.effectiveContent(THURSDAY_FULL_BODY))
        .map(SessionContent::prescription)
        .contains(
            new Prescription(
                List.of(
                    new PrescribedExercise(
                        "Exercise", BodyRegion.LOWER_BODY, 4, new RepsInReserve(4)))));
    assertThat(week.adjustments())
        .extracting(Adjustment::lever)
        .doesNotContain(Lever.CUT_INTENSITY);
  }

  @Test
  void aRejectedExchangeIsNeverProposedAgainAndItsRuleFallsBackToCuttingVolume() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    logbook.reject(
        ATHLETE,
        proposed(Lever.EXCHANGE).key(),
        Optional.of("I want to squat today"),
        AFTER_THURSDAY_BOXING);

    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).adjustments())
        .extracting(Adjustment::lever)
        .containsExactly(Lever.CUT_VOLUME, Lever.CUT_INTENSITY);
  }

  @Test
  void aProposalIsDecidedByItsRuleLeverAndOccurrencesWithoutStoringItFirst() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    logbook.accept(
        ATHLETE,
        new AdjustmentKey(
            AdjustmentRule.R3_SYSTEMIC, Lever.CUT_INTENSITY, List.of(THURSDAY_FULL_BODY)),
        AFTER_THURSDAY_BOXING);

    assertThat(adjustments.decided)
        .extracting(decision -> decision.adjustment().lever(), DecidedAdjustment::status)
        .containsExactly(tuple(Lever.CUT_INTENSITY, DecidedAdjustment.Status.ACCEPTED));
  }

  @Test
  void evaluatingStoresNothing() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).adjustments()).isNotEmpty();
    assertThat(adjustments.decided).isEmpty();
  }

  @Test
  void aProposalTheEngineNoLongerMakesCannotBeDecided() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    AdjustmentKey cut = proposed(Lever.CUT_INTENSITY).key();
    logbook.skip(ATHLETE, THURSDAY_FULL_BODY);

    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.accept(ATHLETE, cut, AFTER_THURSDAY_BOXING))
        .withMessage("This Adjustment is no longer proposed");
    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.reject(ATHLETE, cut, Optional.empty(), AFTER_THURSDAY_BOXING));
    assertThat(adjustments.decided).isEmpty();
  }

  @Test
  void anAdjustmentTheEngineNeverProposedCannotBeDecided() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    AdjustmentKey neverProposed =
        new AdjustmentKey(
            AdjustmentRule.R2_UPPER_BODY_CLASH, Lever.CUT_VOLUME, List.of(THURSDAY_FULL_BODY));

    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.accept(ATHLETE, neverProposed, AFTER_THURSDAY_BOXING))
        .withMessage("This Adjustment is no longer proposed");
  }

  @Test
  void aDecidedAdjustmentCannotBeDecidedAgain() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    AdjustmentKey cut = proposed(Lever.CUT_INTENSITY).key();
    logbook.accept(ATHLETE, cut, AFTER_THURSDAY_BOXING);

    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.reject(ATHLETE, cut, Optional.empty(), AFTER_THURSDAY_BOXING));
    assertThat(adjustments.decided).hasSize(1);
  }

  @Test
  void aDecisionTheRepositoryRefusesIsNotMade() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    Adjustment cut = proposed(Lever.CUT_INTENSITY);
    adjustments.decided.add(DecidedAdjustment.accepted(cut));

    // The engine still proposes it, as it does not see decisions made after it evaluated; the
    // repository has the last word.
    adjustments.hideDecisions = true;
    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.accept(ATHLETE, cut.key(), AFTER_THURSDAY_BOXING))
        .withMessage("This Adjustment is no longer proposed");
  }

  @Test
  void eachWeekCountsTheDecidedAdjustmentsAndTheOccurrencesPlannedAndCompletedSoFar() {
    logbook.skip(ATHLETE, new OccurrenceKey(TUE_UPPER.id(), THURSDAY_DATE.minusDays(2)));
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    logbook.reject(
        ATHLETE, proposed(Lever.EXCHANGE).key(), Optional.empty(), AFTER_THURSDAY_BOXING);
    logbook.accept(ATHLETE, proposed(Lever.CUT_INTENSITY).key(), AFTER_THURSDAY_BOXING);

    // This week so far: Tuesday's skipped Upper and Thursday's logged boxing; Thursday's Full Body
    // has not started. Last week: all four planned, none logged.
    assertThat(logbook.weeklyStats(ATHLETE, AFTER_THURSDAY_BOXING))
        .extracting(
            WeekStats::monday,
            WeekStats::planned,
            WeekStats::completed,
            WeekStats::accepted,
            WeekStats::rejected)
        .startsWith(
            tuple(LocalDate.of(2026, 12, 14), 2, 1, 1, 1),
            tuple(LocalDate.of(2026, 12, 7), 4, 0, 0, 0));
  }

  @Test
  void adherenceAndAcceptanceRateAreEmptyWithNothingToCount() {
    WeekTraining nothing = new WeekTraining(List.of(), new TreeMap<>(), List.of());
    WeekStats week = new WeekStats(LocalDate.of(2026, 12, 14), 0, 0, 0, 0, nothing);

    assertThat(week.adherence()).isEmpty();
    assertThat(week.acceptanceRate()).isEmpty();
    assertThat(new WeekStats(LocalDate.of(2026, 12, 14), 4, 3, 1, 2, nothing).adherence())
        .hasValue(0.75);
  }

  @Test
  void aSessionIsHardFromTheAthletesHardEffortThresholdOn() {
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 60, 7);
    logUnplanned(THURSDAY_DATE.atTime(12, 0), FOOTBALL_MATCH, 60, 6);

    WeekTraining week = trainingThisWeek();

    assertThat(week.hardEffort(Axis.LOWER_BODY, SUNDAY)).hasValue(7);
    assertThat(week.hardEffort(Axis.LOWER_BODY, THURSDAY)).isEmpty();
    assertThat(week.hardSessions(Axis.LOWER_BODY)).isEqualTo(1);
  }

  @Test
  void theWeekListsItsLoggedSessionsFromTheFirstToTheLast() {
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 90, 6);
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    logbook.skip(ATHLETE, THURSDAY_FULL_BODY);

    WeekTraining week = trainingThisWeek();

    assertThat(week.minutes()).isEqualTo(150);
    assertThat(week.sessions())
        .containsExactly(
            new WeekTraining.Done(
                THURSDAY_DATE.atTime(9, 0),
                60,
                CONDITIONING.displayName(),
                8,
                Optional.of(THURSDAY_BOXING),
                Map.of(
                    Axis.SYSTEMIC,
                    WeekTraining.Level.HARD,
                    Axis.LOWER_BODY,
                    WeekTraining.Level.HARD,
                    Axis.UPPER_BODY_IMPACT,
                    WeekTraining.Level.MODERATE)),
            new WeekTraining.Done(
                SUNDAY_DATE.atTime(8, 0),
                90,
                FOOTBALL_MATCH.displayName(),
                6,
                Optional.empty(),
                Map.of(Axis.LOWER_BODY, WeekTraining.Level.MODERATE)));
  }

  @Test
  void theTrainingSinceADayLeavesOutWhatStartedBeforeItOrHasNotStarted() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 90, 6);

    assertThat(logbook.trainingSince(ATHLETE, THURSDAY_DATE, AFTER_SUNDAY_MATCH).sessions())
        .hasSize(2);
    assertThat(
            logbook
                .trainingSince(ATHLETE, THURSDAY_DATE.plusDays(1), AFTER_SUNDAY_MATCH)
                .sessions())
        .extracting(WeekTraining.Done::title)
        .containsExactly(FOOTBALL_MATCH.displayName());
    assertThat(logbook.trainingSince(ATHLETE, THURSDAY_DATE, AFTER_THURSDAY_BOXING).sessions())
        .extracting(WeekTraining.Done::title)
        .containsExactly(CONDITIONING.displayName());
  }

  @Test
  void theHardThresholdIsTheOneInTheAthletesRuleSettings() {
    athletes.ruleSettings =
        RuleSettings.founderDefaults().toBuilder().hardEffortThreshold(5).build();
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 60, 5);

    assertThat(trainingThisWeek().hardSessions(Axis.LOWER_BODY)).isEqualTo(1);
  }

  @Test
  void aSessionHitsOnlyTheAxesItsSessionTypeIsHighOn() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    WeekTraining week = trainingThisWeek();

    assertThat(week.hardEffort(Axis.SYSTEMIC, THURSDAY)).hasValue(8);
    assertThat(week.hardEffort(Axis.LOWER_BODY, THURSDAY)).hasValue(8);
    assertThat(week.hardEffort(Axis.UPPER_BODY_IMPACT, THURSDAY)).isEmpty();
    assertThat(week.hardSessions(Axis.UPPER_BODY_IMPACT)).isZero();
  }

  @Test
  void severalHardSessionsOnOneDayKeepTheHighestEffortAndAllCount() {
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 60, 9);
    logUnplanned(SUNDAY_DATE.atTime(10, 0), FOOTBALL_MATCH, 30, 7);

    WeekTraining week = trainingThisWeek();

    assertThat(week.hardEffort(Axis.LOWER_BODY, SUNDAY)).hasValue(9);
    assertThat(week.hardSessions(Axis.LOWER_BODY)).isEqualTo(2);
  }

  @Test
  void aHighAxisBelowTheHardThresholdIsAModerateLoad() {
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 60, 6);

    WeekTraining week = trainingThisWeek();

    assertThat(week.strongest(Axis.LOWER_BODY, SUNDAY))
        .hasValue(new WeekTraining.Hit(Axis.LOWER_BODY, SUNDAY, 6, WeekTraining.Level.MODERATE));
    assertThat(week.moderateSessions(Axis.LOWER_BODY)).isEqualTo(1);
    assertThat(week.hardSessions(Axis.LOWER_BODY)).isZero();
  }

  @Test
  void aMediumAxisIsAModerateLoadFromTheHardThresholdOn() {
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 60, 7);
    logUnplanned(THURSDAY_DATE.atTime(12, 0), FOOTBALL_MATCH, 60, 6);

    WeekTraining week = trainingThisWeek();

    assertThat(week.strongest(Axis.SYSTEMIC, SUNDAY))
        .hasValue(new WeekTraining.Hit(Axis.SYSTEMIC, SUNDAY, 7, WeekTraining.Level.MODERATE));
    assertThat(week.strongest(Axis.SYSTEMIC, THURSDAY)).isEmpty();
    assertThat(week.moderateSessions(Axis.SYSTEMIC)).isEqualTo(1);
    assertThat(week.hardSessions(Axis.SYSTEMIC)).isZero();
  }

  @Test
  void aLowAxisIsNeverLoaded() {
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 60, 10);

    WeekTraining week = trainingThisWeek();

    assertThat(week.strongest(Axis.UPPER_BODY_IMPACT, SUNDAY)).isEmpty();
    assertThat(week.moderateSessions(Axis.UPPER_BODY_IMPACT)).isZero();
    assertThat(week.hardSessions(Axis.UPPER_BODY_IMPACT)).isZero();
  }

  @Test
  void hardBeatsModerateOnADayAndBothCount() {
    // Systemic: the match is Medium (moderate, effort 10), conditioning High (hard, effort 8).
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 60, 10);
    logUnplanned(SUNDAY_DATE.atTime(10, 0), CONDITIONING, 10, 8);

    WeekTraining week = trainingThisWeek();

    assertThat(week.strongest(Axis.SYSTEMIC, SUNDAY))
        .hasValue(new WeekTraining.Hit(Axis.SYSTEMIC, SUNDAY, 8, WeekTraining.Level.HARD));
    assertThat(week.hardSessions(Axis.SYSTEMIC)).isEqualTo(1);
    assertThat(week.moderateSessions(Axis.SYSTEMIC)).isEqualTo(1);
  }

  @Test
  void severalModerateSessionsOnOneDayKeepTheHighestEffortAndAllCount() {
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 60, 4);
    logUnplanned(SUNDAY_DATE.atTime(10, 0), FOOTBALL_MATCH, 30, 6);

    WeekTraining week = trainingThisWeek();

    assertThat(week.strongest(Axis.LOWER_BODY, SUNDAY))
        .hasValue(new WeekTraining.Hit(Axis.LOWER_BODY, SUNDAY, 6, WeekTraining.Level.MODERATE));
    assertThat(week.moderateSessions(Axis.LOWER_BODY)).isEqualTo(2);
    assertThat(week.hardEffort(Axis.LOWER_BODY, SUNDAY)).isEmpty();
  }

  @Test
  void theWeeksLoadSumsEffortTimesMinutesOfPlannedAndUnplannedSessionsPerDiscipline() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    logbook.log(
        ATHLETE,
        THURSDAY_FULL_BODY,
        new SessionLog(5, 75, Optional.empty()),
        THURSDAY_DATE.atTime(18, 30));
    logUnplanned(SUNDAY_DATE.atTime(8, 0), FOOTBALL_MATCH, 90, 6);
    logUnplanned(SUNDAY_DATE.atTime(10, 0), CONDITIONING, 10, 3);

    WeekTraining week = trainingThisWeek();

    assertThat(week.load()).isEqualTo(480 + 375 + 540 + 30);
    assertThat(week.loadByDiscipline())
        .containsExactly(entry("Boxing", 510), entry("Football", 540), entry("Gym", 375));
  }

  @Test
  void eachSessionAddsToTheWeekItStartedIn() {
    logUnplanned(SUNDAY_DATE.minusWeeks(1).atTime(23, 0), FOOTBALL_MATCH, 60, 8);

    List<WeekStats> weeks = logbook.weeklyStats(ATHLETE, AFTER_SUNDAY_MATCH);

    assertThat(weeks.get(0).training().load()).isZero();
    assertThat(weeks.get(1).training().load()).isEqualTo(480);
    assertThat(weeks.get(1).training().hardSessions(Axis.LOWER_BODY)).isEqualTo(1);
  }

  @Test
  void aLogWithoutASessionTypeCountsAsTheOneItsOccurrenceTookInAnExchange() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    logbook.accept(ATHLETE, proposed(Lever.EXCHANGE).key(), AFTER_THURSDAY_BOXING);
    logbook.log(
        ATHLETE,
        THURSDAY_FULL_BODY,
        new SessionLog(9, 75, Optional.empty()),
        THURSDAY_DATE.atTime(18, 30));

    WeekTraining week = trainingThisWeek();

    // Thursday's Full Body took Saturday's Upper: it hit the upper body, not the lower.
    assertThat(week.hardEffort(Axis.UPPER_BODY_IMPACT, THURSDAY)).hasValue(9);
    assertThat(week.hardEffort(Axis.LOWER_BODY, THURSDAY)).hasValue(8);
    assertThat(week.hardSessions(Axis.LOWER_BODY)).isEqualTo(1);
  }

  @Test
  void aWeekWithOnlyASkippedSessionHasNoHardSessionsAndNoLoad() {
    logbook.skip(ATHLETE, THURSDAY_BOXING);

    WeekTraining week = trainingThisWeek();

    for (Axis axis : Axis.values()) {
      assertThat(week.hardSessions(axis)).isZero();
      for (DayOfWeek day : DayOfWeek.values()) {
        assertThat(week.hardEffort(axis, day)).isEmpty();
      }
    }
    assertThat(week.load()).isZero();
    assertThat(week.loadByDiscipline()).isEmpty();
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
  void correctingALogReplacesWhatWasLoggedAndKeepsItsStart() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    logbook.correct(ATHLETE, THURSDAY_BOXING, new SessionLog(3, 45, Optional.of(CONDITIONING)));

    assertThat(logbook.loggedSession(ATHLETE, THURSDAY_BOXING))
        .contains(
            new LoggedSession(
                THURSDAY_DATE.atTime(9, 0),
                45,
                Optional.of(CONDITIONING),
                OptionalInt.of(3),
                Optional.of(THU_BOXING.id())));
    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).adjustments()).isEmpty();
  }

  @Test
  void onlyALoggedOccurrenceCanBeCorrected() {
    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.correct(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8))
        .withMessage("thu-boxing on 2026-12-17 is not logged, so it cannot be corrected");

    logbook.skip(ATHLETE, THURSDAY_BOXING);
    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.correct(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8));
    assertThat(logbook.isSkipped(ATHLETE, THURSDAY_BOXING)).isTrue();
  }

  @Test
  void aCorrectionFollowsTheRulesOfALog() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    for (SessionLog invalid :
        List.of(
            new SessionLog(5, 60, Optional.empty()),
            new SessionLog(5, 60, Optional.of(UPPER)),
            new SessionLog(11, 60, Optional.of(CONDITIONING)),
            new SessionLog(5, 0, Optional.of(CONDITIONING)))) {
      assertThatIllegalArgumentException()
          .isThrownBy(() -> logbook.correct(ATHLETE, THURSDAY_BOXING, invalid));
    }
    assertThat(logbook.loggedSession(ATHLETE, THURSDAY_BOXING))
        .map(LoggedSession::effort)
        .contains(OptionalInt.of(8));
  }

  @Test
  void aLogThatBecomesNotDoneWhileItIsBeingCorrectedRefusesTheCorrection() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    occurrences.beforeNextWrite(() -> logbook.markNotDone(ATHLETE, THURSDAY_BOXING));

    assertThatIllegalStateException()
        .isThrownBy(() -> logbook.correct(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8))
        .withMessage("thu-boxing on 2026-12-17 is not logged, so it cannot be corrected");
    assertThat(logbook.loggedSession(ATHLETE, THURSDAY_BOXING)).isEmpty();
  }

  @Test
  void correctingALogKeepsTheAdjustmentsAlreadyDecided() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    Adjustment accepted = logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).adjustments().getFirst();
    logbook.accept(ATHLETE, accepted.key(), AFTER_THURSDAY_BOXING);

    logbook.correct(ATHLETE, THURSDAY_BOXING, new SessionLog(3, 60, Optional.of(CONDITIONING)));

    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).applied())
        .containsKey(THURSDAY_FULL_BODY);
  }

  @Test
  void aLoggedOccurrenceThatWasNotDoneBecomesSkipped() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    logbook.markNotDone(ATHLETE, THURSDAY_BOXING);
    logbook.markNotDone(ATHLETE, THURSDAY_BOXING);

    assertThat(logbook.loggedSession(ATHLETE, THURSDAY_BOXING)).isEmpty();
    assertThat(logbook.isSkipped(ATHLETE, THURSDAY_BOXING)).isTrue();
    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).adjustments()).isEmpty();
  }

  @Test
  void undoingASkipOpensTheOccurrenceAgain() {
    logbook.skip(ATHLETE, THURSDAY_BOXING);

    logbook.undoSkip(ATHLETE, THURSDAY_BOXING);
    logbook.undoSkip(ATHLETE, THURSDAY_BOXING);

    assertThat(logbook.isSkipped(ATHLETE, THURSDAY_BOXING)).isFalse();
    assertThat(logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).missingLogs()).hasSize(1);
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    assertThat(logbook.loggedSession(ATHLETE, THURSDAY_BOXING)).isPresent();
  }

  @Test
  void undoingASkipLeavesALoggedOccurrenceLogged() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);

    logbook.undoSkip(ATHLETE, THURSDAY_BOXING);

    assertThat(logbook.loggedSession(ATHLETE, THURSDAY_BOXING)).isPresent();
  }

  @Test
  void nothingIsCorrectedOnADateWithoutTheSession() {
    OccurrenceKey nowhere = new OccurrenceKey(THU_BOXING.id(), SATURDAY_DATE);

    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> logbook.correct(ATHLETE, nowhere, CONDITIONING_AT_8));
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> logbook.markNotDone(ATHLETE, nowhere));
    assertThatExceptionOfType(NoSuchElementException.class)
        .isThrownBy(() -> logbook.undoSkip(ATHLETE, nowhere));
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
  void aLogTurnedIntoASkipHalfwayThroughAReadStillCountsAsLogged() {
    logbook.log(ATHLETE, THURSDAY_BOXING, CONDITIONING_AT_8, AFTER_THURSDAY_BOXING);
    occurrences.afterNextReadOfLogs(() -> logbook.markNotDone(ATHLETE, THURSDAY_BOXING));

    Evaluation week = logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING);

    assertThat(week.missingLogs()).isEmpty();
    assertThat(week.adjustments()).isNotEmpty();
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

  /** The proposal pulling {@code lever} in the Evaluation right after Thursday boxing. */
  private Adjustment proposed(Lever lever) {
    return logbook.evaluate(ATHLETE, AFTER_THURSDAY_BOXING).adjustments().stream()
        .filter(proposal -> proposal.lever() == lever)
        .findFirst()
        .orElseThrow();
  }

  private void logUnplanned(LocalDateTime start, SessionType type, int minutes, int effort) {
    logbook.logUnplanned(
        ATHLETE, new UnplannedSessionLog(start, minutes, type, effort), AFTER_SUNDAY_MATCH);
  }

  private WeekTraining trainingThisWeek() {
    return logbook.weeklyStats(ATHLETE, AFTER_SUNDAY_MATCH).getFirst().training();
  }

  /** {@link #SUNDAY_MORNING_MATCH_AT_8} as logged. */
  private static LoggedSession loggedMatchAt8() {
    return new LoggedSession(
        SUNDAY_DATE.atTime(9, 0),
        90,
        Optional.of(FOOTBALL_MATCH),
        OptionalInt.of(8),
        Optional.empty());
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
    private RuleSettings ruleSettings = RuleSettings.founderDefaults();

    @Override
    public AthleteId soleAthlete() {
      return ATHLETE;
    }

    @Override
    public RuleSettings ruleSettings(AthleteId athlete) {
      return ruleSettings;
    }

    @Override
    public DisciplinePriority disciplinePriority(AthleteId athlete) {
      return new DisciplinePriority(List.of());
    }

    @Override
    public List<Discipline> disciplines(AthleteId athlete) {
      throw new UnsupportedOperationException("the Logbook does not list Disciplines");
    }

    @Override
    public void rankDisciplines(AthleteId athlete, DisciplinePriority priority) {
      throw new UnsupportedOperationException("the Logbook does not rank Disciplines");
    }

    private final List<SessionType> sessionTypes =
        new ArrayList<>(List.of(CONDITIONING, UPPER_AESTHETIC, UPPER, FULL_BODY, LOWER));

    @Override
    public List<SessionType> sessionTypes(AthleteId athlete) {
      return List.copyOf(sessionTypes);
    }

    @Override
    public SessionType defineSessionType(AthleteId athlete, SessionType type) {
      Optional<SessionType> existing =
          sessionTypes.stream()
              .filter(defined ->
                  defined.discipline().name().equalsIgnoreCase(type.discipline().name())
                      && defined.name().equalsIgnoreCase(type.name()))
              .findFirst();
      if (existing.isEmpty()) {
        sessionTypes.add(type);
        return type;
      }
      if (!existing.get().demandProfile().equals(type.demandProfile())) {
        throw new IllegalArgumentException(
            existing.get().displayName() + " is already defined, with another Demand profile");
      }
      return existing.get();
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
   * The saved logs and skips behind both repository doubles. It holds the ports' conflict rules
   * once: a Session occurrence is logged or skipped, never both, and logged at most once; skipping
   * it again changes nothing; at most one Unplanned session starts in each minute. {@link
   * #beforeNextWrite} lands a concurrent request between the Logbook's up-front checks and the next
   * write, whether a log or a skip.
   */
  private static final class InMemoryOccurrences {
    private enum Write {
      LOG,
      SKIP
    }

    private final List<LoggedSession> logs = new ArrayList<>();
    private final Set<SkippedSession> skips = new LinkedHashSet<>();
    private Runnable beforeNextWrite = () -> {};
    private Runnable afterNextReadOfLogs = () -> {};

    void afterNextReadOfLogs(Runnable concurrentRequest) {
      afterNextReadOfLogs = concurrentRequest;
    }

    void beforeNextWrite(Runnable concurrentRequest) {
      beforeNextWrite = concurrentRequest;
    }

    LoggedSessionRepository logs() {
      return new LoggedSessionRepository() {
        @Override
        public void save(AthleteId athlete, LoggedSession session) {
          landConcurrentRequest();
          session.occurrenceKey().ifPresent(key -> claim(key, Write.LOG));
          if (session.plannedSessionId().isEmpty() && unplannedStartingIn(session.start())) {
            throw new UnplannedSessionConflictException(session.start());
          }
          logs.add(session);
        }

        @Override
        public boolean correct(AthleteId athlete, LoggedSession corrected) {
          landConcurrentRequest();
          boolean logged =
              logs.removeIf(log -> log.occurrenceKey().equals(corrected.occurrenceKey()));
          return logged && logs.add(corrected);
        }

        @Override
        public boolean correctUnplanned(
            AthleteId athlete, LocalDateTime start, LoggedSession corrected) {
          landConcurrentRequest();
          Optional<LoggedSession> logged =
              logs.stream().filter(log -> isUnplannedIn(log, start)).findFirst();
          if (logged.isEmpty()) {
            return false;
          }
          logs.remove(logged.get());
          if (unplannedStartingIn(corrected.start())) {
            logs.add(logged.get());
            throw new UnplannedSessionConflictException(corrected.start());
          }
          return logs.add(corrected);
        }

        @Override
        public Optional<LoggedSession> removeUnplanned(AthleteId athlete, LocalDateTime start) {
          landConcurrentRequest();
          Optional<LoggedSession> logged =
              logs.stream().filter(log -> isUnplannedIn(log, start)).findFirst();
          logged.ifPresent(logs::remove);
          return logged;
        }

        @Override
        public List<LoggedSession> startedBetween(
            AthleteId athlete, LocalDateTime from, LocalDateTime to) {
          List<LoggedSession> read =
              logs.stream()
                  .filter(s -> !s.start().isBefore(from) && s.start().isBefore(to))
                  .sorted(Comparator.comparing(LoggedSession::start))
                  .toList();
          Runnable concurrentRequest = afterNextReadOfLogs;
          afterNextReadOfLogs = () -> {};
          concurrentRequest.run();
          return read;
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
        public void saveInPlaceOfLog(AthleteId athlete, SkippedSession skipped) {
          landConcurrentRequest();
          logs.removeIf(log -> log.occurrenceKey().equals(Optional.of(skipped.occurrenceKey())));
          skips.add(skipped);
        }

        @Override
        public void remove(AthleteId athlete, SkippedSession skipped) {
          landConcurrentRequest();
          skips.remove(skipped);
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

    /** Whether an Unplanned session is logged starting in the minute of {@code start}. */
    private boolean unplannedStartingIn(LocalDateTime start) {
      return logs.stream().anyMatch(log -> isUnplannedIn(log, start));
    }

    private static boolean isUnplannedIn(LoggedSession log, LocalDateTime start) {
      return log.plannedSessionId().isEmpty()
          && log.start()
              .truncatedTo(ChronoUnit.MINUTES)
              .equals(start.truncatedTo(ChronoUnit.MINUTES));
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

  /**
   * The Adjustments behind the repository double: decisions in the order they were made, each
   * Adjustment decided at most once.
   */
  private static final class InMemoryAdjustments implements AdjustmentRepository {
    private final List<DecidedAdjustment> decided = new ArrayList<>();

    /** Hides the decisions from Evaluations, as if they landed while one was running. */
    private boolean hideDecisions;

    /** Makes {@code decision} and stores it in one step, as the lock makes them. */
    @Override
    public synchronized boolean decide(
        AthleteId athlete, LocalDateTime now, AdjustmentRepository.Decision decision) {
      Optional<DecidedAdjustment> given = decision.make();
      if (given.isEmpty()
          || decided.stream().anyMatch(d -> d.adjustment().isSameAs(given.get().adjustment()))) {
        return false;
      }
      decided.add(given.get());
      return true;
    }

    @Override
    public List<DecidedAdjustment> decidedTargeting(
        AthleteId athlete, LocalDate from, LocalDate to) {
      if (hideDecisions) {
        return List.of();
      }
      return decided.stream()
          .filter(d ->
              !d.adjustment().target().date().isBefore(from)
                  && d.adjustment().target().date().isBefore(to))
          .toList();
    }
  }
}
