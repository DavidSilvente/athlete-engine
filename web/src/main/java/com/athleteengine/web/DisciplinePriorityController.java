package com.athleteengine.web;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.AthleteRepository;
import com.athleteengine.engine.Discipline;
import com.athleteengine.engine.DisciplinePriority;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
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

  private static final String CHOOSE_A_RANK =
      "Choose a rank for each Discipline, or leave it unranked.";

  private final AthleteRepository athletes;

  DisciplinePriorityController(AthleteRepository athletes) {
    this.athletes = athletes;
  }

  /** The ranked Disciplines highest first, then the unranked ones by name. */
  @GetMapping
  ModelAndView page() {
    return page(savedRows(), HttpStatus.OK);
  }

  private List<RankRow> savedRows() {
    AthleteId athlete = athletes.soleAthlete();
    List<Discipline> ranking = athletes.disciplinePriority(athlete).ranking();
    List<RankRow> rows = new ArrayList<>();
    for (int rank = 1; rank <= ranking.size(); rank++) {
      rows.add(new RankRow(ranking.get(rank - 1).name(), String.valueOf(rank)));
    }
    athletes.disciplines(athlete).stream()
        .filter(discipline -> !ranking.contains(discipline))
        .forEach(discipline -> rows.add(new RankRow(discipline.name(), "")));
    return rows;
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
      return invalid(savedRows(), CHOOSE_A_RANK);
    }
    List<RankRow> entered =
        IntStream.range(0, disciplines.size())
            .mapToObj(i -> new RankRow(disciplines.get(i), ranks.get(i).strip()))
            .toList();
    Map<Integer, Discipline> ranking = new TreeMap<>();
    try {
      for (RankRow row : entered) {
        if (row.rank().isEmpty()) {
          continue;
        }
        Optional<Integer> rank =
            Forms.wholeNumber(row.rank()).filter(n -> n >= 1 && n <= entered.size());
        if (rank.isEmpty()) {
          return invalid(entered, CHOOSE_A_RANK);
        }
        if (ranking.putIfAbsent(rank.get(), new Discipline(row.discipline().strip())) != null) {
          return invalid(entered, "Give each ranked Discipline its own rank.");
        }
      }
      athletes.rankDisciplines(
          athletes.soleAthlete(), new DisciplinePriority(List.copyOf(ranking.values())));
    } catch (IllegalArgumentException e) {
      return invalid(entered, e.getMessage());
    }
    return new ModelAndView("redirect:/priority");
  }

  private static ModelAndView invalid(List<RankRow> entered, String message) {
    return page(entered, HttpStatus.BAD_REQUEST).addObject("error", message);
  }

  private static ModelAndView page(List<RankRow> rows, HttpStatus status) {
    ModelAndView page = new ModelAndView("priority", status);
    page.addObject("rows", rows);
    page.addObject("ranks", rows.size());
    return page;
  }

  /**
   * One Discipline on the form and its {@code rank} as shown: a whole number from 1, or blank for
   * unranked.
   */
  record RankRow(String discipline, String rank) {}
}
