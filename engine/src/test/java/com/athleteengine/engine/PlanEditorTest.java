package com.athleteengine.engine;

import static com.athleteengine.engine.DemandProfile.Level.LOW;
import static com.athleteengine.engine.PlanEditConflictException.Reason.STALE_BASE;
import static java.time.DayOfWeek.MONDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlanEditorTest {

  private static final AthleteId ATHLETE = new AthleteId(UUID.randomUUID());
  private static final Discipline GYM = new Discipline("Gym");
  private static final SessionType STRENGTH =
      new SessionType(GYM, "Strength", new DemandProfile(LOW, LOW, LOW));
  private static final Clock CLOCK =
      Clock.fixed(
          Instant.parse("2026-12-14T16:30:00Z"), ZoneId.of("America/Argentina/Buenos_Aires"));
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 13, 30);
  private static final LocalTime START = LocalTime.of(14, 0);
  private static final Duration HOUR = Duration.ofHours(1);
  private static final FixedSession ORIGINAL =
      new FixedSession("original", GYM, MONDAY, START, HOUR);
  private static final FixedSession OTHER = new FixedSession("other", GYM, MONDAY, START, HOUR);
  private static final PlanVersion BASE =
      new PlanVersion(NOW.minusHours(1), new Plan(List.of(ORIGINAL, OTHER)));
  private static final PlanEditor.FixedDraft FIXED =
      new PlanEditor.FixedDraft(GYM, MONDAY, START, HOUR);

  private final Plans plans = new Plans();
  private final PlanEditor editor = new PlanEditor(new Catalog(), plans, CLOCK);

  @Test
  void readsTheSnapshotInForceAtTheAthletesLocalTime() {
    plans.save(ATHLETE, BASE);
    plans.save(ATHLETE, new PlanVersion(NOW.plusMinutes(1), new Plan(List.of())));
    assertThat(editor.current(ATHLETE)).contains(BASE);
  }

  @Test
  void editsTheSessionInPlaceEvenWhenChangingKindAndRetainsOtherSessions() {
    plans.save(ATHLETE, BASE);
    var prescription =
        new Prescription(
            List.of(
                new PrescribedExercise(
                    "Squat", BodyRegion.LOWER_BODY, 3, new Intensity.RepsInReserve(2))));
    var edited =
        editor.edit(
            ATHLETE,
            Optional.of(BASE.appliesFrom()),
            ORIGINAL.id(),
            new PlanEditor.PrescribedDraft(STRENGTH, MONDAY, START, HOUR, prescription));

    assertThat(edited.appliesFrom()).isEqualTo(NOW);
    assertThat(edited.plan().sessions())
        .containsExactly(
            new PrescribedSession(ORIGINAL.id(), STRENGTH, MONDAY, START, HOUR, prescription),
            OTHER);
    assertThat(plans.history(ATHLETE).versions()).containsExactly(BASE, edited);
  }

  @Test
  void removalIsExplicitAndAReaddedSessionGetsANewIdentity() {
    plans.save(ATHLETE, BASE);
    var removed = editor.remove(ATHLETE, Optional.of(BASE.appliesFrom()), ORIGINAL.id());
    var later = new PlanEditor(new Catalog(), plans, Clock.offset(CLOCK, HOUR));
    var added = later.add(ATHLETE, Optional.of(removed.appliesFrom()), FIXED);

    assertThat(removed.plan().sessions()).containsExactly(OTHER);
    assertThat(added.plan().sessions()).hasSize(2).startsWith(OTHER);
    assertThat(added.plan().sessions().getLast().id())
        .isNotBlank()
        .isNotIn(ORIGINAL.id(), OTHER.id());
    assertThat(plans.history(ATHLETE).versions()).containsExactly(BASE, removed, added);
  }

  @Test
  void acceptsAnEmptyBaseBeforeTheFirstPlan() {
    assertThat(editor.current(ATHLETE)).isEmpty();
    var added = editor.add(ATHLETE, Optional.empty(), FIXED);
    assertThat(added.plan().sessions()).hasSize(1);
    assertThat(editor.current(ATHLETE)).contains(added);
  }

  @Test
  void rejectsInvalidInputWithoutAppendingAnything() {
    plans.save(ATHLETE, BASE);
    var base = Optional.of(BASE.appliesFrom());
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            editor.add(
                ATHLETE,
                base,
                new PlanEditor.PrescribedDraft(
                    STRENGTH, MONDAY, START, HOUR, new Prescription(List.of()))))
        .withMessage("A non-fixed Session needs at least one exercise");
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            editor.add(
                ATHLETE,
                base,
                new PlanEditor.FixedDraft(new Discipline("Unknown"), MONDAY, START, HOUR)))
        .withMessage("Choose an existing Discipline");
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            editor.edit(
                ATHLETE,
                base,
                ORIGINAL.id(),
                new PlanEditor.FixedDraft(GYM, MONDAY, START, Duration.ofSeconds(30))))
        .withMessage("Duration must be a positive whole number of minutes");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> editor.remove(ATHLETE, base, "missing"))
        .withMessage("No such planned Session: missing");
    assertThat(plans.history(ATHLETE).versions()).containsExactly(BASE);
  }

  @Test
  void rejectsAStaleBaseWithoutAppendingAnything() {
    plans.save(ATHLETE, BASE);
    assertThatExceptionOfType(PlanEditConflictException.class)
        .isThrownBy(() -> editor.add(ATHLETE, Optional.empty(), FIXED))
        .satisfies(e -> assertThat(e.reason()).isEqualTo(STALE_BASE));
    assertThat(plans.history(ATHLETE).versions()).containsExactly(BASE);
  }

  private static final class Plans implements PlanEditRepository {
    private final List<PlanVersion> versions = new ArrayList<>();

    @Override
    public PlanHistory history(AthleteId athlete) {
      return new PlanHistory(versions);
    }

    @Override
    public void save(AthleteId athlete, PlanVersion version) {
      versions.add(version);
    }

    @Override
    public PlanVersion appendEdit(
        AthleteId athlete, Optional<LocalDateTime> base, Plan proposed, Clock clock) {
      var latest =
          versions.isEmpty() ? Optional.empty() : Optional.of(versions.getLast().appliesFrom());
      assertThat(base).isEqualTo(latest);
      var stored = new PlanVersion(LocalDateTime.now(clock), proposed);
      save(athlete, stored);
      return stored;
    }
  }

  private static final class Catalog implements AthleteRepository {
    @Override
    public List<Discipline> disciplines(AthleteId athlete) {
      return List.of(GYM);
    }

    @Override
    public List<SessionType> sessionTypes(AthleteId athlete) {
      return List.of(STRENGTH);
    }

    @Override
    public AthleteId soleAthlete() {
      throw new UnsupportedOperationException();
    }

    @Override
    public RuleSettings ruleSettings(AthleteId athlete) {
      throw new UnsupportedOperationException();
    }

    @Override
    public DisciplinePriority disciplinePriority(AthleteId athlete) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void rankDisciplines(AthleteId athlete, DisciplinePriority priority) {
      throw new UnsupportedOperationException();
    }

    @Override
    public SessionType defineSessionType(AthleteId athlete, SessionType type) {
      throw new UnsupportedOperationException();
    }
  }
}
