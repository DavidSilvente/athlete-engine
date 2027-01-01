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
import org.springframework.stereotype.Component;

/** The Athlete's Discipline priority, as shown on its page or by the API, and saved from either. */
@Component
public class DisciplineRanking {

  public static final String CHOOSE_A_RANK =
      "Choose a rank for each Discipline, or leave it unranked.";

  private final AthleteRepository athletes;

  DisciplineRanking(AthleteRepository athletes) {
    this.athletes = athletes;
  }

  /** The ranked Disciplines highest first, then the unranked ones by name. */
  public List<Row> rows() {
    AthleteId athlete = athletes.soleAthlete();
    List<Discipline> ranking = athletes.disciplinePriority(athlete).ranking();
    List<Row> rows = new ArrayList<>();
    for (int rank = 1; rank <= ranking.size(); rank++) {
      rows.add(new Row(ranking.get(rank - 1).name(), String.valueOf(rank)));
    }
    athletes.disciplines(athlete).stream()
        .filter(discipline -> !ranking.contains(discipline))
        .forEach(discipline -> rows.add(new Row(discipline.name(), "")));
    return rows;
  }

  /**
   * Saves the ranking of {@code entered}, ranked ones ordered by rank; a blank rank leaves it
   * unranked.
   *
   * @throws IllegalArgumentException with the message for the Athlete, when the input is invalid;
   *     nothing is saved then
   */
  public void rank(List<Row> entered) {
    Map<Integer, Discipline> ranking = new TreeMap<>();
    for (Row row : entered) {
      if (row.rank().isBlank()) {
        continue;
      }
      Optional<Integer> rank =
          Forms.wholeNumber(row.rank()).filter(n -> n >= 1 && n <= entered.size());
      if (rank.isEmpty()) {
        throw new IllegalArgumentException(CHOOSE_A_RANK);
      }
      if (ranking.putIfAbsent(rank.get(), new Discipline(row.discipline().strip())) != null) {
        throw new IllegalArgumentException("Give each ranked Discipline its own rank.");
      }
    }
    athletes.rankDisciplines(
        athletes.soleAthlete(), new DisciplinePriority(List.copyOf(ranking.values())));
  }

  /** One Discipline and its {@code rank} as shown: a whole number from 1, or blank for unranked. */
  public record Row(String discipline, String rank) {}
}
