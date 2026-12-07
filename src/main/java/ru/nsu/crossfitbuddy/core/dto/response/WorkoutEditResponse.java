package ru.nsu.crossfitbuddy.core.dto.response;

import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutStageRequest;

import java.time.OffsetDateTime;
import java.util.List;

public record WorkoutEditResponse(
        String name,
        String description,
        String coach,
        OffsetDateTime datetime,
        Integer durationSeconds,
        List<WorkoutStageRequest> stages
) {
}