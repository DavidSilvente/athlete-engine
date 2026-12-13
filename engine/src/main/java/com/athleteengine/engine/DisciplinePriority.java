package com.athleteengine.engine;

import java.util.HashSet;
import java.util.List;

/**
 * The Athlete's current ranking of their Disciplines, highest priority first. A Discipline missing
 * from the ranking outranks none and is outranked by none.
 */
public record DisciplinePriority(List<Discipline> ranking) {
  public DisciplinePriority {
    ranking = List.copyOf(ranking);
    if (new HashSet<>(ranking).size() != ranking.size()) {
      throw new IllegalArgumentException("a Discipline is ranked twice: " + ranking);
    }
  }

  /** Whether {@code higher} is ranked above {@code lower}. */
  public boolean outranks(Discipline higher, Discipline lower) {
    int higherRank = ranking.indexOf(higher);
    int lowerRank = ranking.indexOf(lower);
    return higherRank >= 0 && lowerRank >= 0 && higherRank < lowerRank;
  }
}
