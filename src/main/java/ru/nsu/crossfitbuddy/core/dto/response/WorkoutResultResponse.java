package ru.nsu.crossfitbuddy.core.dto.response;

import ru.nsu.crossfitbuddy.core.entity.*;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record WorkoutResultResponse(
    UUID executionId,
    UUID resultId,
    AthleteWorkoutStatus executionStatus,
    WorkoutResultStatus status,
    Instant startedAt,
    Instant completedAt,
    List<Stage> stages,
    String comment
) {
    public record Stage(UUID complexId, ComplexFormatType format, Integer elapsedSeconds,
                        Integer completedRounds, Integer additionalRepetitions,
                        Boolean rx, Integer completedMinutes, Integer totalRepetitions,
                        List<WorkoutComplexResult.RoundScore> rounds) {}

    public static WorkoutResultResponse from(WorkoutResult result) {
        var execution = result.getAthleteWorkout();
        var stages = result.getComplexResults().stream()
            .filter(WorkoutComplexResult::isPerformed)
            .sorted(Comparator.comparingInt(stage -> stage.getComplexExecution().getPosition()))
            .map(stage -> {
                var complex = stage.getComplexExecution().getComplex();
                return new Stage(complex.getId(), complex.getComplexFormat().getType(), stage.getElapsedSeconds(),
                    stage.getCompletedRounds(), stage.getAdditionalReps(), stage.getPerformedAsPrescribed(),
                    stage.getCompletedMinutes(), stage.getTotalReps(), stage.getRoundScores());
            }).toList();
        return new WorkoutResultResponse(execution.getId(), result.getId(), execution.getStatus(),
            result.getStatus(), execution.getStartedAt(), execution.getCompletedAt(), stages, result.getComment());
    }
}
