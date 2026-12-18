package ru.nsu.crossfitbuddy.core.dto.response;

import ru.nsu.crossfitbuddy.core.entity.AthleteWorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResultStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record WorkoutResultResponse(
    UUID executionId,
    UUID resultId,
    AthleteWorkoutStatus executionStatus,
    WorkoutResultStatus status,
    Instant startedAt,
    Instant completedAt,
    List<StageResultResponse> stages,
    String comment
) {
}
