package ru.nsu.crossfitbuddy.core.dto.request;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record EquipmentValueDTO(
    @NotNull(message = "необходимо указать id инвентары") UUID equipmentId,
    @NotNull(message = "необходимо указать list propertyValues") List<PropertyValueDTO> propertyValues) {
}
