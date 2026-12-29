package com.athleteengine.web;

import com.athleteengine.engine.Accumulation;
import com.athleteengine.engine.OccurrenceKey;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Exposes the accumulation evidence to the Session occurrence page only. It is computed when the
 * page renders it, so a write that redirects never computes it.
 */
@ControllerAdvice(assignableTypes = SessionOccurrenceController.class)
class AccumulationAdvice {

  private final AccumulationEvidence accumulation;

  AccumulationAdvice(AccumulationEvidence accumulation) {
    this.accumulation = accumulation;
  }

  @ModelAttribute("accumulation")
  Supplier<List<Accumulation>> evidence(
      @PathVariable("sessionId") String sessionId,
      @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return () -> accumulation.before(new OccurrenceKey(sessionId, date));
  }
}
