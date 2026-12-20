package ru.nsu.crossfitbuddy.core.dto.response;

import ru.nsu.crossfitbuddy.core.entity.WorkoutComplexResult.RoundScore;

import java.util.List;
import java.util.UUID;

public record WorkoutComplexResultResponse(
        UUID complexExecutionId,
        UUID complexId,
        int position,
        Boolean performedAsPrescribed,

        // AMRAP
        Integer completedRounds,
        Integer additionalReps,

        // For Time
        Integer elapsedSeconds,

        // EMOM
        Integer completedMinutes,

        // TABATA
        Integer totalReps,
        List<RoundScore> rounds
) {}
