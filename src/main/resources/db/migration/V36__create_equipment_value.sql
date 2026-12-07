CREATE TABLE equipment_value (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    equipment_id UUID REFERENCES exercise_equipment(id) ON DELETE CASCADE,
    round_exercises_id UUID 
);
