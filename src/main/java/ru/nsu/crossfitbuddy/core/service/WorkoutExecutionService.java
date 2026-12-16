package ru.nsu.crossfitbuddy.core.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutExecutionResponse;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.ComplexExecution;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.WorkoutComplexResult;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResult;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResultStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutExecutionMapper;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.ComplexExecutionRepository;
import ru.nsu.crossfitbuddy.core.repository.ComplexRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutResultRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WorkoutExecutionService {
    private final WorkoutRepository workouts;
    private final WorkoutResultRepository results;
    private final AthleteWorkoutRepository athleteWorkouts;
    private final ComplexExecutionRepository complexExecutions;
    private final ComplexRepository complexes;
    private final UserAccountRepository users;
    private final WorkoutExecutionMapper mapper;

    @Transactional
    public WorkoutExecutionResponse start(UUID workoutId, UUID userId, UserRole role) {
        if (role != UserRole.ATHLETE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ATHLETE_ROLE_REQUIRED", "Only athlete can start workout");
        }

        var athlete = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));

        var workout = workouts.findAccessibleById(workoutId, userId, role)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found"));

        if (workout.getStatus() != WorkoutStatus.READY) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_STARTABLE", "Workout is not ready");
        }
        var athleteWorkout = athleteWorkouts.findByWorkout_IdAndAthlete_Id(workoutId, userId).orElse(null);

        if (athleteWorkout != null && athleteWorkout.getStatus() != AthleteWorkoutStatus.NEW) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_STARTABLE", "Workout is already " + athleteWorkout.getStatus());
        }

        if (athleteWorkouts.existsByAthlete_IdAndStatus(userId, AthleteWorkoutStatus.IN_PROGRESS)) {
            throw new ApiException(HttpStatus.CONFLICT, "ACTIVE_WORKOUT_EXISTS", "Another active workout exists");
        }

        var workoutComplexes = complexes.findAllByWorkout_IdOrderByPositionAsc(workoutId);
        if (workoutComplexes.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_HAS_NO_COMPLEXES", "Workout has no complexes");
        }

        if (athleteWorkout == null) {
            athleteWorkout = AthleteWorkout.newFor(workout, athlete);
        }
        athleteWorkout = athleteWorkouts.save(athleteWorkout);

        complexExecutions.deleteByAthleteWorkout_Id(athleteWorkout.getId());

        var startedAt = Instant.now();
        athleteWorkout.markInProgress(startedAt);
        athleteWorkout = athleteWorkouts.save(athleteWorkout);

        var executions = new ArrayList<ComplexExecution>();
        for (int i = 0; i < workoutComplexes.size(); i++) {
            var execution = ComplexExecution.setPending(athleteWorkout, workoutComplexes.get(i), i);
            if (i == 0) {
                execution.markInProgress(startedAt);
            }
            executions.add(execution);
        }

        var savedExecutions = complexExecutions.saveAll(executions);

        var draft = WorkoutResult.draftFor(athleteWorkout);
        for (var execution : savedExecutions) {
            var complexResult = WorkoutComplexResult.emptyFor(draft, execution);
            draft.addComplexResult(complexResult);
        }
        draft = results.save(draft);

        return mapper.toResponse(athleteWorkout, savedExecutions, draft);
    }

    @Transactional(readOnly = true)
    public WorkoutExecutionResponse getCurrentExecution(UUID workoutId, UUID userId) {
        var athleteWorkout = athleteWorkouts.findByWorkout_IdAndAthlete_Id(workoutId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_INSTANCE_NOT_FOUND", "Workout instance not found"));

        if (athleteWorkout.getStatus() != AthleteWorkoutStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_IN_PROGRESS", "Workout is not in progress");
        }

        var executions = complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(athleteWorkout.getId());

        var draft = results.findByAthleteWorkout_Id(athleteWorkout.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "WORKOUT_DRAFT_NOT_FOUND", "Workout draft not found"));

        if (draft.getStatus() != WorkoutResultStatus.DRAFT) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_DRAFT_ALREADY_COMPLETED", "Workout result is already completed");
        }

        return mapper.toResponse(athleteWorkout, executions, draft);
    }

    @Transactional
    public void cancel(UUID workoutId, UUID userId) {
        users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                "USER_NOT_FOUND", "User not found"));

        var athleteWorkout = athleteWorkouts.findLockedByWorkout_IdAndAthlete_Id(workoutId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_INSTANCE_NOT_FOUND",
                        "Workout instance not found"));

        if (athleteWorkout.getStatus() != AthleteWorkoutStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_IN_PROGRESS", "Workout is not in progress");
        }

        var draft = results.findByAthleteWorkout_Id(athleteWorkout.getId());

        if (draft.isPresent()) {
            if (draft.get().getStatus() != WorkoutResultStatus.DRAFT) {
                throw new ApiException(HttpStatus.CONFLICT, "RESULT_ALREADY_COMPLETED",
                        "Completed result cannot be cancelled");
            }
            results.delete(draft.get());
        }

        complexExecutions.deleteByAthleteWorkout_Id(athleteWorkout.getId());
        athleteWorkout.reset();
        athleteWorkouts.save(athleteWorkout);
    }
}
