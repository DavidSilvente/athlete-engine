-- The founder's data from PRD #1: Disciplines, the seven Session types and their Demand
-- profiles, the weekly Plan (from Monday 2026-12-14) with placeholder Prescriptions for the four
-- gym Sessions, and default Rule settings. No Discipline priority, so the reference scenario's
-- hard threshold of 7 applies. Times, durations and exercises are placeholders to edit later.

insert into athlete (id, name) values ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'Founder');

insert into discipline (athlete_id, name)
values ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'Boxing'),
       ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'Gym');

insert into session_type (discipline_id, name, systemic, lower_body, upper_body_impact)
select d.id, t.name, t.systemic, t.lower_body, t.upper_body_impact
from (values ('Boxing', 'Technique',       'LOW',    'LOW',    'MEDIUM'),
             ('Boxing', 'Sparring',        'HIGH',   'MEDIUM', 'HIGH'),
             ('Boxing', 'Conditioning',    'HIGH',   'HIGH',   'MEDIUM'),
             ('Gym',    'Upper (aesthetic)', 'LOW',  'LOW',    'HIGH'),
             ('Gym',    'Upper',           'MEDIUM', 'LOW',    'HIGH'),
             ('Gym',    'Full Body',       'MEDIUM', 'HIGH',   'MEDIUM'),
             ('Gym',    'Lower',           'MEDIUM', 'HIGH',   'LOW'))
       as t (discipline, name, systemic, lower_body, upper_body_impact)
join discipline d
  on d.name = t.discipline and d.athlete_id = '7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001';

insert into plan_version (athlete_id, applies_from)
values ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', '2026-12-14 00:00');

-- Boxing at 9:00 is Fixed; its Session type is logged afterwards.
insert into planned_session
  (plan_version_id, session_id, position, day, start_time, duration_minutes, discipline_id, session_type_id)
select v.id, s.session_id, s.position, s.day, s.start_time::time, s.duration_minutes, d.id, t.id
from (values ('mon-boxing',          0, 'MONDAY',    '09:00', 60, 'Boxing', null),
             ('tue-boxing',          1, 'TUESDAY',   '09:00', 60, 'Boxing', null),
             ('tue-upper-aesthetic', 2, 'TUESDAY',   '17:00', 75, 'Gym',    'Upper (aesthetic)'),
             ('thu-boxing',          3, 'THURSDAY',  '09:00', 60, 'Boxing', null),
             ('thu-full-body',       4, 'THURSDAY',  '17:00', 75, 'Gym',    'Full Body'),
             ('fri-boxing',          5, 'FRIDAY',    '09:00', 60, 'Boxing', null),
             ('sat-upper',           6, 'SATURDAY',  '10:00', 75, 'Gym',    'Upper'),
             ('sun-lower',           7, 'SUNDAY',    '10:00', 75, 'Gym',    'Lower'))
       as s (session_id, position, day, start_time, duration_minutes, discipline, session_type)
join plan_version v on v.athlete_id = '7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001'
join discipline d on d.athlete_id = v.athlete_id and d.name = s.discipline
left join session_type t on t.discipline_id = d.id and t.name = s.session_type;

insert into prescribed_exercise
  (plan_version_id, session_id, position, name, body_region, sets, reps_in_reserve,
   percent_of_one_rep_max)
select v.id, e.session_id, e.position, e.name, e.body_region, e.sets, e.rir, e.percent
from (values ('tue-upper-aesthetic', 0, 'Incline dumbbell press', 'UPPER_BODY', 3, 2,    null),
             ('tue-upper-aesthetic', 1, 'Lat pulldown',           'UPPER_BODY', 3, 2,    null),
             ('tue-upper-aesthetic', 2, 'Lateral raise',          'UPPER_BODY', 3, 1,    null),
             ('tue-upper-aesthetic', 3, 'Cable curl',             'UPPER_BODY', 3, 1,    null),
             ('thu-full-body',       0, 'Back squat',             'LOWER_BODY', 4, null, 80.0),
             ('thu-full-body',       1, 'Romanian deadlift',      'LOWER_BODY', 3, 2,    null),
             ('thu-full-body',       2, 'Bench press',            'UPPER_BODY', 3, null, 75.0),
             ('thu-full-body',       3, 'Barbell row',            'UPPER_BODY', 3, 2,    null),
             ('sat-upper',           0, 'Bench press',            'UPPER_BODY', 4, null, 80.0),
             ('sat-upper',           1, 'Barbell row',            'UPPER_BODY', 4, 2,    null),
             ('sat-upper',           2, 'Overhead press',         'UPPER_BODY', 3, 2,    null),
             ('sat-upper',           3, 'Pull-up',                'UPPER_BODY', 3, 2,    null),
             ('sun-lower',           0, 'Back squat',             'LOWER_BODY', 4, null, 80.0),
             ('sun-lower',           1, 'Romanian deadlift',      'LOWER_BODY', 3, 2,    null),
             ('sun-lower',           2, 'Leg press',              'LOWER_BODY', 3, 2,    null),
             ('sun-lower',           3, 'Standing calf raise',    'LOWER_BODY', 3, 1,    null))
       as e (session_id, position, name, body_region, sets, rir, percent)
join plan_version v on v.athlete_id = '7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001';

-- RuleSettings.founderDefaults(): all rules, hard at 7 (8 under Discipline priority), R3 at 8,
-- 24 h look-back, cut volume by 1/3, cut intensity by +2 RIR or 1/10 of the load.
insert into rule_settings
values ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 7, 8, 8, 24 * 60, 1, 3, 2, 1, 10);

insert into active_rule (athlete_id, rule)
values ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'R1_LOWER_BODY_CLASH'),
       ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'R2_UPPER_BODY_CLASH'),
       ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'R3_SYSTEMIC');

insert into allowed_lever (athlete_id, axis, lever)
values ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'SYSTEMIC', 'CUT_INTENSITY'),
       ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'LOWER_BODY', 'EXCHANGE'),
       ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'LOWER_BODY', 'CUT_VOLUME'),
       ('7c1f6a52-3b0e-4d8a-9f5e-2a64c1b0d001', 'UPPER_BODY_IMPACT', 'CUT_VOLUME');
