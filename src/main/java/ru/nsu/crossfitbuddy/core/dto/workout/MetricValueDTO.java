package ru.nsu.crossfitbuddy.core.dto.workout;

import java.util.UUID;

public record MetricValueDTO(
    // Id самой MetricValue, добавил заранее, если потом нужно будет редактировать
    // уже созданные MetricValue
    UUID id,

    // Id метрики значение которой заполняетсяё
    UUID metricId,

    double value) {
}
