package com.athleteengine.web;

import java.util.List;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * The Athlete's Discipline priority: each of their Disciplines with its rank, 1 highest, or
 * unranked. Disciplines defined while logging an Unplanned session show here unranked.
 */
@Controller
@RequestMapping("/priority")
class DisciplinePriorityController {

  private final DisciplineRanking ranking;

  DisciplinePriorityController(DisciplineRanking ranking) {
    this.ranking = ranking;
  }

  /** The ranked Disciplines highest first, then the unranked ones by name. */
  @GetMapping
  ModelAndView page() {
    return page(ranking.rows(), HttpStatus.OK);
  }

  /**
   * Saves the ranking: each {@code discipline} paired with the {@code rank} at the same position,
   * ranked ones ordered by rank; a blank rank leaves it unranked. Invalid input re-renders the form
   * with a message and the values entered (400).
   *
   * <p>Reads the raw values, as converting a single one to a list would split it at its commas.
   */
  @PostMapping
  ModelAndView rank(@RequestParam MultiValueMap<String, String> form) {
    List<String> disciplines = form.getOrDefault("discipline", List.of());
    List<String> ranks = form.getOrDefault("rank", List.of());
    if (disciplines.size() != ranks.size()) {
      return invalid(ranking.rows(), DisciplineRanking.CHOOSE_A_RANK);
    }
    List<DisciplineRanking.Row> entered =
        IntStream.range(0, disciplines.size())
            .mapToObj(i -> new DisciplineRanking.Row(disciplines.get(i), ranks.get(i).strip()))
            .toList();
    try {
      ranking.rank(entered);
    } catch (IllegalArgumentException e) {
      return invalid(entered, e.getMessage());
    }
    return new ModelAndView("redirect:/priority");
  }

  private static ModelAndView invalid(List<DisciplineRanking.Row> entered, String message) {
    return page(entered, HttpStatus.BAD_REQUEST).addObject("error", message);
  }

  private static ModelAndView page(List<DisciplineRanking.Row> rows, HttpStatus status) {
    ModelAndView page = new ModelAndView("priority", status);
    page.addObject("rows", rows);
    page.addObject("ranks", rows.size());
    return page;
  }
}
