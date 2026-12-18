package ru.nsu.crossfitbuddy.core.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record WorkoutExecutionResponse(
        UUID instanceId,
        UUID workoutId,
        String status, // NEW | IN_PROGRESS | DONE
        Instant startedAt,
        Instant completedAt,
        UUID currentComplexId,
        boolean executionFinished,
        List<ComplexExecutionResponse> complexes,
        WorkoutResultDraftResponse draft
) {}
