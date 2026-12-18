package ru.nsu.crossfitbuddy.core.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;

import java.util.List;
import java.util.UUID;

public record WorkoutDetailsResponse(
    UUID id,
    String title,
    String description,
    WorkoutType type,
    WorkoutStatus status,
    Integer durationSec,
    List<ComplexResponse> complexes,
    List<WorkoutMaterialResponse> materials,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    AthleteWorkoutStatus instanceStatus,
    @JsonInclude(JsonInclude.Include.NON_NULL) WorkoutResultResponse result
){}
