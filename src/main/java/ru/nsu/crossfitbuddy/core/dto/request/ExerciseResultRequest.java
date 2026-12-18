package ru.nsu.crossfitbuddy.core.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ExerciseResultRequest(
    @NotNull UUID roundExerciseId,
    @NotNull List<@NotNull @Valid MetricResultRequest> metricValues
) {}
