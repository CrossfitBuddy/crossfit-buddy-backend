package ru.nsu.crossfitbuddy.core.dto.workout;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record MetricValueDTO(
    // Id самой MetricValue, добавил заранее, если потом нужно будет редактировать
    // уже созданные MetricValue
    UUID id,

    // Id метрики значение которой заполняетсяё
    @NotNull(message = "Необходимо указать id метрики") UUID metricId,

    @NotNull(message = "Необходимо указать значение") double value) {
}
