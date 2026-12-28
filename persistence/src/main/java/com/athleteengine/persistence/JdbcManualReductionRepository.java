package com.athleteengine.persistence;

import com.athleteengine.engine.AthleteId;
import com.athleteengine.engine.ManualReductionRepository;
import com.athleteengine.engine.OccurrenceConflictException;
import com.athleteengine.engine.OccurrenceKey;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcManualReductionRepository implements ManualReductionRepository {

  private final JdbcClient jdbc;

  JdbcManualReductionRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional(readOnly = true)
  public Map<OccurrenceKey, String> datedBetween(AthleteId athlete, LocalDate from, LocalDate to) {
    return jdbc
        .sql(
            """
            select planned_session_id, date, choice from manual_reduction
            where athlete_id = ? and date >= ? and date < ?
            """)
        .params(athlete.value(), from, to)
        .query((rs, row) ->
            Map.entry(
                new OccurrenceKey(
                    rs.getString("planned_session_id"), rs.getObject("date", LocalDate.class)),
                rs.getString("choice")))
        .list()
        .stream()
        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
  }

  @Override
  @Transactional
  public boolean saveIfCurrent(
      AthleteId athlete, OccurrenceKey key, String choice, BooleanSupplier current) {
    // Match JdbcPlanRepository.lockPlan and JdbcAdjustmentRepository.lock.
    jdbc.sql("select id from athlete where id = ? for no key update")
        .param(athlete.value())
        .query(UUID.class)
        .single();
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))")
        .param("adjustment|" + athlete.value())
        .query((rs, row) -> 0)
        .single();
    try {
      // Like logging, this requires an occurrence that is neither logged nor skipped.
      OccurrenceClaim.claim(jdbc, athlete, key, OccurrenceClaim.Intent.LOG);
    } catch (OccurrenceConflictException e) {
      return false;
    }
    if (!current.getAsBoolean()) {
      return false;
    }
    // Only a lapsed choice (e.g. a replaced exercise) can be superseded.
    jdbc.sql(
            """
            insert into manual_reduction (athlete_id, planned_session_id, date, choice)
            values (?, ?, ?, ?)
            on conflict (athlete_id, planned_session_id, date)
            do update set choice = excluded.choice
            """)
        .params(athlete.value(), key.plannedSessionId(), key.date(), choice)
        .update();
    return true;
  }
}
