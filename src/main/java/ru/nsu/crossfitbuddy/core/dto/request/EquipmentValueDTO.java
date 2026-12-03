package ru.nsu.crossfitbuddy.core.dto.request;

import java.util.List;
import java.util.UUID;

public record EquipmentValueDTO(
    UUID equipmentId,
    List<PropertyValueDTO> propertyValues) {
}
