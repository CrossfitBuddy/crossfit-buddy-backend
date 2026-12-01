package ru.nsu.crossfitbuddy.core.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutExecutionResponse;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.ComplexExecution;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.WorkoutInstanceStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutExecutionMapper;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.ComplexExecutionRepository;
import ru.nsu.crossfitbuddy.core.repository.ComplexRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WorkoutExecutionService {

    private final WorkoutRepository workouts;
    private final AthleteWorkoutRepository athleteWorkouts;
    private final ComplexExecutionRepository complexExecutions;
    private final ComplexRepository complexes;
    private final UserAccountRepository users;
    private final WorkoutExecutionMapper mapper;

    @Transactional
    public WorkoutExecutionResponse start(UUID workoutId, UUID userId, UserRole role) {
        var athlete = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));

        var workout = workouts.findAccessibleById(workoutId, userId, role)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found"));

        if (workout.getStatus() != WorkoutStatus.READY) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_STARTABLE", "Workout is not ready");
        }

        var athleteWorkout = athleteWorkouts.findByWorkout_IdAndAthlete_Id(workoutId, userId).orElse(null);

        if (athleteWorkout != null && athleteWorkout.getStatus() != WorkoutInstanceStatus.NEW) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "WORKOUT_NOT_STARTABLE", "Workout is already " + athleteWorkout.getStatus());
        }

        if (athleteWorkouts.existsByAthlete_IdAndStatus(userId, WorkoutInstanceStatus.IN_PROGRESS)) {
            throw new ApiException(HttpStatus.CONFLICT, "ACTIVE_WORKOUT_EXISTS", "Another active workout exists");
        }

        var workoutComplexes = complexes.findAllByWorkout_IdOrderByPositionAsc(workoutId);

        if (workoutComplexes.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_HAS_NO_COMPLEXES", "Workout has no complexes");
        }

        if (athleteWorkout == null) {
            athleteWorkout = athleteWorkouts.save(AthleteWorkout.newFor(workout, athlete));
        }

        var startedAt = Instant.now();
        athleteWorkout.markInProgress(startedAt);
        athleteWorkout = athleteWorkouts.save(athleteWorkout);
        complexExecutions.deleteByAthleteWorkout_Id(athleteWorkout.getId());

        var executions = new ArrayList<ComplexExecution>();
        for (int i = 0; i < workoutComplexes.size(); i++) {
            var execution = ComplexExecution.setPending(athleteWorkout, workoutComplexes.get(i), i);
            if (i == 0) {
                execution.markInProgress(startedAt);
            }
            executions.add(execution);
        }
        var savedExecutions = complexExecutions.saveAll(executions);
        return mapper.toResponse(athleteWorkout, savedExecutions);
    }
}
