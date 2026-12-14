CREATE TABLE athlete_complex_execution (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_workout_id UUID NOT NULL REFERENCES athlete_workout(id) ON DELETE CASCADE,
    complex_id  UUID NOT NULL REFERENCES complex(id),
    position    INTEGER NOT NULL,
    status      VARCHAR(30) NOT NULL, -- PENDING | IN_PROGRESS | COMPLETED
    started_at  TIMESTAMPTZ,
    stopped_at  TIMESTAMPTZ,
    duration_seconds INTEGER,

    CONSTRAINT uq_execution_athlete_workout_complex UNIQUE (athlete_workout_id, complex_id)
);