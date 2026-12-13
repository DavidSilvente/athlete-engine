package com.athleteengine.engine;

/** A change the engine proposes, with its reason, to a planned non-fixed Session. */
public sealed interface Adjustment permits SessionExchange, VolumeCut, IntensityCut {
  SessionOccurrence target();

  AdjustmentRule rule();

  Lever lever();

  String reason();
}
