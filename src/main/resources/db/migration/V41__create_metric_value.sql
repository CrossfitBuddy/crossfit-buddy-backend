CREATE TABLE metric_value (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    metric_id UUID REFERENCES exercise_metric(id),
    value DOUBLE PRECISION NOT NULL,
    round_exercises_id UUID REFERENCES round_exercise(id) ON DELETE CASCADE 
);
