-- The seeded Disciplines and Session types take Spanish names, as the rest of the app (ADR 0010).
-- Names the Athlete added stay as they are, and so does a seeded one whose translation is already
-- taken. Exercise names stay in English. Everything but manual_reduction refers to them by id.

create temporary table name_before on commit drop as
select t.id as session_type_id, d.name as discipline, t.name as session_type
from session_type t
join discipline d on d.id = t.discipline_id;

update session_type t
set name = n.spanish
from (values ('Boxing', 'Technique',         'Técnica'),
             ('Boxing', 'Conditioning',      'Acondicionamiento'),
             ('Gym',    'Upper (aesthetic)', 'Torso (estético)'),
             ('Gym',    'Upper',             'Torso'),
             ('Gym',    'Full Body',         'Torso y pierna'),
             ('Gym',    'Lower',             'Pierna'))
       as n (discipline, english, spanish),
     discipline d
where d.id = t.discipline_id
  and d.name = n.discipline
  and t.name = n.english
  and not exists (
    select from session_type taken
    where taken.discipline_id = t.discipline_id and lower(taken.name) = lower(n.spanish));

update discipline d
set name = n.spanish
from (values ('Boxing', 'Boxeo'), ('Gym', 'Gimnasio')) as n (english, spanish)
where d.name = n.english
  and not exists (
    select from discipline taken
    where taken.athlete_id = d.athlete_id and lower(taken.name) = lower(n.spanish));

-- A removed set is stored as "<decisions>:<base64url of its fields>", compared whole with what the
-- engine writes now (ManualReduction). Its first fields, each ended by a zero byte, are the planned
-- Session, the date, the Discipline and the Session type.
with renamed as (
  select d.athlete_id,
         convert_to(b.discipline, 'UTF8') || '\x00' || convert_to(b.session_type, 'UTF8') || '\x00'
           as before,
         convert_to(d.name, 'UTF8') || '\x00' || convert_to(t.name, 'UTF8') || '\x00' as after
  from name_before b
  join session_type t on t.id = b.session_type_id
  join discipline d on d.id = t.discipline_id
  where (b.discipline, b.session_type) <> (d.name, t.name)
),
removed as (
  select athlete_id, planned_session_id, date,
         split_part(choice, ':', 1) as decisions,
         decode(translate(split_part(choice, ':', 2), '-_', '+/'), 'base64') as fields,
         convert_to(planned_session_id, 'UTF8') || '\x00'
           || convert_to(to_char(date, 'YYYY-MM-DD'), 'UTF8') || '\x00' as occurrence
  from manual_reduction
)
update manual_reduction m
set choice = r.decisions || ':' || translate(
      encode(
        r.occurrence || n.after
          || substring(r.fields from length(r.occurrence || n.before) + 1),
        'base64'),
      E'+/\n', '-_')
from removed r
join renamed n
  on n.athlete_id = r.athlete_id
  and substring(r.fields from 1 for length(r.occurrence || n.before)) = r.occurrence || n.before
where (m.athlete_id, m.planned_session_id, m.date)
  = (r.athlete_id, r.planned_session_id, r.date);
