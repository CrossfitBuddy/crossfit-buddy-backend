package ru.nsu.crossfitbuddy.core.dto.request;

import java.util.UUID;

import ru.nsu.crossfitbuddy.core.dto.request.exercises.EquipmentPropertiesRequest;

public record PropertyValueDTO(
    UUID propertyId,
    double value) {
}
