alter table workout
    add column source_workout_id uuid references workout(id);

create index idx_workout_source on workout(source_workout_id);
