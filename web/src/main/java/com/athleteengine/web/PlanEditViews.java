package com.athleteengine.web;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.BodyRegion;
import com.athleteengine.engine.PlanEditor;
import com.athleteengine.engine.PlanEditor.Draft;
import com.athleteengine.engine.PlanEditor.FixedDraft;
import com.athleteengine.engine.PlanEditor.PrescribedDraft;
import com.athleteengine.engine.PlanVersion;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.Prescription;
import com.athleteengine.web.PlanEditForm.ExerciseRow;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** What the recurring Plan editor page and the API show and save. */
@Component
public class PlanEditViews {

  public static final List<Option> DAYS =
      List.of(DayOfWeek.values()).stream()
          .map(day -> new Option(day.name(), dayName(day)))
          .toList();
  public static final List<Option> REGIONS =
      List.of(
          new Option(BodyRegion.LOWER_BODY.name(), "Lower body"),
          new Option(BodyRegion.UPPER_BODY.name(), "Upper body"));
  public static final List<Option> INTENSITIES =
      List.of(new Option("RIR", "RIR (reps in reserve)"), new Option("PERCENT", "% 1RM"));

  private final AthleteRepository athletes;
  private final PlanEditor editor;

  PlanEditViews(AthleteRepository athletes, PlanEditor editor) {
    this.athletes = athletes;
    this.editor = editor;
  }

  /** The Plan version in force now; empty before the first Plan. */
  public Optional<PlanVersion> current(AthleteId athlete) {
    return editor.current(athlete);
  }

  public List<SessionLink> sessions(Optional<PlanVersion> current) {
    return planned(current).stream().map(SessionLink::from).toList();
  }

  /** The Session kinds: Fixed in a Discipline, or non-fixed of a Session type. */
  public List<Option> choices(AthleteId athlete) {
    List<Option> choices = new ArrayList<>();
    athletes
        .disciplines(athlete)
        .forEach(discipline ->
            choices.add(new Option(PlanEditForm.key(discipline), "Fixed · " + discipline.name())));
    athletes
        .sessionTypes(athlete)
        .forEach(type ->
            choices.add(new Option(PlanEditForm.key(type), "Non-fixed · " + type.displayName())));
    return choices;
  }

  /**
   * The form of the stored {@code session}, or an empty one when it is empty.
   *
   * @throws NoSuchElementException when the current Plan has no such Session
   */
  public PlanEditForm form(Optional<PlanVersion> current, String session) {
    Optional<PlannedSession> selected =
        planned(current).stream().filter(candidate -> candidate.id().equals(session)).findFirst();
    if (!session.isEmpty() && selected.isEmpty()) {
      throw new NoSuchElementException("This Session is not in the current recurring Plan.");
    }
    return PlanEditForm.open(current.map(v -> v.appliesFrom().toString()).orElse(""), selected);
  }

  /** Adds the form's Session, or replaces the one it names. */
  public void save(AthleteId athlete, PlanEditForm form) {
    var base = form.baseVersion();
    var draft = draft(athlete, form);
    if (form.session().isEmpty()) {
      editor.add(athlete, base, draft);
    } else {
      editor.edit(athlete, base, form.session(), draft);
    }
  }

  public void remove(AthleteId athlete, PlanEditForm form) {
    editor.remove(athlete, form.baseVersion(), form.session());
  }

  private static List<PlannedSession> planned(Optional<PlanVersion> current) {
    return current.map(version -> version.plan().sessions()).orElseGet(List::of);
  }

  private static String dayName(DayOfWeek day) {
    return day.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
  }

  private Draft draft(AthleteId athlete, PlanEditForm form) {
    var day = form.weekday();
    var start = form.start();
    var duration =
        Duration.ofMinutes(
            PlanEditForm.whole(form.minutes(), "Enter the minutes as a whole number."));
    if (form.choice().startsWith("fixed:")) {
      var discipline =
          athletes.disciplines(athlete).stream()
              .filter(candidate -> PlanEditForm.key(candidate).equals(form.choice()))
              .findFirst()
              .orElseThrow(() -> new IllegalArgumentException("Choose an existing Discipline"));
      return new FixedDraft(discipline, day, start, duration);
    }
    if (form.choice().isEmpty()) {
      throw new IllegalArgumentException("Choose a Fixed Discipline or a non-fixed Session type.");
    }
    var type =
        athletes.sessionTypes(athlete).stream()
            .filter(candidate -> PlanEditForm.key(candidate).equals(form.choice()))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Choose an existing Session type"));
    var prescription =
        new Prescription(form.rows().stream().map(ExerciseRow::prescription).toList());
    return new PrescribedDraft(type, day, start, duration, prescription);
  }

  public record Option(String value, String label) {}

  /** A planned Session, e.g. "Thursday 09:00 · Boxing". */
  public record SessionLink(String id, String label) {
    static SessionLink from(PlannedSession planned) {
      return new SessionLink(
          planned.id(),
          dayName(planned.day()) + " " + planned.time() + " · " + Labels.title(planned));
    }
  }
}
