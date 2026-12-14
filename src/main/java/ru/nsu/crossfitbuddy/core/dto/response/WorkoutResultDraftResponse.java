package ru.nsu.crossfitbuddy.core.dto.response;

import java.util.List;
import java.util.UUID;

public record WorkoutResultDraftResponse(
        UUID resultId,
        String status,
        String comment,
        List<WorkoutComplexResultResponse> complexes
) {}