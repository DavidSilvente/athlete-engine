package com.athleteengine.engine;

import java.util.Optional;

/** One shared Adjustment rule: given one target and its context, at most one Adjustment. */
interface Rule {

  /** Which Adjustment rule this is, as named in Rule settings. */
  AdjustmentRule id();

  Optional<Adjustment> evaluate(RuleContext context);
}
