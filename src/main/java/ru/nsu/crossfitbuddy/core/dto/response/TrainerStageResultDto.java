package ru.nsu.crossfitbuddy.core.dto.response;

import java.util.UUID;

public record TrainerStageResultDto(
        UUID complexId,
        String stageName,
        String format, // AMRAP, FOR_TIME, EMOM, TABATA, FREE
        String status,
        WorkoutComplexResultResponse result
) {}