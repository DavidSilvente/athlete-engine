package com.athleteengine.persistence;

import static com.athleteengine.engine.DemandProfile.Level.HIGH;
import static com.athleteengine.engine.DemandProfile.Level.LOW;
import static com.athleteengine.engine.DemandProfile.Level.MEDIUM;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JdbcAthleteRepository.class)
class JdbcAthleteRepositoryIT {

  private static final Discipline BOXING = new Discipline("Boxing");
  private static final Discipline GYM = new Discipline("Gym");

  @Autowired AthleteRepository athletes;
  @Autowired JdbcClient jdbc;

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

  @Test
  void definingASessionTypeOfANewDisciplineDefinesBothAndLeavesTheDisciplineUnranked() {
    var founder = athletes.soleAthlete();
    var match =
        new SessionType(new Discipline("Football"), "Match", new DemandProfile(MEDIUM, HIGH, LOW));

    athletes.defineSessionType(founder, match);

    assertThat(athletes.sessionTypes(founder)).hasSize(8).contains(match);
    assertThat(athletes.disciplinePriority(founder).ranking()).isEmpty();
  }

  @Test
  void definingASessionTypeOfAnExistingDisciplineAddsItThere() {
    var founder = athletes.soleAthlete();
    var pads = new SessionType(BOXING, "Pads", new DemandProfile(MEDIUM, LOW, HIGH));

    athletes.defineSessionType(founder, pads);

    assertThat(athletes.sessionTypes(founder)).hasSize(8).contains(pads);
  }

  @Test
  void definingASessionTypeTheAthleteAlreadyHasChangesNothing() {
    var founder = athletes.soleAthlete();
    var sparring = new SessionType(BOXING, "Sparring", new DemandProfile(HIGH, MEDIUM, HIGH));

    athletes.defineSessionType(founder, sparring);

    assertThat(athletes.sessionTypes(founder)).hasSize(7);
  }

  @Test
  void aSessionTypeOfAnExistingNameWithAnotherDemandProfileIsRefused() {
    var founder = athletes.soleAthlete();
    var lightSparring = new SessionType(BOXING, "Sparring", new DemandProfile(LOW, LOW, LOW));

    assertThatIllegalArgumentException()
        .isThrownBy(() -> athletes.defineSessionType(founder, lightSparring))
        .withMessage("Boxing · Sparring is already defined, with another Demand profile");
    assertThat(athletes.sessionTypes(founder)).doesNotContain(lightSparring);
  }

  @Test
  void definingASessionTypeNamedAsAnExistingOneInAnotherCaseIsTheExistingOne() {
    var founder = athletes.soleAthlete();
    var sparring = new SessionType(BOXING, "Sparring", new DemandProfile(HIGH, MEDIUM, HIGH));

    var defined =
        athletes.defineSessionType(
            founder,
            new SessionType(
                new Discipline("boxing"), "SPARRING", new DemandProfile(HIGH, MEDIUM, HIGH)));

    assertThat(defined).isEqualTo(sparring);
    assertThat(athletes.sessionTypes(founder)).hasSize(7);
  }

  @Test
  void aNewSessionTypeOfAnExistingDisciplineInAnotherCaseKeepsTheDisciplinesSpelling() {
    var founder = athletes.soleAthlete();

    var defined =
        athletes.defineSessionType(
            founder,
            new SessionType(
                new Discipline("BOXING"), "Pads", new DemandProfile(MEDIUM, LOW, HIGH)));

    var pads = new SessionType(BOXING, "Pads", new DemandProfile(MEDIUM, LOW, HIGH));
    assertThat(defined).isEqualTo(pads);
    assertThat(athletes.sessionTypes(founder)).hasSize(8).contains(pads);
  }

  @Test
  void aSessionTypeNamedAsAnExistingOneInAnotherCaseWithAnotherDemandProfileIsRefused() {
    var founder = athletes.soleAthlete();

    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            athletes.defineSessionType(
                founder,
                new SessionType(
                    new Discipline("boxing"), "sparring", new DemandProfile(LOW, LOW, LOW))))
        .withMessage("Boxing · Sparring is already defined, with another Demand profile");
    assertThat(athletes.sessionTypes(founder)).hasSize(7);
  }

  @Test
  void theSchemaRefusesADisciplineNamedAsAnExistingOneInAnotherCase() {
    assertThatThrownBy(() ->
            jdbc.sql("insert into discipline (athlete_id, name) values (?, 'BOXING')")
                .param(athletes.soleAthlete().value())
                .update())
        .isInstanceOf(DuplicateKeyException.class);
  }

  @Test
  void theSchemaRefusesASessionTypeNamedAsAnExistingOneInAnotherCase() {
    assertThatThrownBy(() ->
            jdbc.sql(
                    """
                    insert into session_type
                      (discipline_id, name, systemic, lower_body, upper_body_impact)
                    select id, 'sparring', 'LOW', 'LOW', 'LOW' from discipline
                    where athlete_id = ? and name = 'Boxing'
                    """)
                .param(athletes.soleAthlete().value())
                .update())
        .isInstanceOf(DuplicateKeyException.class);
  }
}
