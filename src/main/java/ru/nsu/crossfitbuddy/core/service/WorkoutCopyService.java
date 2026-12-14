package ru.nsu.crossfitbuddy.core.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutDetailsResponse;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutCopyMapper;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutResponseMapper;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.GeneralExercisesRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;

import java.util.HashMap;
import java.util.HashSet;
import java.util.UUID;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class WorkoutCopyService {
    private final WorkoutRepository workouts;
    private final AthleteWorkoutRepository athleteWorkouts;
    private final UserAccountRepository users;
    private final GeneralExercisesRepository exercises;

    private final WorkoutCopyMapper copyMapper;
    private final WorkoutResponseMapper responseMapper;
    private final WorkoutPolicy policy;

    @Transactional
    public WorkoutDetailsResponse copy(UUID sourceWorkoutId, CurrentUser user) {
        policy.requireOwnWorkoutCreation(user);

        UserAccount athlete = users.findById(user.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));

        Workout source = workouts.findAccessibleById(sourceWorkoutId, user.id(), UserRole.ATHLETE)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found"));

        var exerciseCopies = new HashMap<UUID, Exercise>();
        var exerciseResolver =
                (Function<Exercise, Exercise>) sourceExercise -> exerciseCopies
                        .computeIfAbsent(sourceExercise.getId(), id -> copyExercise(sourceExercise, athlete));

        var copy = copyMapper.copyForAthlete(source, user.id(), exerciseResolver);
        copy = workouts.save(copy);

        var instance = AthleteWorkout.newFor(copy, athlete);
        athleteWorkouts.save(instance);

        return responseMapper.toDetails(copy, AthleteWorkoutStatus.NEW);
    }

    private Exercise copyExercise(Exercise source, UserAccount athlete) {
        if (source.getCreatedBy() != null && source.getCreatedBy().getId().equals(athlete.getId())){
            return source;
        }
        var copy = new Exercise();
        copy.setName(source.getName());
        copy.setDescription(source.getDescription());
        copy.setCategory(source.getCategory());
        copy.setCommon(source.isCommon());
        copy.setImage(source.getImage());
        copy.setVideo(source.getVideo());
        copy.setCreatedBy(athlete);

        copy.setExerciseEquipments(
                source.getExerciseEquipments() == null ?
                        new HashSet<>() : new HashSet<>(source.getExerciseEquipments()));

        copy.setExercisesMetrics(
                source.getExercisesMetrics() == null ?
                        new HashSet<>() : new HashSet<>(source.getExercisesMetrics()));
        return exercises.save(copy);
    }
}