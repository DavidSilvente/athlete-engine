package com.athleteengine.engine;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;

/** A Session in the Plan's week: either a Fixed session or one carrying a Prescription. */
public sealed interface PlannedSession permits FixedSession, PrescribedSession {
  String id();

  Discipline discipline();

  DayOfWeek day();

  LocalTime time();

  Duration duration();
}
