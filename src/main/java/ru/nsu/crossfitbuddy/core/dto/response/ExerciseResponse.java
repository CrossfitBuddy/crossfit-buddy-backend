package ru.nsu.crossfitbuddy.core.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import ru.nsu.crossfitbuddy.core.dto.request.EquipmentValueDTO;
import ru.nsu.crossfitbuddy.core.dto.workout.MetricValueDTO;
import ru.nsu.crossfitbuddy.core.entity.EquipmentValue;

public record ExerciseResponse(
    UUID id,
    String name,
    int position,
    Integer repetitions,
    List<EquipmentValueDTO> equipmentValues,
    List<MetricValueDTO> metricValues,
    String notes,
    UUID roundExerciseId) {
}
