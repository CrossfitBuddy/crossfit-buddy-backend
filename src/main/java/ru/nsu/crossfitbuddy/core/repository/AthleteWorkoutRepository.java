package ru.nsu.crossfitbuddy.core.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkoutStatus;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AthleteWorkoutRepository extends JpaRepository<AthleteWorkout, UUID> {
    Optional<AthleteWorkout> findByWorkout_IdAndAthlete_Id(
            UUID workoutId,
            UUID athleteId
    );
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AthleteWorkout> findLockedByWorkout_IdAndAthlete_Id(UUID workoutId, UUID athleteId);

    boolean existsByAthlete_IdAndStatus(
            UUID athleteId,
            AthleteWorkoutStatus status
    );

    List<AthleteWorkout> findAllByAthlete_IdAndWorkout_IdIn(
            UUID athleteId,
            Collection<UUID> workoutIds
    );
}
