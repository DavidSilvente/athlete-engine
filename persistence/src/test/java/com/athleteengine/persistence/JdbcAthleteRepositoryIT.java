package com.athleteengine.persistence;

import static com.athleteengine.engine.DemandProfile.Level.HIGH;
import static com.athleteengine.engine.DemandProfile.Level.LOW;
import static com.athleteengine.engine.DemandProfile.Level.MEDIUM;
import static org.assertj.core.api.Assertions.assertThat;

import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.DemandProfile;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.RuleSettings;
import com.athleteengine.engine.SessionType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JdbcAthleteRepository.class)
class JdbcAthleteRepositoryIT {

  private static final Discipline BOXING = new Discipline("Boxing");
  private static final Discipline GYM = new Discipline("Gym");

  @Autowired AthleteRepository athletes;

  @Test
  void theFounderHasTheDefaultRuleSettings() {
    assertThat(athletes.ruleSettings(athletes.soleAthlete()))
        .isEqualTo(RuleSettings.founderDefaults());
  }

  @Test
  void theFounderRanksNoDiscipline() {
    assertThat(athletes.disciplinePriority(athletes.soleAthlete()).ranking()).isEmpty();
  }

  @Test
  void theFounderHasTheSevenSessionTypesOfThePrd() {
    assertThat(athletes.sessionTypes(athletes.soleAthlete()))
        .containsExactlyInAnyOrder(
            new SessionType(BOXING, "Technique", new DemandProfile(LOW, LOW, MEDIUM)),
            new SessionType(BOXING, "Sparring", new DemandProfile(HIGH, MEDIUM, HIGH)),
            new SessionType(BOXING, "Conditioning", new DemandProfile(HIGH, HIGH, MEDIUM)),
            new SessionType(GYM, "Upper (aesthetic)", new DemandProfile(LOW, LOW, HIGH)),
            new SessionType(GYM, "Upper", new DemandProfile(MEDIUM, LOW, HIGH)),
            new SessionType(GYM, "Full Body", new DemandProfile(MEDIUM, HIGH, MEDIUM)),
            new SessionType(GYM, "Lower", new DemandProfile(MEDIUM, HIGH, LOW)));
  }
}
