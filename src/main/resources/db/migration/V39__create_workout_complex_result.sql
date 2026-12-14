CREATE TABLE workout_complex_result (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workout_result_id UUID NOT NULL REFERENCES workout_result(id) ON DELETE CASCADE,
    complex_execution_id UUID NOT NULL UNIQUE REFERENCES athlete_complex_execution(id) ON DELETE CASCADE,
    performed_as_prescribed BOOLEAN,
    completed_rounds INTEGER,
    additional_reps INTEGER,
    completed_minutes INTEGER,
    total_reps INTEGER,

    CONSTRAINT chk_rounds
        CHECK (completed_rounds IS NULL OR completed_rounds >= 0),

    CONSTRAINT chk_additional_reps
        CHECK (additional_reps IS NULL OR additional_reps >= 0),

    CONSTRAINT chk_completed_minutes
        CHECK (completed_minutes IS NULL OR completed_minutes >= 0),

    CONSTRAINT chk_total_reps
        CHECK (total_reps IS NULL OR total_reps >= 0)
);
