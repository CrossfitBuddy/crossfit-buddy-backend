package ru.nsu.crossfitbuddy.core.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ru.nsu.crossfitbuddy.core.entity.ExercisesMetrics;

public interface ExerciseMetricRepository extends JpaRepository<ExercisesMetrics, UUID> {}
