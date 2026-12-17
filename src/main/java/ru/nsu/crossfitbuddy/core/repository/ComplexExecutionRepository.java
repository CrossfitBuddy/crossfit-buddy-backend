package ru.nsu.crossfitbuddy.core.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.crossfitbuddy.core.entity.ComplexExecution;

import java.util.List;
import java.util.UUID;

public interface ComplexExecutionRepository extends JpaRepository<ComplexExecution, UUID> {
    void deleteByAthleteWorkout_Id(UUID instanceId);

    @EntityGraph(attributePaths = "complex")
    List<ComplexExecution> findAllByAthleteWorkout_IdOrderByPositionAsc(
            UUID instanceId
    );

    List<ComplexExecution> findAllByAthleteWorkout_Id(UUID athleteWorkoutId);
}
