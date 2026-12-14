CREATE TABLE property_value (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    property_id UUID REFERENCES exercise_equipment_property(id),
    value DOUBLE PRECISION NOT NULL,
    equipment_value_id UUID REFERENCES equipment_value(id) 
);
