package ru.nsu.crossfitbuddy.core.dto.response;

import ru.nsu.crossfitbuddy.core.entity.Gender;

import java.util.UUID;

public record TrainerAthleteResultDto(
        UUID athleteId,
        String athleteName,
        Gender gender,
        Integer age,
        String status,
        WorkoutComplexResultResponse result
) {}