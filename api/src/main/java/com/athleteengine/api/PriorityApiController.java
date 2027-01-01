package com.athleteengine.api;

import com.athleteengine.web.DisciplineRanking;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The Discipline priority (docs/api/priority.md), under the same rules as its page. */
@RestController
@RequestMapping("/api/priority")
class PriorityApiController {

  private final DisciplineRanking ranking;

  PriorityApiController(DisciplineRanking ranking) {
    this.ranking = ranking;
  }

  @GetMapping
  PriorityBody priority() {
    return new PriorityBody(ranking.rows().stream().map(PriorityApiController::ranked).toList());
  }

  /** Saves the ranking and answers the saved state. */
  @PostMapping
  PriorityBody rank(@RequestBody RankRequest request) {
    List<Ranked> entered = request.disciplines();
    if (entered == null || entered.stream().anyMatch(Objects::isNull)) {
      throw new IllegalArgumentException(DisciplineRanking.CHOOSE_A_RANK);
    }
    ranking.rank(entered.stream().map(PriorityApiController::row).toList());
    return priority();
  }

  private static Ranked ranked(DisciplineRanking.Row row) {
    return new Ranked(row.discipline(), row.rank().isEmpty() ? null : Integer.valueOf(row.rank()));
  }

  private static DisciplineRanking.Row row(Ranked ranked) {
    return new DisciplineRanking.Row(
        Objects.requireNonNullElse(ranked.discipline(), ""), Objects.toString(ranked.rank(), ""));
  }

  record RankRequest(@Nullable List<Ranked> disciplines) {}

  record Ranked(@Nullable String discipline, @Nullable Integer rank) {}

  record PriorityBody(List<Ranked> disciplines) {}
}
