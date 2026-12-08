package ru.nsu.crossfitbuddy.core.dto.response;

import java.util.UUID;

public record WorkoutComplexResultResponse(
        UUID complexExecutionId,
        UUID complexId,
        int position,

        // AMRAP
        Integer completedRounds,
        Integer additionalReps,
        Boolean rx,

        // For Time
        Integer elapsedSeconds,

        // EMOM
        Integer completedMinutes,

        // TABATA
        Integer totalReps
) {}