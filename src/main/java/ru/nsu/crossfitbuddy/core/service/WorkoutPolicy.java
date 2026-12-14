package ru.nsu.crossfitbuddy.core.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Component;

import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.exception.ApiException;

@Component
public class WorkoutPolicy {
    public void requireOwnWorkoutCreation(CurrentUser user) {
        if (user == null) {
            throw new AuthenticationCredentialsNotFoundException("Authentication is required.");
        }
        if (!UserRole.ATHLETE.name().equals(user.activeRole())) {
            throw new AccessDeniedException("Creating an own workout requires the active ATHLETE role.");
        }
    }

    public void requireWorkoutCreation(CurrentUser user, boolean assignsAthletes) {
        if (user == null) {
            throw new AuthenticationCredentialsNotFoundException("Authentication is required.");
        }
        var activeRole = UserRole.valueOf(user.activeRole());
        if (activeRole != UserRole.ATHLETE && activeRole != UserRole.TRAINER) {
            throw new AccessDeniedException("Creating a workout requires the active ATHLETE or TRAINER role.");
        }
        if (assignsAthletes && activeRole != UserRole.TRAINER) {
            throw new AccessDeniedException("Only a trainer can assign a workout to athletes.");
        }
    }

    public void requireWorkoutModification(CurrentUser user, Workout workout) {
        if (user == null) {
            throw new AuthenticationCredentialsNotFoundException("Authentication is required.");
        }

        boolean isCreator = workout.getCreatedBy().equals(user.id());
        boolean isModifiableType = workout.getType() == WorkoutType.OWN
                || workout.getType() == WorkoutType.SHARED;

        if (!isCreator || !isModifiableType) {
            throw new ApiException(HttpStatus.FORBIDDEN, "WORKOUT_MODIFICATION_FORBIDDEN",
                    "Only the creator can modify an OWN or SHARED workout.");
        }
    }
}
