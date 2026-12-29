# Business rules

This catalogue describes the three Adjustment rules as the code implements them and the evidence behind each one. The decision to use explicit rules instead of a fatigue score is [ADR 0001](adr/0001-explicit-rules-over-fatigue-model.md). Terms are defined in [`GLOSSARY.md`](../GLOSSARY.md).

Reason texts below follow the code's templates; the Session names and times in them are illustrative.

The engine only proposes. The Athlete accepts or rejects each Adjustment. The engine never writes the Plan, and it never moves, skips or compensates a Session.

## Evidence labels

The labels follow [the research note](research/multi-sport-training-load.md):

- **Validated**: peer-reviewed evidence supports it.
- **Plausible**: extrapolated from evidence.
- **Speculative**: untested.

This catalogue adds a fourth label:

- **Founder's hypothesis**: a value chosen in the product requirements ([PRD #1](https://github.com/DavidSilvente/athlete-engine/issues/1)) that no source in the research note supports. Every one of these is a Rule setting, so the Athlete can change it.

## When the rules run

All three rules share these conditions (`AdjustmentEngine`):

1. **Targets.** Only non-fixed Sessions that start within the next 24 hours.
2. **Missing logs come first.** If any recent Session lacks its log, effort or Session type, the engine proposes nothing and asks for the log. It never decides on incomplete data.
3. **Hard sessions.** A recent Session is hard when its CR-10 effort reaches the hard threshold, inclusive. It must start within the look-back window before the target's start, boundary included. When the target's Discipline outranks the recent Session's Discipline in the Discipline priority, the raised threshold applies instead. An unranked Discipline outranks none and is outranked by none.
4. **Decisions are respected.** A rule is not evaluated again for a target once the Athlete has accepted one of its Adjustments there. A proposal the Athlete rejected is never proposed again.

## Levers and cut sizes

| Lever | Effect on each affected exercise | Founder's default | Example |
|---|---|---|---|
| Cut volume | Keeps `max(1, ⌊sets × (1 − cut)⌋)` sets | cut = ⅓ | 3 → 2, 4 → 2, 2 → 1, 1 → 1 |
| Cut intensity, RIR target | Adds repetitions in reserve | +2 RIR | 2 RIR → 4 RIR |
| Cut intensity, % 1RM target | Removes a share of the load | −10 % | 80 % → 72 % |
| Exchange | Swaps Session type and Prescription with a later Session of the same week. Days and times stay put | Lower body only | Thu Full Body ↔ Sat Upper |

