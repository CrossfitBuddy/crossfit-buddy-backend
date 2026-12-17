package ru.nsu.crossfitbuddy.core.dto.response;

import java.util.UUID;

public record TrainerAthleteResultDto(
        UUID athleteId,
        String athleteName,
        String status,
        WorkoutComplexResultResponse result
) {}