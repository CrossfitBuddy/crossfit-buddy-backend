package ru.nsu.crossfitbuddy.core.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import ru.nsu.crossfitbuddy.core.dto.request.exercises.EquipmentPropertiesRequest;

public record PropertyValueDTO(
    @NotNull UUID propertyId,
    @NotNull(message = "Необходимо значение") double value) {
}
