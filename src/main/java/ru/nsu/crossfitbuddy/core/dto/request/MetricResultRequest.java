package ru.nsu.crossfitbuddy.core.dto.request;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record MetricResultRequest(@NotNull UUID metricId, @NotNull BigDecimal value) {}
