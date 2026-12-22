package com.athleteengine.persistence;

import com.athleteengine.engine.Adjustment;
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
import com.athleteengine.engine.ProposedAdjustment;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adjustments in the {@code adjustment} table. A row keeps what the engine needs (ADR 0005): the
 * rule, the Lever, the operation and its occurrences by planned Session id and date; the reason and
 * a cut's proposed Prescription are the proposal as shown. Reading a row back rebuilds its
 * occurrences from the Plan version in force when it was proposed. Writes for one Athlete are
 * serialised by an advisory lock, so that two Evaluations cannot both insert the same proposal.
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
  public List<ProposedAdjustment> replacePending(
      AthleteId athlete, List<Adjustment> proposals, LocalDateTime now) {
    lock(athlete);
    Map<Long, Adjustment> pending = new LinkedHashMap<>();
    rows(athlete, "status = 'PENDING'", List.of())
        .forEach(row -> pending.put(row.id(), row.adjustment()));
    Set<Long> kept = new HashSet<>();
    List<ProposedAdjustment> stored = new ArrayList<>();
    for (Adjustment proposal : proposals) {
      Optional<Long> same =
          pending.entrySet().stream()
              .filter(entry -> !kept.contains(entry.getKey()))
              .filter(entry -> entry.getValue().isSameAs(proposal))
              .map(Map.Entry::getKey)
              .findFirst();
      long id =
          same.isPresent() ? update(same.get(), proposal, now) : insert(athlete, proposal, now);
      kept.add(id);
      stored.add(new ProposedAdjustment(id, proposal));
    }
    pending.keySet().stream()
        .filter(id -> !kept.contains(id))
        .forEach(id -> jdbc.sql("delete from adjustment where id = ?").param(id).update());
    return stored;
  }

  @Override
  @Transactional
  public boolean accept(AthleteId athlete, long id, LocalDateTime now) {
    lock(athlete);
    return jdbc.sql(
                """
                update adjustment set status = 'ACCEPTED', decided_at = ?
                where id = ? and athlete_id = ? and status = 'PENDING'
                """)
            .params(now, id, athlete.value())
            .update()
        == 1;
  }

  @Override
  @Transactional
  public boolean reject(AthleteId athlete, long id, Optional<String> reason, LocalDateTime now) {
    lock(athlete);
    return jdbc.sql(
                """
                update adjustment
                set status = 'REJECTED', decided_at = ?, rejection_reason = ?
                where id = ? and athlete_id = ? and status = 'PENDING'
                """)
            .params(now, reason.orElse(null), id, athlete.value())
            .update()
        == 1;
  }

  @Override
  @Transactional(readOnly = true)
  public List<DecidedAdjustment> decidedTargeting(AthleteId athlete, LocalDate from, LocalDate to) {
    return rows(
            athlete,
            "status <> 'PENDING' and target_date >= ? and target_date < ?",
            List.of(from, to))
        .stream()
        .map(Row::decisionOrThrow)
        .toList();
  }

  /** Holds the Athlete's Adjustments until the transaction ends. */
  private void lock(AthleteId athlete) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))")
        .param("adjustment|" + athlete.value())
        .query((rs, row) -> 0)
        .single();
  }

  private long insert(AthleteId athlete, Adjustment proposal, LocalDateTime now) {
    List<Object> params = new ArrayList<>();
    params.add(athlete.value());
    params.add(proposal.rule().name());
    params.add(proposal.lever().name());
    params.add(proposal.target().planned().id());
    params.add(proposal.target().date());
    params.add(
        proposal instanceof SessionExchange exchange ? exchange.partner().planned().id() : null);
    params.add(proposal instanceof SessionExchange exchange ? exchange.partner().date() : null);
    params.addAll(content(proposal, now));
    return jdbc.sql(
            """
            insert into adjustment (athlete_id, status, rule, lever, target_session_id,
              target_date, partner_session_id, partner_date,
            """
                + CONTENT_COLUMNS
                + ") values (?, 'PENDING', ?, ?, ?, ?, ?, ?, "
                + CONTENT_VALUES
                + ") returning id")
        .params(params)
        .query(Long.class)
        .single();
  }

  /**
   * Writes {@code proposal}'s reason, operation and proposed Prescription on the row {@code id},
   * which already holds the same rule, Lever and occurrences, as proposed at {@code now}.
   */
  private long update(long id, Adjustment proposal, LocalDateTime now) {
    List<Object> params = new ArrayList<>(content(proposal, now));
    params.add(id);
    jdbc.sql(
            "update adjustment set ("
                + CONTENT_COLUMNS
                + ") = ("
                + CONTENT_VALUES
                + ") where id = ?")
        .params(params)
        .update();
    return id;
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
   * The Athlete's rows matching {@code condition}, accepted ones in acceptance order, as
   * Adjustments rebuilt over the Plan version in force when each was proposed.
   */
  private List<Row> rows(AthleteId athlete, String condition, List<Object> params) {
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
                + " order by decided_at nulls last, id")
        .params(all)
        .query((rs, row) -> row(rs, history, proposed))
        .list();
  }

  private static Row row(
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
    return new Row(
        id,
        adjustment,
        switch (status) {
          case "ACCEPTED" -> Optional.of(DecidedAdjustment.accepted(adjustment));
          case "REJECTED" -> Optional.of(DecidedAdjustment.rejected(adjustment, rejectionReason));
          default -> Optional.empty();
        });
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

  /** A stored Adjustment, and its decision unless it is pending. */
  private record Row(long id, Adjustment adjustment, Optional<DecidedAdjustment> decision) {
    DecidedAdjustment decisionOrThrow() {
      return decision.orElseThrow();
    }
  }
}
