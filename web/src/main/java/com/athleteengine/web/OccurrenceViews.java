package com.athleteengine.web;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.AdjustmentKey;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.Cut;
import com.athleteengine.engine.Evaluation;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.IntensityCut;
import com.athleteengine.engine.Logbook;
import com.athleteengine.engine.LoggedSession;
import com.athleteengine.engine.ManualReduction;
import com.athleteengine.engine.MissingLog;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.PlannedSession;
import com.athleteengine.engine.PrescribedSession;
import com.athleteengine.engine.Prescription;
import com.athleteengine.engine.SessionContent;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.engine.SessionType;
import com.athleteengine.engine.VolumeCut;
import com.athleteengine.web.Labels.ExerciseView;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** What one Session occurrence shows, on its page and in the API. */
@Component
public class OccurrenceViews {

  /** The refusal of a decision naming an occurrence without its planned Session id or date. */
  public static final String UNPAIRED_OCCURRENCE =
      "each occurrence needs a planned Session id and a date";

  private final Logbook logbook;
  private final Clock clock;

  OccurrenceViews(Logbook logbook, Clock clock) {
    this.logbook = logbook;
    this.clock = clock;
  }

  /**
   * The occurrence {@code key} in its current state, re-evaluated now.
   *
   * @throws NoSuchElementException when its Session has no occurrence on that date
   */
  public OccurrenceView view(AthleteId athlete, OccurrenceKey key) {
    SessionOccurrence occurrence = logbook.occurrence(athlete, key);
    LocalDateTime now = LocalDateTime.now(clock);
    Optional<LoggedSession> log = logbook.loggedSession(athlete, key);
    boolean skipped = logbook.isSkipped(athlete, key);
    boolean open = log.isEmpty() && !skipped;
    var planned = occurrence.planned();
    boolean fixed = planned instanceof FixedSession;
    Evaluation week = logbook.evaluate(athlete, now);
    Optional<SessionContent> effective = week.effectiveContent(key);
    List<ExerciseView> exercises = Labels.exercises(planned, effective);
    Map<Boolean, List<AdjustmentView>> adjustments =
        week.adjustments().stream()
            .collect(
                Collectors.partitioningBy(
                    proposal -> proposal.changes(key),
                    Collectors.mapping(
                        proposal -> adjustment(key, proposal, week, exercises),
                        Collectors.toList())));
    return new OccurrenceView(
        key,
        Labels.day(key.date()),
        planned.time().toString(),
        planned.duration().toMinutes(),
        Labels.title(planned, effective),
        Labels.badge(planned, effective),
        fixed,
        exercises,
        open && occurrence.start().isAfter(now) ? week.choices(key) : List.of(),
        week.reduced().contains(key),
        week.applied().containsKey(key) ? change(planned, effective).orElse(null) : null,
        !fixed && week.span().startsAfter(key),
        log.map(OccurrenceViews::logged).orElse(null),
        skipped,
        open && !occurrence.start().isAfter(now),
        open,
        fixed
            ? logbook.sessionTypesOf(athlete, key).stream().map(SessionType::name).toList()
            : List.of(),
        week.missingLogs().stream().map(OccurrenceViews::missing).toList(),
        adjustments.get(true),
        adjustments.get(false));
  }

  /**
   * How accepted Adjustments changed the occurrence from the Plan: it took another Session type in
   * an exchange, or its Prescription was cut; empty when unchanged.
   */
  static Optional<String> change(PlannedSession planned, Optional<SessionContent> effective) {
    if (!(planned instanceof PrescribedSession prescribed) || effective.isEmpty()) {
      return Optional.empty();
    }
    if (!effective.get().type().equals(prescribed.type())) {
      return Optional.of("Exchanged: planned as " + prescribed.type().displayName());
    }
    if (!effective.get().prescription().equals(prescribed.prescription())) {
      return Optional.of("Adjusted: an accepted Adjustment changed the planned Prescription");
    }
    return Optional.empty();
  }

