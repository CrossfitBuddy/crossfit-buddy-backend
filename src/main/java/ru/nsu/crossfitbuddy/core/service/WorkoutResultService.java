package ru.nsu.crossfitbuddy.core.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.crossfitbuddy.core.dto.request.ExerciseResultRequest;
import ru.nsu.crossfitbuddy.core.dto.request.RoundResultRequest;
import ru.nsu.crossfitbuddy.core.dto.request.StageResultRequest;
import ru.nsu.crossfitbuddy.core.dto.request.WorkoutResultRequest;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutExecutionResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutResultResponse;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutFieldError;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.ComplexExecutionStatus;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.MetricsValueType;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.WorkoutComplexResult;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResult;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResultStatus;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.exception.WorkoutValidationException;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutExecutionMapper;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutResultMapper;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.ComplexExecutionRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutResultRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WorkoutResultService {
    private final WorkoutRepository workoutRepository;
    private final AthleteWorkoutRepository athleteWorkoutRepository;
    private final WorkoutResultRepository workoutResultRepository;
    private final ComplexExecutionRepository complexExecutionRepository;
    private final WorkoutExecutionMapper executionMapper;
    private final WorkoutResultMapper workoutResultMapper;
    private final UserAccountRepository userAccountRepository;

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
        return workoutResultMapper.toResponse(result);
    }

    @Transactional
    public WorkoutExecutionResponse completeStage(UUID workoutId, UUID resultId, UUID athleteId,
                                                  StageResultRequest request) {
        var result = lockDraft(workoutId, resultId, athleteId);
        var execution = result.getAthleteWorkout();
        var stages = complexExecutionRepository.findAllByAthleteWorkout_IdOrderByPositionAsc(execution.getId());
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
        userAccountRepository.findByIdForUpdate(athleteId).orElseThrow(WorkoutResultService::resultNotFound);
        var execution = athleteWorkoutRepository.findByWorkout_IdAndAthlete_Id(workoutId, athleteId)
            .orElseThrow(WorkoutResultService::resultNotFound);
        workoutRepository.findAccessibleById(workoutId, athleteId, UserRole.ATHLETE)
            .orElseThrow(WorkoutResultService::workoutNotFound);
        var result = workoutResultRepository.findByAthleteWorkout_Id(execution.getId())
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
        var submittedStageIds = new HashSet<UUID>();
        if (complete && request.stages().size() != stages.size()) {
            errors.add(error("stages", "Supply results for all completed stages"));
        }
        int stageIndex = 0;
        for (var stage : request.stages()) {
            String path = "stages[" + stageIndex++ + "]";
            var stored = stages.get(stage.complexId());
            if (stored == null || !submittedStageIds.add(stage.complexId())) {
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
        if (!complete) {
            stages.entrySet().stream()
                .filter(entry -> !submittedStageIds.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .filter(stage -> stage.getComplexExecution().getStatus() != ComplexExecutionStatus.COMPLETED)
                .forEach(WorkoutComplexResult::clear);
        }
    }

    private void validateRequired(StageResultRequest stage, ComplexFormatType format,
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
            case FREE -> {}
        }
    }

    private List<WorkoutComplexResult.RoundScore> mapRounds(
        Complex complex, List<RoundResultRequest> rounds, String path, List<WorkoutFieldError> errors
    ) {
        if (rounds == null) {
            return List.of();
        }
        var scores = new ArrayList<WorkoutComplexResult.RoundScore>();
        var submittedRounds = new HashSet<RoundOccurrence>();
        int roundIndex = 0;
        for (var round : rounds) {
            String roundPath = path + ".rounds[" + roundIndex++ + "]";
            var template = complex.getRounds().stream().filter(r -> r.getId().equals(round.roundId()))
                .findFirst().orElse(null);
            if (template == null || !submittedRounds.add(new RoundOccurrence(round.roundId(), round.iteration()))) {
                errors.add(error(roundPath + ".roundId", "Round must belong to the stage and each iteration must appear once"));
                continue;
            }
            var exercises = new ArrayList<WorkoutComplexResult.ExerciseScore>();
            var exerciseIds = new HashSet<UUID>();
            int exerciseIndex = 0;
            for (var exercise : round.exercises()) {
                String exercisePath = roundPath + ".exercises[" + exerciseIndex++ + "]";
                var occurrence = template.getExercises().stream()
                    .filter(item -> item.getId().equals(exercise.roundExerciseId()))
                    .findFirst().orElse(null);
                if (occurrence == null || !exerciseIds.add(exercise.roundExerciseId())) {
                    errors.add(error(exercisePath + ".roundExerciseId",
                        "Exercise must belong to the round and appear once"));
                    continue;
                }
                exercises.add(new WorkoutComplexResult.ExerciseScore(exercise.roundExerciseId(),
                    mapMetrics(occurrence.getExercise(), exercise, exercisePath, errors)));
            }
            scores.add(new WorkoutComplexResult.RoundScore(round.roundId(), round.iteration(), exercises));
        }
        return scores;
    }

    private List<WorkoutComplexResult.MetricScore> mapMetrics(
        Exercise exercise, ExerciseResultRequest request, String path, List<WorkoutFieldError> errors
    ) {
        var metrics = new ArrayList<WorkoutComplexResult.MetricScore>();
        var submittedMetricIds = new HashSet<UUID>();
        int metricIndex = 0;
        for (var submitted : request.metricValues()) {
            String metricPath = path + ".metricValues[" + metricIndex++ + "]";
            var definition = exercise.getExercisesMetrics().stream()
                .filter(metric -> metric.getId().equals(submitted.metricId()))
                .findFirst().orElse(null);
            if (definition == null || !submittedMetricIds.add(submitted.metricId())) {
                errors.add(error(metricPath + ".metricId", "Metric must belong to the exercise and appear once"));
                continue;
            }
            if (definition.getMetricsValueType() == MetricsValueType.INTEGER
                && submitted.value().stripTrailingZeros().scale() > 0) {
                errors.add(error(metricPath + ".value", "Metric requires a whole number"));
                continue;
            }
            metrics.add(new WorkoutComplexResult.MetricScore(submitted.metricId(), submitted.value()));
        }
        return metrics;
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
