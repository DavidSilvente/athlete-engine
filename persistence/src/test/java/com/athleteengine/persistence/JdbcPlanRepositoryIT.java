package com.athleteengine.persistence;

import static com.athleteengine.engine.BodyRegion.LOWER_BODY;
import static com.athleteengine.engine.BodyRegion.UPPER_BODY;
import static com.athleteengine.engine.DemandProfile.Level.HIGH;
import static com.athleteengine.engine.DemandProfile.Level.LOW;
import static com.athleteengine.engine.DemandProfile.Level.MEDIUM;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Intensity.PercentOfOneRepMax;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.Plan;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.PlanVersion;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.PrescribedExercise;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.Prescription;
import com.athleteengine.engine.SessionType;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JdbcPlanRepository.class, JdbcAthleteRepository.class})
class JdbcPlanRepositoryIT {

  private static final Discipline BOXING = new Discipline("Boxing");
  private static final Discipline GYM = new Discipline("Gym");
  private static final SessionType FULL_BODY =
      new SessionType(GYM, "Full Body", new DemandProfile(MEDIUM, HIGH, MEDIUM));
  private static final SessionType LOWER =
      new SessionType(GYM, "Lower", new DemandProfile(MEDIUM, HIGH, LOW));
  private static final LocalDateTime SEEDED_FROM = LocalDateTime.of(2026, 12, 14, 0, 0);

  @Autowired PlanRepository plans;
  @Autowired AthleteRepository athletes;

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

  private static Duration minutes(int minutes) {
    return Duration.ofMinutes(minutes);
  }
}
