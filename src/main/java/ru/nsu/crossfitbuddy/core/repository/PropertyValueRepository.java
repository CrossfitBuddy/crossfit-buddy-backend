package ru.nsu.crossfitbuddy.core.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ru.nsu.crossfitbuddy.core.entity.PropertyValue;

public interface PropertyValueRepository extends JpaRepository<PropertyValue, UUID> {
}
