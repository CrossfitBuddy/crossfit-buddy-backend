package ru.nsu.crossfitbuddy.core.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Component;

import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutActions;
import ru.nsu.crossfitbuddy.core.exception.ApiException;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

@Component
public class WorkoutPolicy {
    private static final Set<WorkoutStatus> DELETABLE_STATUSES =
            EnumSet.of(WorkoutStatus.DRAFT, WorkoutStatus.READY);

    private boolean ownsMutableWorkout(Workout workout, UUID userId) {
        return workout.getCreatedBy().equals(userId)
                && (workout.getType() == WorkoutType.OWN || workout.getType() == WorkoutType.SHARED);
    }

    public WorkoutActions actionsFor(Workout workout, UUID userId, UserRole activeRole) {
        boolean owner = ownsMutableWorkout(workout, userId);
        return new WorkoutActions(
                owner && activeRole == UserRole.ATHLETE && workout.getStatus() == WorkoutStatus.READY,
                owner && DELETABLE_STATUSES.contains(workout.getStatus())
        );
    }

    public void requireOwnWorkoutCreation(CurrentUser user) {
        if (user == null) {
            throw new AuthenticationCredentialsNotFoundException("Authentication is required.");
        }
        if (!UserRole.ATHLETE.name().equals(user.activeRole())) {
            throw new AccessDeniedException("Creating an own workout requires the active ATHLETE role.");
        }
    }

    public void requireWorkoutDeletion(CurrentUser user, Workout workout) {
        if (user == null) {
            throw new AuthenticationCredentialsNotFoundException("Authentication is required.");
        }
        if (!ownsMutableWorkout(workout, user.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "WORKOUT_DELETE_FORBIDDEN",
                    "Only the creator can delete an OWN or SHARED workout");
        }
        if (!DELETABLE_STATUSES.contains(workout.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_DELETABLE",
                    "Workout in status " + workout.getStatus() + " cannot be deleted");
        }
    }
}
