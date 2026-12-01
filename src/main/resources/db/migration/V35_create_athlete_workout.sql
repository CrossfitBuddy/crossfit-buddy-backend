CREATE TABLE athlete_workout (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workout_id  UUID NOT NULL REFERENCES workout(id),
    athlete_id  UUID NOT NULL REFERENCES user_account(id),
    status      VARCHAR(30) NOT NULL, -- NEW | IN_PROGRESS | DONE
    started_at  TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
);

ADD CONSTRAINT uq_athlete_workout_workout_athlete UNIQUE (workout_id, athlete_id);

CREATE INDEX idx_athlete_workout_status ON athlete_workout(athlete_id, status);