The volume cut floors the sets that remain, so with the default 4 sets become 2. That reading of "−⅓ sets (floor, min 1)" was decided in [#11](https://github.com/DavidSilvente/athlete-engine/issues/11) over removing ⌊sets × ⅓⌋ (which would give 4 → 3), and a test pins it. A cut that would change no exercise produces no proposal (also #11). Which Levers each demand axis allows is a Rule setting. The founder's defaults are cut intensity for systemic, exchange and cut volume for lower body, and cut volume for upper body/impact.

## R1: Lower-body clash

| | |
|---|---|
| **Trigger** | A hard Session with high lower-body demand, followed by a target with high lower-body demand |
| **Proposes** | 1. An exchange with the first later Session of the same week whose content has low lower-body demand. 2. Otherwise, cut the volume of the target's lower-body exercises |
| **Exchange partner** | Later in the same week, up to Sunday. Not Fixed, not Skipped, not already exchanged, and not claimed by an earlier target in the same evaluation. A partner that was already cut may still be exchanged |
| **Rejections** | A rejected exchange ends exchanges for that target, with any partner, and frees the partner for other targets. A rejected volume cut ends R1 for that target |
| **Reason shown** | *"Boxing · Conditioning at effort 8 on Thu 09:00 loaded the lower body, and Gym · Full Body loads it too: exchange it with Gym · Upper on Sat."* or *"…: cut lower-body sets."* |
| **Settings** | Active, hard thresholds, look-back window, lower-body Levers, volume cut |

## R2: Upper-body/impact clash

| | |
|---|---|
| **Trigger** | A hard Session with high upper-body/impact demand, followed by a target with high upper-body/impact demand |
| **Proposes** | Cut the volume of the target's upper-body exercises. It never exchanges |
| **Reason shown** | *"Boxing · Sparring at effort 7 on Tue 19:00 loaded the upper body, and Gym · Upper loads it too: cut upper-body sets."* |
| **Settings** | Active, hard thresholds, look-back window, upper-body/impact Levers, volume cut |

## R3: Systemic

| | |
|---|---|
| **Trigger** | A hard Session with high systemic demand and effort at or above the systemic threshold. The target's own Demand profile does not matter |
| **Proposes** | Cut the intensity of every exercise in the target |
| **Reason shown** | *"Boxing · Conditioning at effort 8 on Thu 09:00 was systemically hard: cut the intensity of Gym · Full Body."* |
| **Settings** | Active, hard thresholds, systemic threshold, look-back window, systemic Levers, intensity cut |

Both the hard and the systemic thresholds apply, so with the founder's defaults R3 needs effort 8 or more.

## Evidence behind each choice

| Choice | Value | Label | Basis |
|---|---|---|---|
| Separate hard Sessions of different modes (basis of R1 and R2) | — | **Validated** for concurrent training in general | Pairing at 0 h impairs strength gains more than spacing of 6–24 h ([Robineau 2016](https://pubmed.ncbi.nlm.nih.gov/25546450/); [Petré 2021](https://doi.org/10.1007/s40279-021-01426-9); [Schumann 2022](https://doi.org/10.1007/s40279-021-01587-7)). Applying it to strength + boxing is extrapolation; no boxing-specific meta-analysis exists |
| Look-back window | 24 h | **Founder's hypothesis** within a Validated range | The evidence supports spacing of at least 6 h, ideally about 24 h. Robineau found lower strength gains at 0 h than at 6 h or 24 h, but did not show 24 h beating 6 h for strength |
| Three demand axes (systemic, lower body, upper body/impact) | — | **Plausible** | The research note recommends tracking at least these three channels. No validated multi-channel model exists for strength + boxing |
| Raised threshold under Discipline priority | 8 instead of 7 | **Plausible** in principle; the value is a **Founder's hypothesis** | No RCT on priority-based auto-adjustment was found |
| Exchange Session types within the week (R1) | — | **Speculative** | The closest entry, readiness-driven swapping of Session types, is untested |
| Upper-body/impact load from sparring (R2) | — | **Speculative** | No validated load metric for contact or head impact was found |
| Hard and systemic effort thresholds | CR-10 ≥ 7, ≥ 8 | **Founder's hypothesis** | The sRPE scale is valid in resistance training and boxing ([Haddad 2017](https://doi.org/10.3389/fnins.2017.00612); [Uchida 2014](https://www.jssm.org/jssm-13-59.xml-abst)), but those studies validate the scale, not a cut-off |
| Cut sizes | −⅓ sets, +2 RIR, −10 % load | **Founder's hypothesis** | The research note has no entry on cutting volume versus intensity |
| Levers per axis | See defaults above | **Founder's hypothesis** | Set in PRD #1 without a cited source |

The structure of the rules rests on Validated and Plausible evidence. The numbers inside them are hypotheses. That is why every number is a Rule setting, and why each proposal shows its reason, so the Athlete can reject it.

## Not rules

Two features change or inform a Session without being Adjustment rules. Neither produces an Adjustment.

- **Accumulation notice** (`Accumulation`). It is shown on an upcoming Session when the Athlete logged at least two hard Sessions on one of its high-demand areas in the previous seven days. It is informational only and never changes the Plan.
- **Manual set reduction** (`ManualReduction`). The Athlete removes one set from one exercise for one occurrence, leaving at least one set. The rules evaluate the content after the reduction.

## Known gaps

- **R1's javadoc is out of date.** It says neither the target nor the partner may already be changed by an accepted Adjustment. The code only blocks Sessions that were already exchanged; cuts do not prevent an exchange.
- **The look-back window's upper bound.** `AdjustmentEngine`'s javadoc says the window ends at the target's start. In practice only Sessions that started before now count. The result is the same, because nothing can be logged between now and a target that has not started yet.
- **No number has been tested against outcomes.** Checking the thresholds and cut sizes against the founder's logged data is planned in [`docs/validation.md`](roadmap.md#phase-2--make-it-defensible).
