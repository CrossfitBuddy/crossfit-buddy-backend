package ru.nsu.crossfitbuddy.core.mapper;

import org.springframework.stereotype.Component;
import ru.nsu.crossfitbuddy.core.dto.response.ComplexExecutionResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutExecutionResponse;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.ComplexExecution;
import ru.nsu.crossfitbuddy.core.entity.ComplexExecutionStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Component
public class WorkoutExecutionMapper {
    public WorkoutExecutionResponse toResponse(AthleteWorkout athleteWorkout, List<ComplexExecution> executions) {
        var sortedExecutions = executions.stream()
                .sorted(Comparator.comparingInt(ComplexExecution::getPosition)).toList();

        UUID currentComplexId = sortedExecutions.stream()
                .filter(execution -> execution.getStatus() == ComplexExecutionStatus.IN_PROGRESS)
                .map(execution -> execution.getComplex().getId()).findFirst().orElse(null);

        var complexResponses = sortedExecutions.stream().map(this::toComplexResponse).toList();

        return new WorkoutExecutionResponse(athleteWorkout.getId(),
                athleteWorkout.getWorkout().getId(), athleteWorkout.getStatus().name(),
                athleteWorkout.getStartedAt(), athleteWorkout.getCompletedAt(), currentComplexId, complexResponses);
    }

    private ComplexExecutionResponse toComplexResponse(ComplexExecution execution) {
        return new ComplexExecutionResponse(execution.getComplex().getId(),
                execution.getPosition(), execution.getStatus().name(),
                execution.getStartedAt(), execution.getStoppedAt(),
                execution.getDurationSeconds(), calculateElapsedSeconds(execution),
                execution.getComplex().getTimeLimitSeconds());
    }

    private Integer calculateElapsedSeconds(ComplexExecution execution) {
        if (execution.getStatus() == ComplexExecutionStatus.PENDING) {
            return null;
        }

        if (execution.getStartedAt() == null) {
            return null;
        }

        if (execution.getStatus() == ComplexExecutionStatus.COMPLETED && execution.getDurationSeconds() != null) {
            return execution.getDurationSeconds();
        }

        Instant endTime;
        if (execution.getStatus() == ComplexExecutionStatus.COMPLETED) {
            endTime = execution.getStoppedAt();
        } else {
            endTime = Instant.now();
        }

        if (endTime == null) {
            return null;
        }

        long seconds = Duration.between(execution.getStartedAt(), endTime).getSeconds();
        if (seconds < 0) {
            return 0;
        }
        return (int) Math.min(seconds, Integer.MAX_VALUE);
    }
}
