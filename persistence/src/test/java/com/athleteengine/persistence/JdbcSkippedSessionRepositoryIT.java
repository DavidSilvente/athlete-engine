package com.athleteengine.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.LoggedSessionRepository;
import com.athleteengine.engine.SkippedSession;
import com.athleteengine.engine.SkippedSessionRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({
  JdbcSkippedSessionRepository.class,
  JdbcLoggedSessionRepository.class,
  JdbcAthleteRepository.class
})
class JdbcSkippedSessionRepositoryIT {

  private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 15);
  private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 17);

  @Autowired SkippedSessionRepository skips;
  @Autowired LoggedSessionRepository logs;
  @Autowired AthleteRepository athletes;

  private AthleteId founder;

  @BeforeEach
  void findFounder() {
    founder = athletes.soleAthlete();
  }

  @Test
  void skippedSessionsComeBackAsSavedInDateOrder() {
    var thursdayFullBody = new SkippedSession("thu-full-body", THURSDAY);
    var tuesdayUpper = new SkippedSession("tue-upper-aesthetic", TUESDAY);

    skips.save(founder, thursdayFullBody);
    skips.save(founder, tuesdayUpper);

    assertThat(skips.datedBetween(founder, TUESDAY, THURSDAY.plusDays(1)))
        .containsExactly(tuesdayUpper, thursdayFullBody);
  }

  @Test
  void returnsOnlySkippedSessionsDatedInsideTheSpan() {
    skips.save(founder, new SkippedSession("mon-boxing", TUESDAY.minusDays(1)));
    skips.save(founder, new SkippedSession("tue-boxing", TUESDAY));
    skips.save(founder, new SkippedSession("thu-boxing", THURSDAY));

    assertThat(skips.datedBetween(founder, TUESDAY, THURSDAY))
        .containsExactly(new SkippedSession("tue-boxing", TUESDAY));
  }

  @Test
  void skippingTheSameOccurrenceTwiceKeepsOne() {
    skips.save(founder, new SkippedSession("thu-boxing", THURSDAY));
    skips.save(founder, new SkippedSession("thu-boxing", THURSDAY));

    assertThat(skips.datedBetween(founder, THURSDAY, THURSDAY.plusDays(1)))
        .containsExactly(new SkippedSession("thu-boxing", THURSDAY));
  }

  @Test
  void aSkipInPlaceOfALogTakesThatLogAndNoOther() {
    LoggedSession aWeekBefore = log("thu-boxing", THURSDAY.minusWeeks(1));
    LoggedSession another = log("thu-full-body", THURSDAY);
    logs.save(founder, aWeekBefore);
    logs.save(founder, log("thu-boxing", THURSDAY));
    logs.save(founder, another);
    var notDone = new SkippedSession("thu-boxing", THURSDAY);

    skips.saveInPlaceOfLog(founder, notDone);
    skips.saveInPlaceOfLog(founder, notDone);

    assertThat(skips.datedBetween(founder, THURSDAY, THURSDAY.plusDays(1)))
        .containsExactly(notDone);
    assertThat(
            logs.startedBetween(
                founder,
                THURSDAY.minusWeeks(1).atStartOfDay(),
                THURSDAY.plusDays(1).atStartOfDay()))
        .containsExactly(aWeekBefore, another);
  }

  @Test
  void removesOnlyThatSkip() {
    var aWeekBefore = new SkippedSession("thu-boxing", THURSDAY.minusWeeks(1));
    var another = new SkippedSession("thu-full-body", THURSDAY);
    var undone = new SkippedSession("thu-boxing", THURSDAY);
    skips.save(founder, aWeekBefore);
    skips.save(founder, another);
    skips.save(founder, undone);

    skips.remove(founder, undone);
    skips.remove(founder, undone);

    assertThat(skips.datedBetween(founder, THURSDAY.minusWeeks(1), THURSDAY.plusDays(1)))
        .containsExactly(aWeekBefore, another);
  }

  private static LoggedSession log(String plannedSessionId, LocalDate date) {
    return new LoggedSession(
        date.atTime(9, 0), 60, Optional.empty(), OptionalInt.of(5), Optional.of(plannedSessionId));
  }
}
