ALTER TABLE athlete_workout
    DROP CONSTRAINT athlete_workout_workout_id_fkey,
    ADD CONSTRAINT athlete_workout_workout_id_fkey
        FOREIGN KEY (workout_id)
        REFERENCES workout(id)
        ON DELETE CASCADE;