-- An Athlete logs at most one Unplanned session per start, to the minute: another one with the
-- same start is the same Session logged again. The Logbook checks first; this index is the
-- backstop for concurrent requests that both pass that check. Logs of planned Session occurrences
-- start when the occurrence was planned, so they never conflict with an Unplanned session.
-- Fails if two Unplanned sessions of an Athlete already start in the same minute.
-- This replaces V4's "Unplanned sessions stay unlimited": they are limited to one per minute now.
create unique index logged_session_one_unplanned_per_minute
  on logged_session (athlete_id, date_trunc('minute', started_at))
  where planned_session_id is null;
