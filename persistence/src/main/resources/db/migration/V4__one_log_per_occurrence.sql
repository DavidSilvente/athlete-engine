-- A Session occurrence is logged at most once: one log per Athlete, planned Session id and day of
-- its start. The repositories already serialise per occurrence (an advisory lock, then a check);
-- this index is the backstop for any write that bypasses them. Unplanned sessions stay unlimited.
create unique index logged_session_one_per_occurrence
  on logged_session (athlete_id, planned_session_id, (started_at::date))
  where planned_session_id is not null;
