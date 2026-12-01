package ru.nsu.crossfitbuddy.core.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutInstanceStatus;

import java.util.Optional;
import java.util.UUID;

public interface AthleteWorkoutRepository extends JpaRepository<AthleteWorkout, UUID> {
    Optional<AthleteWorkout> findByWorkout_IdAndAthlete_Id(
            UUID workoutId,
            UUID athleteId
    );
    boolean existsByAthlete_IdAndStatus(
            UUID athleteId,
            WorkoutInstanceStatus status
    );
}
