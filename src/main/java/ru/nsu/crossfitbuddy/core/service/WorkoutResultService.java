package ru.nsu.crossfitbuddy.core.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.crossfitbuddy.core.dto.request.WorkoutResultRequest;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutResultResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutExecutionResponse;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutExecutionMapper;
import ru.nsu.crossfitbuddy.core.repository.ComplexExecutionRepository;

import java.time.Duration;
import java.time.Instant;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutFieldError;
import ru.nsu.crossfitbuddy.core.entity.*;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.exception.WorkoutValidationException;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutResultRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;

import java.util.*;

@Service
@RequiredArgsConstructor
public class WorkoutResultService {
    private final WorkoutRepository workouts;
    private final AthleteWorkoutRepository executions;
    private final WorkoutResultRepository results;
    private final ComplexExecutionRepository complexExecutions;
    private final WorkoutExecutionMapper executionMapper;

    @Transactional
    public WorkoutResultResponse save(UUID workoutId, UUID resultId, UUID athleteId,
                                      WorkoutResultRequest request, boolean complete) {
        var result = lockDraft(workoutId, resultId, athleteId);
        if (complete && result.getComplexResults().stream().anyMatch(stage ->
            stage.getComplexExecution().getStatus() != ComplexExecutionStatus.COMPLETED)) {
            throw new ApiException(HttpStatus.CONFLICT, "EXECUTION_NOT_FINISHED", "Complete all stages first");
        }
        applyScores(result, request, complete);
        result.updateComment(request.comment());
        if (complete) {
            result.markCompleted();
            result.getAthleteWorkout().markDone();
        }
        return WorkoutResultResponse.from(result);
    }

