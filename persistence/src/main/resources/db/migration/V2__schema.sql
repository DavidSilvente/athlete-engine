-- The domain of PRD #1, multi-Athlete ready: everything an Athlete owns hangs off athlete.id.
-- Enum-like columns hold the engine's enum names.

create domain demand_level as text check (value in ('LOW', 'MEDIUM', 'HIGH'));
create domain day_of_week as text
  check (value in ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'));
create domain adjustment_rule as text
  check (value in ('R1_LOWER_BODY_CLASH', 'R2_UPPER_BODY_CLASH', 'R3_SYSTEMIC'));
create domain lever as text check (value in ('CUT_VOLUME', 'CUT_INTENSITY', 'EXCHANGE'));
create domain body_region as text check (value in ('LOWER_BODY', 'UPPER_BODY'));
create domain effort as integer check (value between 0 and 10);

create table athlete (
  id   uuid primary key default gen_random_uuid(),
  name text not null
);

-- priority_rank is the Discipline priority, 1 highest; null leaves the Discipline unranked.
create table discipline (
  id            bigint generated always as identity primary key,
  athlete_id    uuid not null references athlete,
  name          text not null,
  priority_rank integer check (priority_rank >= 1),
  unique (athlete_id, name),
  unique (athlete_id, priority_rank)
);

-- A Session type and its Demand profile.
create table session_type (
  id                bigint generated always as identity primary key,
  discipline_id     bigint not null references discipline,
  name              text not null,
  systemic          demand_level not null,
  lower_body        demand_level not null,
  upper_body_impact demand_level not null,
  unique (discipline_id, name),
  unique (discipline_id, id)
);

-- One version of the Plan, in force from applies_from until the next one (ADR 0006).
create table plan_version (
  id           bigint generated always as identity primary key,
  athlete_id   uuid not null references athlete,
  applies_from timestamp not null,
  unique (athlete_id, applies_from)
);

-- A Session of one Plan version. session_id is stable across versions (ADR 0005); a Fixed session
-- has no Session type and no Prescription. position keeps the order the Plan lists them in.
create table planned_session (
  plan_version_id  bigint not null references plan_version on delete cascade,
  session_id       text not null,
  position         integer not null check (position >= 0),
  day              day_of_week not null,
  start_time       time not null,
  duration_minutes integer not null check (duration_minutes >= 1),
  discipline_id    bigint not null references discipline,
  session_type_id  bigint,
  primary key (plan_version_id, session_id),
  unique (plan_version_id, position),
  foreign key (discipline_id, session_type_id) references session_type (discipline_id, id)
);

-- The Prescription of a non-fixed planned Session, one row per exercise in order. The target
-- intensity is either reps in reserve or a percentage of the one-rep max.
create table prescribed_exercise (
  plan_version_id        bigint not null,
  session_id             text not null,
  position               integer not null check (position >= 0),
  name                   text not null,
  body_region            body_region not null,
  sets                   integer not null check (sets >= 1),
  reps_in_reserve        integer check (reps_in_reserve >= 0),
  percent_of_one_rep_max double precision
    check (percent_of_one_rep_max > 0 and percent_of_one_rep_max <= 100),
  primary key (plan_version_id, session_id, position),
  foreign key (plan_version_id, session_id) references planned_session on delete cascade,
  check ((reps_in_reserve is null) <> (percent_of_one_rep_max is null))
);

-- A Logged session; an Unplanned one has no planned_session_id.
create table logged_session (
  id                 bigint generated always as identity primary key,
  athlete_id         uuid not null references athlete,
  started_at         timestamp not null,
  minutes            integer not null check (minutes >= 1),
  session_type_id    bigint references session_type,
  effort             effort,
  planned_session_id text
);

create index logged_session_by_start on logged_session (athlete_id, started_at);

-- A Skipped session: its occurrence is a planned Session id and a date (ADR 0005, 0006).
create table skipped_session (
  athlete_id         uuid not null references athlete,
  planned_session_id text not null,
  date               date not null,
  primary key (athlete_id, planned_session_id, date)
);

-- An Adjustment, from proposal to decision. Its occurrences are a planned Session id and a date
-- (ADR 0005); the reason and proposed Prescription are the proposal as shown, history only.
-- Accepted ones apply in decided_at order, then id.
create table adjustment (
  id                     bigint generated always as identity primary key,
  athlete_id             uuid not null references athlete,
  status                 text not null check (status in ('PENDING', 'ACCEPTED', 'REJECTED')),
  rule                   adjustment_rule not null,
  lever                  lever not null,
  reason                 text not null,
  target_session_id      text not null,
  target_date            date not null,
  partner_session_id     text,
  partner_date           date,
  body_region            body_region,
  sets_cut_numerator     integer,
  sets_cut_denominator   integer,
  added_reps_in_reserve  integer,
  load_cut_numerator     integer,
  load_cut_denominator   integer,
  proposed_prescription  jsonb,
  proposed_at            timestamp not null,
  decided_at             timestamp,
  check ((status = 'PENDING') = (decided_at is null)),
  check ((lever = 'EXCHANGE') = (partner_session_id is not null and partner_date is not null)),
  check ((lever = 'EXCHANGE') = (proposed_prescription is null)),
  check ((lever = 'CUT_VOLUME') =
    (body_region is not null and sets_cut_numerator is not null
      and sets_cut_denominator is not null)),
  check ((lever = 'CUT_INTENSITY') =
    (added_reps_in_reserve is not null and load_cut_numerator is not null
      and load_cut_denominator is not null))
);

create index adjustment_by_target on adjustment (athlete_id, target_date);

-- Rule settings: one row per Athlete, plus its active rules and the Levers each axis allows.
create table rule_settings (
  athlete_id                     uuid primary key references athlete,
  hard_effort_threshold          effort not null,
  priority_hard_effort_threshold effort not null,
  systemic_effort_threshold      effort not null,
  look_back_window_minutes       integer not null
    check (look_back_window_minutes > 0 and look_back_window_minutes <= 7 * 24 * 60),
  sets_cut_numerator             integer not null,
  sets_cut_denominator           integer not null,
  added_reps_in_reserve          integer not null check (added_reps_in_reserve >= 1),
  load_cut_numerator             integer not null,
  load_cut_denominator           integer not null
);

create table active_rule (
  athlete_id uuid not null references rule_settings,
  rule       adjustment_rule not null,
  primary key (athlete_id, rule)
);

create table allowed_lever (
  athlete_id uuid not null references rule_settings,
  axis       text not null check (axis in ('SYSTEMIC', 'LOWER_BODY', 'UPPER_BODY_IMPACT')),
  lever      lever not null,
  primary key (athlete_id, axis, lever)
);
