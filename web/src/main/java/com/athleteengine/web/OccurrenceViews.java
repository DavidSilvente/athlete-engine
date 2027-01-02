package com.athleteengine.web;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.AdjustmentKey;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.Cut;
import com.athleteengine.engine.Evaluation;
import com.athleteengine.engine.FixedSession;
import com.athleteengine.engine.Intensity.PercentOfOneRepMax;
import com.athleteengine.engine.Intensity.RepsInReserve;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** What one Session occurrence shows. */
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
        adjustments.get(false),
        facts(athlete, occurrence, effective, log));
  }

  private FactsView facts(
      AthleteId athlete,
      SessionOccurrence occurrence,
      Optional<SessionContent> effective,
      Optional<LoggedSession> log) {
    var planned = occurrence.planned();
    Optional<PrescribedSession> prescribed =
        planned instanceof PrescribedSession session ? Optional.of(session) : Optional.empty();
    Optional<SessionType> exchangedFrom =
        prescribed
            .map(PrescribedSession::type)
            .filter(type -> effective.isPresent() && !effective.get().type().equals(type));
    return new FactsView(
        effective
            .map(SessionContent::type)
            .or(() -> prescribed.map(PrescribedSession::type))
            .map(OccurrenceViews::demand)
            .orElse(null),
        planned instanceof FixedSession
            ? logbook.sessionTypesOf(athlete, occurrence.key()).stream()
                .map(type -> new TypeView(type.name(), demand(type)))
                .toList()
            : List.of(),
        log.map(logged ->
                new LogView(
                    logged.effort().isPresent() ? logged.effort().getAsInt() : null,
                    logged.minutes(),
                    logged.type().map(SessionType::name).orElse(null)))
            .orElse(null),
        prescription(planned, effective),
        exchangedFrom.map(SessionType::displayName).orElse(null),
        exchangedFrom.isEmpty() && change(planned, effective).isPresent());
  }

  static DemandView demand(SessionType type) {
    var profile = type.demandProfile();
    return new DemandView(
        profile.upperBodyImpact().name(), profile.lowerBody().name(), profile.systemic().name());
  }

  /** The doses of an occurrence as it will be done: its Effective content's, or the Plan's. */
  static List<ExerciseFact> prescription(
      PlannedSession planned, Optional<SessionContent> effective) {
    return effective
        .map(SessionContent::prescription)
        .or(() ->
            planned instanceof PrescribedSession prescribed
                ? Optional.of(prescribed.prescription())
                : Optional.empty())
        .map(OccurrenceViews::exercises)
        .orElse(List.of());
  }

  private static List<ExerciseFact> exercises(Prescription prescription) {
    return prescription.exercises().stream()
        .map(exercise ->
            switch (exercise.intensity()) {
              case PercentOfOneRepMax percent ->
                  new ExerciseFact(exercise.name(), exercise.sets(), percent.percent(), null);
              case RepsInReserve reserve ->
                  new ExerciseFact(exercise.name(), exercise.sets(), null, reserve.reps());
            })
        .toList();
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

  /** The proposal as shown with the occurrence {@code key}. */
  private static AdjustmentView adjustment(
      OccurrenceKey key, Adjustment adjustment, Evaluation week, List<ExerciseView> current) {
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
        comparison,
        adjustment.occurrences().stream()
            .map(occurrence ->
                new SessionRef(
                    occurrence.key().plannedSessionId(),
                    occurrence.date(),
                    occurrence.planned().time().toString(),
                    Labels.title(occurrence.planned(), week.effectiveContent(occurrence.key()))))
            .toList(),
        adjustment instanceof Cut
            ? week.effectiveContent(adjustment.target().key())
                .map(content -> exercises(content.prescription()))
                .orElse(List.of())
            : List.of(),
        adjustment instanceof Cut cut ? exercises(proposed(cut)) : List.of());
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
      List<AdjustmentView> otherAdjustments,
      FactsView facts) {}

  /**
   * What the SPA words itself (ADR 0010).
   *
   * @param demand of the Session type it will be done as; null for a Fixed session
   * @param types the Session types a Fixed session may be logged with; otherwise empty
   * @param log what was logged, or null
   * @param exchangedFrom the Session type the Plan has, when an accepted exchange replaced it, or
   *     null
   * @param eased whether an accepted cut changed its Prescription
   */
  public record FactsView(
      DemandView demand,
      List<TypeView> types,
      LogView log,
      List<ExerciseFact> prescription,
      String exchangedFrom,
      boolean eased) {}

  /** "LOW", "MEDIUM" or "HIGH" on each demand axis. */
  public record DemandView(String upperBodyImpact, String lowerBody, String systemic) {}

  public record TypeView(String name, DemandView demand) {}

  /**
   * What was logged.
   *
   * @param effort null when it was logged without one
   * @param sessionType null when it was logged without one
   */
  public record LogView(Integer effort, int minutes, String sessionType) {}

  /**
   * One exercise's dose.
   *
   * @param percent of the one-rep max, or null
   * @param reserve the reps in reserve, or null
   */
  public record ExerciseFact(String name, int sets, Double percent, Integer reserve) {}

  public record SessionRef(String sessionId, LocalDate date, String time, String title) {}

  /**
   * A Session to log first.
   *
   * @param key the occurrence nothing was logged for; null for an incomplete log
   */
  public record MissingLogView(
      String day, String time, String discipline, String what, OccurrenceKey key) {}

  /**
   * A proposed Adjustment as shown.
   *
   * @param key what names the Adjustment when deciding it
   * @param sessions the occurrences it changes, its target first
   * @param from the target's Prescription now, when the Adjustment is a cut; otherwise empty
   * @param to the target's Prescription after that cut; otherwise empty
   */
  public record AdjustmentView(
      AdjustmentKey key,
      String lever,
      List<String> occurrences,
      String reason,
      List<ExerciseView> proposed,
      List<ComparisonView> comparison,
      List<SessionRef> sessions,
      List<ExerciseFact> from,
      List<ExerciseFact> to) {}

  /** One exercise's dose, before and after a cut. */
  public record ComparisonView(String name, String planned, String proposed) {}
}
