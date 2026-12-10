package com.athleteengine.engine;

import java.util.List;

/** The engine's answer: proposed Adjustments, or the logs it needs before it can propose any. */
public record Evaluation(List<Adjustment> adjustments, List<LogMissing> logsMissing) {
  public Evaluation {
    adjustments = List.copyOf(adjustments);
    logsMissing = List.copyOf(logsMissing);
  }
}