  /** E.g. "effort 8, 60 min, Boxing · Conditioning". */
  static String logged(LoggedSession log) {
    String effort =
        log.effort().isPresent() ? "effort " + log.effort().getAsInt() : "effort not logged";
    return effort
        + ", "
        + log.minutes()
        + " min"
        + log.type().map(type -> ", " + type.displayName()).orElse("")
        + (log.sessionLoad().isPresent() ? " · load " + log.sessionLoad().getAsInt() : "");
  }

  private static MissingLogView missing(MissingLog missing) {
    String what =
        missing.missing().stream()
            .sorted()
            .map(field ->
                switch (field) {
                  case EFFORT -> "effort";
                  case SESSION_TYPE -> "Session type";
                })
            .collect(Collectors.joining(" and "));
    return new MissingLogView(
        Labels.day(missing.sessionStart().toLocalDate()),
        missing.sessionStart().toLocalTime().toString(),
        missing.discipline().map(d -> d.name()).orElse("Unplanned session"),
        what,
        missing.unlogged().map(SessionOccurrence::key).orElse(null));
  }

  /**
   * The proposal as shown on the page of {@code key}, with the paths deciding it from there and the
   * fields naming it.
   */
  private static AdjustmentView adjustment(
      OccurrenceKey key, Adjustment adjustment, Evaluation week, List<ExerciseView> current) {
    String decisionPath = Labels.path(key) + "/adjustments";
    List<ExerciseView> proposed =
        adjustment instanceof Cut cut ? Labels.exercises(proposed(cut)) : List.of();
    // A cut keeps every exercise in order, so this occurrence's doses pair up by position.
    List<ComparisonView> comparison =
        adjustment.changes(key)
            ? IntStream.range(0, proposed.size())
                .mapToObj(i ->
                    new ComparisonView(
                        proposed.get(i).name(), current.get(i).dose(), proposed.get(i).dose()))
                .toList()
            : List.of();
    return new AdjustmentView(
        decisionPath + "/accept",
        decisionPath + "/reject",
        adjustment.key(),
        Labels.lever(adjustment),
        adjustment.occurrences().stream()
            .map(occurrence ->
                Labels.day(occurrence.date())
                    + " "
                    + Labels.title(occurrence.planned(), week.effectiveContent(occurrence.key())))
            .toList(),
        adjustment.reason(),
        proposed,
        comparison);
  }

  private static Prescription proposed(Cut cut) {
    return switch (cut) {
      case VolumeCut volume -> volume.adjusted();
      case IntensityCut intensity -> intensity.adjusted();
    };
  }

  /**
   * What the occurrence shows.
   *
   * @param choices the exercises one set can be removed from, by their position in exercises
   * @param change how accepted Adjustments changed it, or null
   * @param logged what was logged, or null
   */
  public record OccurrenceView(
      OccurrenceKey key,
      String day,
      String time,
      long minutes,
      String title,
      String badge,
      boolean fixed,
      List<ExerciseView> exercises,
      List<ManualReduction> choices,
      boolean reduced,
      String change,
      boolean adjustmentsNotShown,
      String logged,
      boolean skipped,
      boolean canLog,
      boolean canSkip,
      List<String> sessionTypes,
      List<MissingLogView> missingLogs,
      List<AdjustmentView> adjustmentsForThis,
      List<AdjustmentView> otherAdjustments) {}

  /**
   * A Session to log first.
   *
   * @param key the occurrence nothing was logged for; null for an incomplete log
   */
  public record MissingLogView(
      String day, String time, String discipline, String what, OccurrenceKey key) {

    /** Its page; null when there is none. */
    public String path() {
      return key == null ? null : Labels.path(key);
    }
  }

  /**
   * A proposed Adjustment as shown.
   *
   * @param key what names the Adjustment in its decision forms
   */
  public record AdjustmentView(
      String acceptPath,
      String rejectPath,
      AdjustmentKey key,
      String lever,
      List<String> occurrences,
      String reason,
      List<ExerciseView> proposed,
      List<ComparisonView> comparison) {}

  /** One exercise's dose, before and after a cut. */
  public record ComparisonView(String name, String planned, String proposed) {}
}
