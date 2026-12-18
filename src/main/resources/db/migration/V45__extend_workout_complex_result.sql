alter table workout_complex_result
    add column elapsed_seconds integer check (elapsed_seconds >= 0),
    add column performed boolean not null default false,
    add column round_scores jsonb not null default '[]'::jsonb;
