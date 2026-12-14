package ru.nsu.crossfitbuddy.core.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.ComplexExecution;

import java.util.List;
import java.util.UUID;

public interface ComplexRepository extends JpaRepository<Complex, UUID> {
    List<Complex> findAllByWorkout_IdOrderByPositionAsc(
            UUID workoutId
    );
}
