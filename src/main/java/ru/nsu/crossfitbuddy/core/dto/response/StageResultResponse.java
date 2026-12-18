package ru.nsu.crossfitbuddy.core.dto.response;

import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.WorkoutComplexResult;

import java.util.List;
import java.util.UUID;

public record StageResultResponse(
    UUID complexId, ComplexFormatType format, Integer elapsedSeconds,
    Integer completedRounds, Integer additionalRepetitions,
    Boolean rx, Integer completedMinutes, Integer totalRepetitions,
    List<WorkoutComplexResult.RoundScore> rounds
) {}
