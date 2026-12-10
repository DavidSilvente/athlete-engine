package com.athleteengine.engine;

import java.util.List;

/** The engine's answer: proposed Adjustments, or the logs it needs before it can propose any. */
public record Evaluation(List<Adjustment> adjustments, List<MissingLog> missingLogs) {
  public Evaluation {
    adjustments = List.copyOf(adjustments);
    missingLogs = List.copyOf(missingLogs);
  }
}
