package com.athleteengine.persistence;

import com.athleteengine.engine.Adjustment;
import com.athleteengine.engine.AdjustmentKey;
import com.athleteengine.engine.AdjustmentRepository;
import com.athleteengine.engine.AdjustmentRule;
import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.BodyRegion;
import com.athleteengine.engine.DecidedAdjustment;
import com.athleteengine.engine.Fraction;
import com.athleteengine.engine.Intensity;
import com.athleteengine.engine.Intensity.PercentOfOneRepMax;
import com.athleteengine.engine.Intensity.RepsInReserve;
import com.athleteengine.engine.IntensityCut;
import com.athleteengine.engine.IntensityCutSize;
import com.athleteengine.engine.OccurrenceKey;
import com.athleteengine.engine.PlanHistory;
import com.athleteengine.engine.PlanRepository;
import com.athleteengine.engine.PrescribedExercise;
import com.athleteengine.engine.Prescription;
import com.athleteengine.engine.SessionExchange;
import com.athleteengine.engine.SessionOccurrence;
import com.athleteengine.engine.VolumeCut;
import com.athleteengine.engine.VolumeCutSize;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decided Adjustments in the {@code adjustment} table, one row per decision; proposals are never
 * stored (ADR 0008). A row keeps what the engine needs (ADR 0005): the rule, the Lever, the
 * operation and its occurrences by planned Session id and date; the reason and a cut's proposed
 * Prescription are the proposal as the engine made it when the Athlete decided it. Reading a row
 * back rebuilds its occurrences from the Plan version in force when it was proposed. Decisions for
 * one Athlete are serialised by an advisory lock, held from the check that the engine still
 * proposes an Adjustment, which the caller makes inside it, to the decision's insert: two requests
 * can neither decide the same Adjustment nor store two that conflict (#66). The lock also makes
 * acceptance order the order decisions were stored in, which is the order of their identity {@code
 * id}: decisions come back in it, whatever {@code decided_at} the caller recorded, so that time is
 * history and orders nothing.
 */
@Repository
class JdbcAdjustmentRepository implements AdjustmentRepository {

  private static final String COLUMNS =
      """
      id, status, rule, lever, reason, target_session_id, target_date, partner_session_id,
      partner_date, body_region, sets_cut_numerator, sets_cut_denominator, added_reps_in_reserve,
      load_cut_numerator, load_cut_denominator, proposed_at, rejection_reason
      """;

  /** What a proposal holds besides its rule, Lever and occurrences. */
  private static final String CONTENT_COLUMNS =
      """
      reason, proposed_at, body_region, sets_cut_numerator, sets_cut_denominator,
      added_reps_in_reserve, load_cut_numerator, load_cut_denominator, proposed_prescription
      """;

  /**
   * The values of {@link #CONTENT_COLUMNS}; the proposed Prescription, when there is one, is built
   * as a JSON array from one array parameter per exercise field.
   */
  private static final String CONTENT_VALUES =
      """
      ?, ?, ?, ?, ?, ?, ?, ?,
      case when ? then (
        select coalesce(jsonb_agg(jsonb_build_object(
            'name', e.name, 'bodyRegion', e.body_region, 'sets', e.sets,
            'repsInReserve', e.reps_in_reserve, 'percentOfOneRepMax', e.percent)
          order by e.position), '[]'::jsonb)
        from unnest(?::text[], ?::text[], ?::int[], ?::int[], ?::float8[])
          with ordinality as e(name, body_region, sets, reps_in_reserve, percent, position))
      end
      """;

  private final JdbcClient jdbc;
  private final PlanRepository plans;

  JdbcAdjustmentRepository(JdbcClient jdbc, PlanRepository plans) {
    this.jdbc = jdbc;
    this.plans = plans;
  }

  @Override
  @Transactional
  public boolean decide(
      AthleteId athlete, LocalDateTime now, Supplier<Optional<DecidedAdjustment>> decision) {
    lock(athlete);
    return decision.get().map(decided -> store(athlete, decided, now)).orElse(false);
  }

  @Override
  @Transactional(readOnly = true)
  public List<DecidedAdjustment> decidedTargeting(AthleteId athlete, LocalDate from, LocalDate to) {
    return decisions(athlete, "target_date >= ? and target_date < ?", List.of(from, to));
  }

  /** Holds the Athlete's Adjustments until the transaction ends. */
  private void lock(AthleteId athlete) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))")
        .param("adjustment|" + athlete.value())
        .query((rs, row) -> 0)
        .single();
  }

  /**
   * Stores {@code decision} at {@code now}, unless an Adjustment the same as its own (see {@link
   * Adjustment#isSameAs}) is already decided. Runs under the Athlete's lock.
   */
  private boolean store(AthleteId athlete, DecidedAdjustment decision, LocalDateTime now) {
    Adjustment adjustment = decision.adjustment();
    AdjustmentKey key = adjustment.key();
    Optional<OccurrenceKey> partner = key.occurrences().stream().skip(1).findFirst();
    List<Object> identity = new ArrayList<>();
    identity.add(athlete.value());
    identity.add(key.rule().name());
    identity.add(key.lever().name());
    identity.add(key.occurrences().getFirst().plannedSessionId());
    identity.add(key.occurrences().getFirst().date());
    identity.add(partner.map(OccurrenceKey::plannedSessionId).orElse(null));
    identity.add(partner.map(OccurrenceKey::date).orElse(null));
    boolean decided =
        jdbc.sql(
                """
                select exists (select 1 from adjustment
                  where athlete_id = ? and rule = ? and lever = ? and target_session_id = ?
                    and target_date = ? and partner_session_id is not distinct from ?
                    and partner_date is not distinct from ?::date)
                """)
            .params(identity)
            .query(Boolean.class)
            .single();
    if (decided) {
      return false;
    }
    List<Object> params = new ArrayList<>(identity);
    params.add(decision.status().name());
    params.add(now);
    params.add(decision.rejectionReason().orElse(null));
    params.addAll(content(adjustment, now));
    jdbc.sql(
            """
            insert into adjustment (athlete_id, rule, lever, target_session_id, target_date,
              partner_session_id, partner_date, status, decided_at, rejection_reason,
            """
                + CONTENT_COLUMNS
                + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
                + CONTENT_VALUES
                + ")")
        .params(params)
        .update();
    return true;
  }

  /**
   * The values of {@link #CONTENT_COLUMNS} for {@code proposal}, proposed at {@code now}: the
   * proposed Prescription goes as one array per exercise field.
   */
  private static List<Object> content(Adjustment proposal, LocalDateTime now) {
    VolumeCut volume = proposal instanceof VolumeCut cut ? cut : null;
    IntensityCut intensity = proposal instanceof IntensityCut cut ? cut : null;
    Prescription proposed =
        volume != null ? volume.adjusted() : intensity != null ? intensity.adjusted() : null;
    List<PrescribedExercise> exercises = proposed == null ? List.of() : proposed.exercises();
    return Arrays.asList(
        proposal.reason(),
        now,
        volume == null ? null : volume.region().name(),
        volume == null ? null : volume.size().setsCut().numerator(),
        volume == null ? null : volume.size().setsCut().denominator(),
        intensity == null ? null : intensity.size().addedRepsInReserve(),
        intensity == null ? null : intensity.size().loadCut().numerator(),
        intensity == null ? null : intensity.size().loadCut().denominator(),
        proposed != null,
        exercises.stream().map(PrescribedExercise::name).toArray(String[]::new),
        exercises.stream().map(e -> e.region().name()).toArray(String[]::new),
        exercises.stream().map(PrescribedExercise::sets).toArray(Integer[]::new),
        exercises.stream()
            .map(e -> e.intensity() instanceof RepsInReserve rir ? rir.reps() : null)
            .toArray(Integer[]::new),
        exercises.stream()
            .map(
                e -> e.intensity() instanceof PercentOfOneRepMax percent ? percent.percent() : null)
            .toArray(Double[]::new));
  }

  /**
   * The Athlete's decisions matching {@code condition}, accepted ones in acceptance order, their
   * Adjustments rebuilt over the Plan version in force when each was proposed.
   */
  private List<DecidedAdjustment> decisions(
      AthleteId athlete, String condition, List<Object> params) {
    PlanHistory history = plans.history(athlete);
    Map<Long, List<PrescribedExercise>> proposed = new LinkedHashMap<>();
    jdbc.sql(
            """
            select a.id, e.value ->> 'name' as name, e.value ->> 'bodyRegion' as body_region,
              (e.value ->> 'sets')::int as sets,
              (e.value ->> 'repsInReserve')::int as reps_in_reserve,
              (e.value ->> 'percentOfOneRepMax')::float8 as percent
            from adjustment a,
              jsonb_array_elements(a.proposed_prescription) with ordinality as e(value, position)
            where a.athlete_id = ?
            order by a.id, e.position
            """)
        .param(athlete.value())
        .query(rs -> {
          proposed.computeIfAbsent(rs.getLong("id"), id -> new ArrayList<>()).add(exercise(rs));
        });
    List<Object> all = new ArrayList<>();
    all.add(athlete.value());
    all.addAll(params);
    return jdbc.sql(
            "select "
                + COLUMNS
                + " from adjustment where athlete_id = ? and "
                + condition
                + " order by id")
        .params(all)
        .query((rs, row) -> row(rs, history, proposed))
        .list();
  }

  private static DecidedAdjustment row(
      ResultSet rs, PlanHistory history, Map<Long, List<PrescribedExercise>> proposed)
      throws SQLException {
    long id = rs.getLong("id");
    LocalDateTime proposedAt = rs.getObject("proposed_at", LocalDateTime.class);
    SessionOccurrence target =
        occurrence(
            history,
            new OccurrenceKey(
                rs.getString("target_session_id"), rs.getObject("target_date", LocalDate.class)),
            proposedAt);
    var rule = AdjustmentRule.valueOf(rs.getString("rule"));
    String reason = rs.getString("reason");
    Prescription adjusted = new Prescription(proposed.getOrDefault(id, List.of()));
    Adjustment adjustment =
        switch (rs.getString("lever")) {
          case "EXCHANGE" ->
              new SessionExchange(
                  target,
                  occurrence(
                      history,
                      new OccurrenceKey(
                          rs.getString("partner_session_id"),
                          rs.getObject("partner_date", LocalDate.class)),
                      proposedAt),
                  rule,
                  reason);
          case "CUT_VOLUME" ->
              new VolumeCut(
                  target,
                  BodyRegion.valueOf(rs.getString("body_region")),
                  new VolumeCutSize(
                      new Fraction(
                          rs.getInt("sets_cut_numerator"), rs.getInt("sets_cut_denominator"))),
                  adjusted,
                  rule,
                  reason);
          case "CUT_INTENSITY" ->
              new IntensityCut(
                  target,
                  new IntensityCutSize(
                      rs.getInt("added_reps_in_reserve"),
                      new Fraction(
                          rs.getInt("load_cut_numerator"), rs.getInt("load_cut_denominator"))),
                  adjusted,
                  rule,
                  reason);
          default ->
              throw new DataRetrievalFailureException("unknown lever: " + rs.getString("lever"));
        };
    String status = rs.getString("status");
    Optional<String> rejectionReason = Optional.ofNullable(rs.getString("rejection_reason"));
    return switch (status) {
      case "ACCEPTED" -> DecidedAdjustment.accepted(adjustment);
      case "REJECTED" -> DecidedAdjustment.rejected(adjustment, rejectionReason);
      default -> throw new DataRetrievalFailureException("unknown status: " + status);
    };
  }

  private static SessionOccurrence occurrence(
      PlanHistory history, OccurrenceKey key, LocalDateTime proposedAt) {
    return history
        .occurrencePlannedAt(key, proposedAt)
        .orElseThrow(() ->
            new DataRetrievalFailureException(
                "stored adjustment refers to "
                    + key
                    + ", which the Plan as it was at "
                    + proposedAt
                    + " did not plan"));
  }

  private static PrescribedExercise exercise(ResultSet rs) throws SQLException {
    int rir = rs.getInt("reps_in_reserve");
    Intensity intensity =
        rs.wasNull() ? new PercentOfOneRepMax(rs.getDouble("percent")) : new RepsInReserve(rir);
    return new PrescribedExercise(
        rs.getString("name"),
        BodyRegion.valueOf(rs.getString("body_region")),
        rs.getInt("sets"),
        intensity);
  }
}
