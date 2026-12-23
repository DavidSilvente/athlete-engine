-- Discipline names are unique per Athlete, and Session type names per Discipline, ignoring case:
-- naming one again in another case means the existing one. Fails if names differing only in case
-- already exist.

alter table discipline drop constraint discipline_athlete_id_name_key;
create unique index discipline_name_ignoring_case on discipline (athlete_id, lower(name));

alter table session_type drop constraint session_type_discipline_id_name_key;
create unique index session_type_name_ignoring_case on session_type (discipline_id, lower(name));
