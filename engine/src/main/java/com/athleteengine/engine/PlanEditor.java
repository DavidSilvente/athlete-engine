package com.athleteengine.engine;

import static com.athleteengine.engine.PlanEditConflictException.Reason.STALE_BASE;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Edits one recurring Session at a time, never an individual dated occurrence. */
public final class PlanEditor {

  private final AthleteRepository athletes;
  private final PlanEditRepository plans;
  private final Clock clock;

  public PlanEditor(AthleteRepository athletes, PlanEditRepository plans, Clock clock) {
    this.athletes = athletes;
    this.plans = plans;
    this.clock = clock;
  }

  public sealed interface Draft permits FixedDraft, PrescribedDraft {}

  public record FixedDraft(Discipline discipline, DayOfWeek day, LocalTime time, Duration duration)
      implements Draft {}

  public record PrescribedDraft(
      SessionType type, DayOfWeek day, LocalTime time, Duration duration, Prescription prescription)
      implements Draft {}

  public Optional<PlanVersion> current(AthleteId athlete) {
    return plans.history(athlete).inForceAt(LocalDateTime.now(clock));
  }

  /** The base is the displayed version's appliesFrom, or empty before the first Plan. */
  public PlanVersion add(AthleteId athlete, Optional<LocalDateTime> base, Draft draft) {
    var now = LocalDateTime.now(clock);
    var history = plans.history(athlete);
    var sessions = sessionsAt(history, now, base);
    String id;
    do {
      id = UUID.randomUUID().toString();
    } while (history.everPlanned(id));
    sessions.add(session(id, draft));
    return append(athlete, base, now, sessions);
  }

  public PlanVersion edit(AthleteId athlete, Optional<LocalDateTime> base, String id, Draft draft) {
    var now = LocalDateTime.now(clock);
    var sessions = sessionsAt(plans.history(athlete), now, base);
    sessions.set(positionOf(sessions, id), session(id, draft));
    return append(athlete, base, now, sessions);
  }

  public PlanVersion remove(AthleteId athlete, Optional<LocalDateTime> base, String id) {
    var now = LocalDateTime.now(clock);
    var sessions = sessionsAt(plans.history(athlete), now, base);
    sessions.remove(positionOf(sessions, id));
    return append(athlete, base, now, sessions);
  }

  private static List<PlannedSession> sessionsAt(
      PlanHistory history, LocalDateTime now, Optional<LocalDateTime> base) {
    var current = history.inForceAt(now);
    if (!current.map(PlanVersion::appliesFrom).equals(base)) {
      throw new PlanEditConflictException(STALE_BASE);
    }
    return new ArrayList<>(current.map(version -> version.plan().sessions()).orElseGet(List::of));
  }

  private static int positionOf(List<PlannedSession> sessions, String id) {
    for (int position = 0; position < sessions.size(); position++) {
      if (sessions.get(position).id().equals(id)) {
        return position;
      }
    }
    throw new IllegalArgumentException("No such planned Session: " + id);
  }

  private static PlannedSession session(String id, Draft draft) {
    return switch (draft) {
      case FixedDraft fixed ->
          new FixedSession(id, fixed.discipline(), fixed.day(), fixed.time(), fixed.duration());
      case PrescribedDraft prescribed ->
          new PrescribedSession(
              id,
              prescribed.type(),
              prescribed.day(),
              prescribed.time(),
              prescribed.duration(),
              prescribed.prescription());
    };
  }

  private PlanVersion append(
      AthleteId athlete,
      Optional<LocalDateTime> base,
      LocalDateTime now,
      List<PlannedSession> sessions) {
    var disciplines = athletes.disciplines(athlete);
    var types = athletes.sessionTypes(athlete);
    for (var planned : sessions) {
      var duration = planned.duration();
      if (duration.toMinutes() < 1
          || duration.toMinutes() > Integer.MAX_VALUE
          || duration.toSecondsPart() != 0
          || duration.toNanosPart() != 0) {
        throw new IllegalArgumentException("Duration must be a positive whole number of minutes");
      }
      if (!planned.time().equals(planned.time().truncatedTo(ChronoUnit.MICROS))) {
        throw new IllegalArgumentException("Start time must be precise to microseconds or coarser");
      }
      if (planned instanceof PrescribedSession prescribed) {
        if (!types.contains(prescribed.type())) {
          throw new IllegalArgumentException("Choose an existing Session type");
        }
        var exercises = prescribed.prescription().exercises();
        if (exercises.isEmpty()) {
          throw new IllegalArgumentException("A non-fixed Session needs at least one exercise");
        }
        if (exercises.stream()
            .anyMatch(
                exercise -> exercise.name().isBlank() || exercise.name().indexOf('\0') >= 0)) {
          throw new IllegalArgumentException("Name each exercise");
        }
      } else if (!disciplines.contains(planned.discipline())) {
        throw new IllegalArgumentException("Choose an existing Discipline");
      }
    }
    return plans.appendEdit(athlete, base, new PlanVersion(now, new Plan(sessions)));
  }
}
