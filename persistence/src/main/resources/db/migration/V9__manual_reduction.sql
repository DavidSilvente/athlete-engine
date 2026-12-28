create table manual_reduction (
    athlete_id uuid not null references athlete (id),
    planned_session_id text not null,
    date date not null,
    choice text not null,
    primary key (athlete_id, planned_session_id, date)
);
