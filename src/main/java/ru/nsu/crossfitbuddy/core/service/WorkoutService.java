package ru.nsu.crossfitbuddy.core.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutDetailsResponse;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutResultMapper;
import ru.nsu.crossfitbuddy.core.repository.WorkoutResultRepository;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutEditResponse;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutListResponse;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutCreationMapper;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutFilterMapper;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutResponseMapper;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.dto.request.WorkoutListRequest;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WorkoutService {
    private static final Set<WorkoutStatus> EDITABLE_STATUSES =
            EnumSet.of(WorkoutStatus.DRAFT, WorkoutStatus.READY);

    private final WorkoutCreationMapper workoutCreationMapper;
    private final WorkoutRepository workoutRepository;
    private final AthleteWorkoutRepository athleteWorkoutRepository;
    private final WorkoutResultRepository results;
    private final WorkoutResultMapper workoutResultMapper;
    private final WorkoutFilterMapper filterMapper;
    private final WorkoutResponseMapper responseMapper;
    private final WorkoutPolicy workoutPolicy;
    private final EntityManager entityManager;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public WorkoutListResponse list(CurrentUser user, WorkoutListRequest request) {
        var filter = filterMapper.toFilter(request);
        var role = UserRole.valueOf(user.activeRole());
        var page = workoutRepository.findAccessible(user.id(), role, filter);

        var statuses = new HashMap<UUID, AthleteWorkoutStatus>();
        if (role == UserRole.ATHLETE) {
            page.getContent().forEach(workout -> statuses.put(workout.getId(), AthleteWorkoutStatus.NEW));

            var workoutIds = page.getContent().stream()
                    .map(Workout::getId)
                    .toList();

            if (!workoutIds.isEmpty()) {
                athleteWorkoutRepository.findAllByAthlete_IdAndWorkout_IdIn(user.id(), workoutIds).forEach(instance ->
                        statuses.put(instance.getWorkout().getId(), instance.getStatus()));
            }
        }
        return responseMapper.toResponse(page, user.id(), statuses);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public WorkoutDetailsResponse findDetails(UUID id, UUID userId, UserRole activeRole) {
        var workout = workoutRepository.findAccessibleById(id, userId, activeRole)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found"));
        if (activeRole != UserRole.ATHLETE) {
            return responseMapper.toDetails(workout, null);
        }
        var instance = athleteWorkoutRepository.findByWorkout_IdAndAthlete_Id(id, userId);
        var status = instance.map(AthleteWorkout::getStatus).orElse(AthleteWorkoutStatus.NEW);
        var result = instance.flatMap(value -> results.findByAthleteWorkout_Id(value.getId()))
                .map(workoutResultMapper::toResponse).orElse(null);
        return responseMapper.toDetails(workout, status, result);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public WorkoutEditResponse getEditable(UUID id, CurrentUser currentUser) {
        Workout workout = workoutRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found"));

        if (!EDITABLE_STATUSES.contains(workout.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_EDITABLE",
                    "Workout in status " + workout.getStatus() + " cannot be edited");
        }

        workoutPolicy.requireWorkoutModification(currentUser, workout);

        return workoutCreationMapper.toEditResponse(workout);
    }

    @Transactional
    public void delete(UUID id, CurrentUser user, boolean confirmSharedDeletion) {
        UserRole role = UserRole.valueOf(user.activeRole());

        Workout workout = workoutRepository.findAccessibleById(id, user.id(), role)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found"));

        try {
            entityManager.refresh(workout, LockModeType.PESSIMISTIC_WRITE);
        } catch (EntityNotFoundException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found");
        }

        workoutPolicy.requireWorkoutModification(user, workout);

        if (!EDITABLE_STATUSES.contains(workout.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_DELETABLE",
                    "Workout in status " + workout.getStatus() + " cannot be deleted");
        }

        if (workoutRepository.existsBySourceWorkout_Id(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_DELETABLE",
                    "A workout with assigned instances cannot be deleted");
        }

        if (workout.getType() == WorkoutType.SHARED && !confirmSharedDeletion) {
            throw new ApiException(HttpStatus.CONFLICT, "SHARED_DELETE_CONFIRM_REQUIRED",
                    "Shared workout deletion requires explicit confirmation");
        }

        workoutRepository.delete(workout);
    }
}
