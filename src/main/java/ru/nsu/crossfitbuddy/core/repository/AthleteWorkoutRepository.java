package ru.nsu.crossfitbuddy.core.repository;

import org.springframework.data.jpa.repository.JpaRepository;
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
    boolean existsByAthlete_IdAndStatus(
            UUID athleteId,
            AthleteWorkoutStatus status
    );

    List<AthleteWorkout> findAllByAthlete_IdAndWorkout_IdIn(
            UUID athleteId,
            Collection<UUID> workoutIds
    );

    List<AthleteWorkout> findAllByWorkout_IdAndAthlete_IdIn(UUID workoutId, List<UUID> athleteIds);

    List<AthleteWorkout> findAllByWorkout_SourceWorkout_IdAndAthlete_Id(UUID sourceWorkoutId, UUID athleteId);

    List<AthleteWorkout> findAllByWorkout_SourceWorkout_Id(UUID sourceWorkoutId);

    List<AthleteWorkout> findAllByWorkout_Id(UUID workoutId);
}
