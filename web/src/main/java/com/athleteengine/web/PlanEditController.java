package com.athleteengine.web;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.BodyRegion;
import com.athleteengine.engine.PlanEditConflictException;
import com.athleteengine.engine.PlanEditor;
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
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

@Controller
@RequestMapping("/plan/edit")
class PlanEditController {

  private static final List<Option> DAYS =
      List.of(DayOfWeek.values()).stream()
          .map(day -> new Option(day.name(), day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)))
          .toList();
  private static final List<Option> REGIONS =
      List.of(
          new Option(BodyRegion.LOWER_BODY.name(), "Lower body"),
          new Option(BodyRegion.UPPER_BODY.name(), "Upper body"));
  private static final List<Option> INTENSITIES =
      List.of(new Option("RIR", "RIR (reps in reserve)"), new Option("PERCENT", "% 1RM"));

  private final AthleteRepository athletes;
  private final PlanEditor editor;

  PlanEditController(AthleteRepository athletes, PlanEditor editor) {
    this.athletes = athletes;
    this.editor = editor;
  }

  @GetMapping
  ModelAndView open(@RequestParam(name = "session", defaultValue = "") String session) {
    var athlete = athletes.soleAthlete();
    var current = editor.current(athlete);
    var selected =
        current.flatMap(version ->
            version.plan().sessions().stream()
                .filter(candidate -> candidate.id().equals(session))
                .findFirst());
    if (!session.isEmpty() && selected.isEmpty()) {
      return new ModelAndView("not-found", HttpStatus.NOT_FOUND)
          .addObject("message", "This Session is not in the current recurring Plan.");
    }
    var form = PlanEditForm.open(current.map(v -> v.appliesFrom().toString()).orElse(""), selected);
    return page(athlete, current, form, HttpStatus.OK, null);
  }

  @PostMapping
  ModelAndView submit(@RequestParam MultiValueMap<String, String> params) {
    var athlete = athletes.soleAthlete();
    var form = PlanEditForm.submitted(params);
    String action = PlanEditForm.value(params, "action");
    try {
      if (action.equals("add-exercise")) {
        form.rows().add(ExerciseRow.blank());
      } else if (action.startsWith("remove-exercise:")) {
        int index =
            PlanEditForm.whole(
                action.substring("remove-exercise:".length()), "Choose an exercise to remove.");
        if (index < 0 || index >= form.rows().size()) {
          throw new IllegalArgumentException("Choose an exercise to remove.");
        }
        form.rows().remove(index);
      } else {
        save(athlete, form, action);
        return new ModelAndView("redirect:/plan/edit");
      }
      return page(athlete, editor.current(athlete), form, HttpStatus.OK, null);
    } catch (IllegalArgumentException e) {
      return page(athlete, editor.current(athlete), form, HttpStatus.BAD_REQUEST, e.getMessage());
    } catch (PlanEditConflictException e) {
      return page(athlete, editor.current(athlete), form, HttpStatus.CONFLICT, e.getMessage());
    }
  }

  private void save(AthleteId athlete, PlanEditForm form, String action) {
    var base = form.baseVersion();
    if (action.equals("remove")) {
      editor.remove(athlete, base, form.session());
    } else if (action.equals("save")) {
      var draft = draft(athlete, form);
      if (form.session().isEmpty()) {
        editor.add(athlete, base, draft);
      } else {
        editor.edit(athlete, base, form.session(), draft);
      }
    } else {
      throw new IllegalArgumentException("Choose a Session form action.");
    }
  }

  private PlanEditor.Draft draft(AthleteId athlete, PlanEditForm form) {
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

  private ModelAndView page(
      AthleteId athlete,
      Optional<PlanVersion> current,
      PlanEditForm form,
      HttpStatus status,
      String error) {
    List<Option> choices = new ArrayList<>();
    athletes
        .disciplines(athlete)
        .forEach(discipline ->
            choices.add(new Option(PlanEditForm.key(discipline), "Fixed · " + discipline.name())));
    athletes
        .sessionTypes(athlete)
        .forEach(type ->
            choices.add(new Option(PlanEditForm.key(type), "Non-fixed · " + type.displayName())));
    var sessions = current.map(version -> version.plan().sessions()).orElseGet(List::of);
    return new ModelAndView("plan-edit", status)
        .addObject("sessions", sessions.stream().map(SessionLink::from).toList())
        .addObject("form", form)
        .addObject("choices", choices)
        .addObject("days", DAYS)
        .addObject("regions", REGIONS)
        .addObject("intensities", INTENSITIES)
        .addObject("error", error)
        .addObject("conflict", status == HttpStatus.CONFLICT)
        .addObject(
            "reloadSession",
            sessions.stream().anyMatch(session -> session.id().equals(form.session())));
  }

  record Option(String value, String label) {}

  record SessionLink(String id, String label) {
    static SessionLink from(PlannedSession planned) {
      String day = planned.day().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
      return new SessionLink(
          planned.id(), day + " " + planned.time() + " · " + Labels.title(planned));
    }
  }
}