    @Transactional
    public WorkoutExecutionResponse completeStage(UUID workoutId, UUID resultId, UUID athleteId,
                                                  WorkoutResultRequest.Stage request) {
        var result = lockDraft(workoutId, resultId, athleteId);
        var execution = result.getAthleteWorkout();
        var stages = complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(execution.getId());
        var stored = result.getComplexResults().stream()
            .filter(stage -> stage.getComplexExecution().getComplex().getId().equals(request.complexId()))
            .findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                "STAGE_NOT_FOUND", "Stage does not belong to this workout"));
        var current = stored.getComplexExecution();
        if (current.getStatus() == ComplexExecutionStatus.COMPLETED) {
            return executionMapper.toResponse(execution, stages, result);
        }
        if (current.getStatus() != ComplexExecutionStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.CONFLICT, "STAGE_NOT_ACTIVE", "Stage is not active");
        }

        var errors = new ArrayList<WorkoutFieldError>();
        var complex = current.getComplex();
        validateRequired(request, complex.getComplexFormat().getType(), "stage", errors);
        var rounds = mapRounds(complex, request.rounds(), "stage", errors);
        if (!errors.isEmpty()) {
            throw new WorkoutValidationException(errors);
        }

        var stoppedAt = Instant.now();
        long elapsed = Duration.between(current.getStartedAt(), stoppedAt).getSeconds();
        current.markCompleted(stoppedAt, (int) Math.clamp(elapsed, 0, Integer.MAX_VALUE));
        stored.update(request.elapsedSeconds(), request.completedRounds(), request.additionalRepetitions(),
            request.rx(), request.completedMinutes(), request.totalRepetitions(), rounds);
        stages.stream()
            .filter(stage -> stage.getStatus() == ComplexExecutionStatus.PENDING)
            .findFirst().ifPresent(stage -> stage.markInProgress(stoppedAt));
        return executionMapper.toResponse(execution, stages, result);
    }

    private WorkoutResult lockDraft(UUID workoutId, UUID resultId, UUID athleteId) {
        var execution = executions.findLockedByWorkout_IdAndAthlete_Id(workoutId, athleteId)
            .orElseThrow(WorkoutResultService::resultNotFound);
        workouts.findAccessibleById(workoutId, athleteId, UserRole.ATHLETE)
            .orElseThrow(WorkoutResultService::workoutNotFound);
        var result = results.findByAthleteWorkout_Id(execution.getId())
            .filter(draft -> resultId.equals(draft.getId()))
            .orElseThrow(WorkoutResultService::resultNotFound);
        if (result.getStatus() != WorkoutResultStatus.DRAFT
            || execution.getStatus() != AthleteWorkoutStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.CONFLICT, "RESULT_COMPLETED", "Result is not editable");
        }
        return result;
    }

    private void applyScores(WorkoutResult result, WorkoutResultRequest request, boolean complete) {
        var stages = new HashMap<UUID, WorkoutComplexResult>();
        for (var stage : result.getComplexResults()) {
            stages.put(stage.getComplexExecution().getComplex().getId(), stage);
        }
        var errors = new ArrayList<WorkoutFieldError>();
        var seen = new HashSet<UUID>();
        if (complete && request.stages().size() != stages.size()) {
            errors.add(error("stages", "Supply results for all completed stages"));
        }
        for (int i = 0; i < request.stages().size(); i++) {
            var stage = request.stages().get(i);
            String path = "stages[" + i + "]";
            var stored = stages.get(stage.complexId());
            if (stored == null || !seen.add(stage.complexId())) {
                errors.add(error(path + ".complexId", "Stage must belong to this workout and appear once"));
                continue;
            }
            var complex = stored.getComplexExecution().getComplex();
            var format = complex.getComplexFormat().getType();
            if (complete) {
                validateRequired(stage, format, path, errors);
            }
            stored.update(stage.elapsedSeconds(), stage.completedRounds(), stage.additionalRepetitions(),
                stage.rx(), stage.completedMinutes(), stage.totalRepetitions(),
                mapRounds(complex, stage.rounds(), path, errors));
        }
        if (!errors.isEmpty()) {
            throw new WorkoutValidationException(errors);
        }
        stages.forEach((id, stage) -> {
            if (!seen.contains(id) && stage.getComplexExecution().getStatus() != ComplexExecutionStatus.COMPLETED) {
                stage.clear();
            }
        });
    }

    private void validateRequired(WorkoutResultRequest.Stage stage, ComplexFormatType format,
                                  String path, List<WorkoutFieldError> errors) {
        switch (format) {
            case AMRAP -> {
                require(stage.completedRounds(), path + ".completedRounds", errors);
                require(stage.additionalRepetitions(), path + ".additionalRepetitions", errors);
                require(stage.rx(), path + ".rx", errors);
            }
            case FOR_TIME -> {
                require(stage.elapsedSeconds(), path + ".elapsedSeconds", errors);
                require(stage.rx(), path + ".rx", errors);
            }
            case EMOM -> require(stage.completedMinutes(), path + ".completedMinutes", errors);
            case TABATA -> require(stage.totalRepetitions(), path + ".totalRepetitions", errors);
            case FREE -> {}
        }
    }

    private List<WorkoutComplexResult.RoundScore> mapRounds(
        Complex complex, List<WorkoutResultRequest.Round> rounds, String path, List<WorkoutFieldError> errors
    ) {
        if (rounds == null) {
            return List.of();
        }
        var scores = new ArrayList<WorkoutComplexResult.RoundScore>();
        var seen = new HashSet<RoundOccurrence>();
        for (int i = 0; i < rounds.size(); i++) {
            var round = rounds.get(i);
            String roundPath = path + ".rounds[" + i + "]";
            var template = complex.getRounds().stream().filter(r -> r.getId().equals(round.roundId()))
                .findFirst().orElse(null);
            if (template == null || !seen.add(new RoundOccurrence(round.roundId(), round.iteration()))) {
                errors.add(error(roundPath + ".roundId", "Round must belong to the stage and each iteration must appear once"));
                continue;
            }
            var exercises = new ArrayList<WorkoutComplexResult.ExerciseScore>();
            var exerciseIds = new HashSet<UUID>();
            for (int j = 0; j < round.exercises().size(); j++) {
                var exercise = round.exercises().get(j);
                if (template.getExercises().stream().noneMatch(e -> e.getId().equals(exercise.roundExerciseId()))
                    || !exerciseIds.add(exercise.roundExerciseId())) {
                    errors.add(error(roundPath + ".exercises[" + j + "].roundExerciseId",
                        "Exercise must belong to the round and appear once"));
                    continue;
                }
                exercises.add(new WorkoutComplexResult.ExerciseScore(exercise.roundExerciseId(),
                    exercise.repetitions(), exercise.weightKg()));
            }
            scores.add(new WorkoutComplexResult.RoundScore(round.roundId(), round.iteration(), exercises));
        }
        return scores;
    }

    private static void require(Object value, String path, List<WorkoutFieldError> errors) {
        if (value == null) {
            errors.add(new WorkoutFieldError(path, "REQUIRED_PARAMETER", "This format requires the field"));
        }
    }

    private static WorkoutFieldError error(String path, String message) {
        return new WorkoutFieldError(path, "INVALID_RESULT", message);
    }

    private static ApiException resultNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "RESULT_NOT_FOUND", "Workout result not found");
    }

    private static ApiException workoutNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found");
    }

    private record RoundOccurrence(UUID roundId, int iteration) {}
}
