CREATE TABLE workout_result (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_workout_id UUID NOT NULL UNIQUE REFERENCES athlete_workout(id),
    athlete_id UUID NOT NULL REFERENCES user_account(id),
    status VARCHAR(30) NOT NULL,
    comment TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_workout_result_status
        CHECK (status IN ('DRAFT', 'COMPLETED'))
);