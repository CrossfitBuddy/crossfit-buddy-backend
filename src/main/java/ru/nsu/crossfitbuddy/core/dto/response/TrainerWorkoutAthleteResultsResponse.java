package ru.nsu.crossfitbuddy.core.dto.response;

import java.util.List;
import java.util.UUID;

public record TrainerWorkoutAthleteResultsResponse(
        UUID workoutId,
        String workoutName,
        UUID athleteId,
        String athleteName,
        List<TrainerStageResultDto> stages
) {}