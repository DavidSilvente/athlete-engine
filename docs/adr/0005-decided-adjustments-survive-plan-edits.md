# Decided Adjustments survive Plan edits and lapse when their occurrence leaves the Plan

A Decided Adjustment identifies its Session occurrence by the Session's id and the date, never by a snapshot of the planned Session, and it outlives any edit of the Plan. The engine re-applies accepted Adjustments over the occurrence's current content: cuts as operations (Body region and size, or intensity size) on the current Prescription, exchanges by swapping the two occurrences' current Plan content, whatever their Session types have become. Rejections keep blocking the same Adjustment on that occurrence. A decision whose occurrence is no longer a non-fixed occurrence of the Plan (the Session was removed, moved to another day, or became Fixed), or lies outside the evaluated span, is ignored rather than rejected as invalid input, so the caller can pass every stored decision without filtering or cleaning up after Plan edits.

## Considered options

- **The caller clears affected decisions on every Plan edit**: simpler for the engine, but a cleared rejection would be proposed again, an accepted cut would vanish without the Athlete deciding so, and acceptance statistics would lose data.
- **Invalidate an accepted Adjustment when its Session changes**: rejected because the engine never second-guesses the Athlete's decisions, and it would need to know when each Session was edited.

## Consequences

- Persistence stores, per decision, the Session id, the date, the rule, the Lever, the operation (and the partner's Session id and date for an exchange) and acceptance order. Acceptance order is the order the decisions were stored in, not the time each one records. The proposal (reason, proposed Prescription), as the engine makes it when the Athlete decides (ADR 0008), is stored as history only; the engine never derives Effective content from it.
- A Session in the Plan keeps its id through every edit; only removing it ends its identity. The Plan editor must preserve ids.
- A rejected Adjustment lapses only when its target does. What it blocks is decided on the target (a rejected exchange ends every exchange of that occurrence, #27), so its partner leaving the Plan must not reopen exchanges of the target.
- Plan edits never rewrite past weeks (ADR 0006), so a removed or moved Session leaves the Plan only for occurrences after the edit; earlier occurrences keep their decisions.
- ADR 0006 refines exchanges: each side takes the partner's content from the Plan as it was at its own start, not the current one, and the exchange applies to each side on its own. A side keeps it while the Plan as it was at its start has the partner as a non-fixed Session on the partner's day; otherwise it lapses for that side only. So a side that already started keeps the content it took when its partner is later removed, moved or made Fixed, while a side that had not started gets its own content back.
