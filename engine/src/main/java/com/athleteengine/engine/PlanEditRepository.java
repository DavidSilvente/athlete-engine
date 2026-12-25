package com.athleteengine.engine;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Append-only editing of the recurring Plan, using the base snapshot as a compare-and-set token.
 */
public interface PlanEditRepository extends PlanRepository {

  /**
   * Appends and returns the stored snapshot only if the latest stored version matches {@code base}
   * (empty for no history). The stored effective time is truncated to microseconds and must be
   * strictly after the base. The check and append are atomic.
   *
   * @throws PlanEditConflictException when the base or effective time is no longer usable
   */
  PlanVersion appendEdit(AthleteId athlete, Optional<LocalDateTime> base, PlanVersion proposed);
}
