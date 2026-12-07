package ru.nsu.crossfitbuddy.core.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ru.nsu.crossfitbuddy.core.entity.MetricValue;

public interface MetricValueRepository extends JpaRepository<MetricValue, UUID> {
}
