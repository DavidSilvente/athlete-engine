package com.athleteengine.api;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.web.PlanEditForm;
import com.athleteengine.web.PlanEditForm.ExerciseRow;
import com.athleteengine.web.PlanEditViews;
import com.athleteengine.web.PlanEditViews.Option;
import com.athleteengine.web.PlanEditViews.SessionLink;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The recurring Plan editor (docs/api/plan.md), under the same rules as its page. Every write
 * answers with the editor in its new state and an empty form.
 */
@RestController
@RequestMapping("/api/plan/edit")
class PlanEditApiController {

  private final AthleteRepository athletes;
  private final PlanEditViews editor;

  PlanEditApiController(AthleteRepository athletes, PlanEditViews editor) {
    this.athletes = athletes;
    this.editor = editor;
  }

  @GetMapping
  EditorBody open(@RequestParam(name = "session", defaultValue = "") String session) {
    return body(athletes.soleAthlete(), session);
  }

  @PostMapping
  EditorBody save(@RequestBody SaveRequest request) {
    AthleteId athlete = athletes.soleAthlete();
    editor.save(athlete, request.form());
    return body(athlete, "");
  }

  @PostMapping("/remove")
  EditorBody remove(@RequestBody RemoveRequest request) {
    AthleteId athlete = athletes.soleAthlete();
    editor.remove(
        athlete,
        new PlanEditForm(text(request.base()), text(request.session()), "", "", "", "", List.of()));
    return body(athlete, "");
  }

  private EditorBody body(AthleteId athlete, String session) {
    var current = editor.current(athlete);
    PlanEditForm form = editor.form(current, session);
    return new EditorBody(
        form.base(),
        editor.sessions(current),
        editor.choices(athlete),
        PlanEditViews.DAYS,
        PlanEditViews.REGIONS,
        PlanEditViews.INTENSITIES,
        new FormBody(
            form.session(),
            form.choice(),
            form.day(),
            form.time(),
            form.minutes(),
            form.rows().stream().map(PlanEditApiController::exercise).toList()));
  }

  private static ExerciseBody exercise(ExerciseRow row) {
    return new ExerciseBody(row.name(), row.region(), row.sets(), row.kind(), row.intensity());
  }

  /** As the page reads a field that was not sent. */
  private static String text(@Nullable String entered) {
    return Objects.requireNonNullElse(entered, "");
  }

  private static ExerciseRow row(@Nullable ExerciseBody exercise) {
    return exercise == null
        ? ExerciseRow.blank()
        : new ExerciseRow(
            text(exercise.name()),
            text(exercise.region()),
            text(exercise.sets()),
            text(exercise.intensityKind()),
            text(exercise.intensity()));
  }

  record SaveRequest(
      @Nullable String base,
      @Nullable String session,
      @Nullable String choice,
      @Nullable String day,
      @Nullable String time,
      @Nullable String minutes,
      @Nullable List<ExerciseBody> exercises) {

    PlanEditForm form() {
      List<ExerciseBody> sent = Objects.requireNonNullElse(exercises, List.of());
      return new PlanEditForm(
          text(base),
          text(session),
          text(choice),
          text(day),
          text(time),
          text(minutes),
          sent.stream().map(PlanEditApiController::row).toList());
    }
  }

  record RemoveRequest(@Nullable String base, @Nullable String session) {}

  record ExerciseBody(
      @Nullable String name,
      @Nullable String region,
      @Nullable String sets,
      @Nullable String intensityKind,
      @Nullable String intensity) {}

  record FormBody(
      String session,
      String choice,
      String day,
      String time,
      String minutes,
      List<ExerciseBody> exercises) {}

  record EditorBody(
      String base,
      List<SessionLink> sessions,
      List<Option> choices,
      List<Option> days,
      List<Option> regions,
      List<Option> intensityKinds,
      FormBody form) {}
}
