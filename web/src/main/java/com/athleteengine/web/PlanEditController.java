package com.athleteengine.web;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.PlanEditConflictException;
import com.athleteengine.engine.PlanVersion;
import com.athleteengine.web.PlanEditForm.ExerciseRow;
import java.util.NoSuchElementException;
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

  private final AthleteRepository athletes;
  private final PlanEditViews editor;

  PlanEditController(AthleteRepository athletes, PlanEditViews editor) {
    this.athletes = athletes;
    this.editor = editor;
  }

  @GetMapping
  ModelAndView open(@RequestParam(name = "session", defaultValue = "") String session) {
    var athlete = athletes.soleAthlete();
    var current = editor.current(athlete);
    PlanEditForm form;
    try {
      form = editor.form(current, session);
    } catch (NoSuchElementException e) {
      return new ModelAndView("not-found", HttpStatus.NOT_FOUND)
          .addObject("message", e.getMessage());
    }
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
        switch (action) {
          case "save" -> editor.save(athlete, form);
          case "remove" -> editor.remove(athlete, form);
          default -> {
            form.baseVersion(); // an unreadable version is said before the unknown action
            throw new IllegalArgumentException("Choose a Session form action.");
          }
        }
        return new ModelAndView("redirect:/plan/edit");
      }
      return page(athlete, editor.current(athlete), form, HttpStatus.OK, null);
    } catch (IllegalArgumentException e) {
      return page(athlete, editor.current(athlete), form, HttpStatus.BAD_REQUEST, e.getMessage());
    } catch (PlanEditConflictException e) {
      return page(athlete, editor.current(athlete), form, HttpStatus.CONFLICT, e.getMessage());
    }
  }

  private ModelAndView page(
      AthleteId athlete,
      Optional<PlanVersion> current,
      PlanEditForm form,
      HttpStatus status,
      String error) {
    var sessions = editor.sessions(current);
    return new ModelAndView("plan-edit", status)
        .addObject("sessions", sessions)
        .addObject("form", form)
        .addObject("choices", editor.choices(athlete))
        .addObject("days", PlanEditViews.DAYS)
        .addObject("regions", PlanEditViews.REGIONS)
        .addObject("intensities", PlanEditViews.INTENSITIES)
        .addObject("error", error)
        .addObject("conflict", status == HttpStatus.CONFLICT)
        .addObject(
            "reloadSession",
            sessions.stream().anyMatch(session -> session.id().equals(form.session())));
  }
}
