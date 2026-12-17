package ru.nsu.crossfitbuddy.core.dto.response;

import java.util.List;
import java.util.UUID;

public record TrainerComplexResultsResponse(
        UUID workoutId,
        String workoutName,
        UUID complexId,
        String stageName,
        String format,
        List<TrainerAthleteResultDto> athletes
) {}