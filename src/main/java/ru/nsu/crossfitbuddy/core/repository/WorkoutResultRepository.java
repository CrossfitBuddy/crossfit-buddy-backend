package ru.nsu.crossfitbuddy.core.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResult;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResultStatus;

import java.util.Optional;
import java.util.UUID;

public interface WorkoutResultRepository
        extends JpaRepository<WorkoutResult, UUID> {

    Optional<WorkoutResult> findByAthleteWorkout_Id(
            UUID athleteWorkoutId
    );

    void deleteByAthleteWorkout_IdAndStatus(
            UUID athleteWorkoutId,
            WorkoutResultStatus status
    );
}