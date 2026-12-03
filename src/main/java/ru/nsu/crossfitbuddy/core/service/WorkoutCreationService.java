package ru.nsu.crossfitbuddy.core.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import ru.nsu.crossfitbuddy.core.dto.request.EquipmentValueDTO;
import ru.nsu.crossfitbuddy.core.dto.request.PropertyValueDTO;
import ru.nsu.crossfitbuddy.core.dto.workout.OwnWorkoutRequest;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutExerciseRequest;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutFieldError;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutResponse;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutStageRequest;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormat;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.EquipmentValue;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.SubscriptionStatus;
import ru.nsu.crossfitbuddy.core.entity.TrainerSubscription;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.PropertyValue;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStage;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.exception.WorkoutValidationException;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutCreationMapper;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.TrainerSubscriptionRepository;
import ru.nsu.crossfitbuddy.core.repository.EquipmentValueRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseEquipmentPropertiesRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseEquipmentRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseMetricRepository;
import ru.nsu.crossfitbuddy.core.repository.PropertyValueRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutCreationRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.validation.WorkoutFormatParametersValidator;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Validated
@RequiredArgsConstructor
public class WorkoutCreationService {
    private static final Set<WorkoutStatus> EDITABLE_STATUSES =
            EnumSet.of(WorkoutStatus.DRAFT, WorkoutStatus.READY);

    private final WorkoutCreationRepository workouts;
    private final AthleteWorkoutRepository athleteWorkouts;
    private final EntityManager entityManager;
    private final TrainerSubscriptionRepository subscriptions;
  private final WorkoutPolicy policy;
  private final WorkoutCreationMapper mapper;
  private final WorkoutFormatParametersValidator parametersValidator;
  private final WorkoutRepository workoutRepository;
  private final ExerciseMetricRepository exerciseMetricRepository;
  private final PropertyValueRepository propertyValueRepository;
  private final EquipmentValueRepository equipmentValueRepository;
  private final ExerciseEquipmentPropertiesRepository propertiesRepository;
  private final ExerciseEquipmentRepository exerciseEquipmentRepository;

    @Transactional
    public WorkoutResponse create(CurrentUser user, @NotNull @Valid OwnWorkoutRequest request) {
        var athleteIds = request.athleteIds() == null
            ? Set.<UUID>of()
            : new LinkedHashSet<>(request.athleteIds());
        policy.requireWorkoutCreation(user, !athleteIds.isEmpty());
        var assignments = lockActiveAssignments(user.id(), athleteIds);
        var stages = workouts.lockStages(request.stages().stream()
            .map(WorkoutStageRequest::workoutStageId).collect(Collectors.toSet())).stream()
            .collect(Collectors.toMap(WorkoutStage::getId, Function.identity()));
        var formats = workouts.lockFormats(request.stages().stream()
            .map(WorkoutStageRequest::format).collect(Collectors.toSet())).stream()
            .collect(Collectors.toMap(ComplexFormat::getType, Function.identity()));
        var exerciseIds = request.stages().stream().flatMap(stage -> stage.rounds().stream())
            .flatMap(round -> round.exercises().stream()).map(WorkoutExerciseRequest::exerciseId)
            .collect(Collectors.toSet());
        var exercises = workouts.lockAvailableExercises(exerciseIds, user.id()).stream()
            .collect(Collectors.toMap(Exercise::getId, Function.identity()));
        validateReferences(request, stages.keySet(), formats.keySet(), exercises.keySet());
        var source = mapper.toOwnEntity(user.id(), request, stages, formats, exercises);
        var created = new ArrayList<Workout>();
        var instances = new ArrayList<AthleteWorkout>();
        created.add(source);
        for (var subscription : assignments) {
            var assigned = mapper.toAssignedEntity(
                user.id(),
                subscription.getTrainer(),
                subscription.getAthlete(),
                source,
                request,
                stages,
                formats,
                exercises
            );
            created.add(assigned);
            instances.add(AthleteWorkout.newFor(assigned, subscription.getAthlete()));
        }
        workouts.saveAll(created);
        athleteWorkouts.saveAllAndFlush(instances);
        return mapper.toResponse(source);
    }

    private List<TrainerSubscription> lockActiveAssignments(
        UUID trainerId,
        Set<UUID> athleteIds
    ) {
        if (athleteIds.isEmpty()) {
            return List.of();
        }
        var assignments = subscriptions.findForTrainerAndAthletesForShare(
            trainerId,
            athleteIds
        );
        boolean allActive = assignments.size() == athleteIds.size()
            && assignments.stream().allMatch(
                subscription -> subscription.getStatus() == SubscriptionStatus.ACTIVE
            );
        if (!allActive) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "SUBSCRIPTION_NOT_ACTIVE",
                "Every assigned athlete must have an active subscription to the trainer."
            );
        }
        return assignments;
    }

    @Transactional
    public WorkoutResponse update(UUID id, CurrentUser user, @NotNull @Valid OwnWorkoutRequest request) {
        UserRole role = UserRole.valueOf(user.activeRole());
        Workout workout = workoutRepository.findAccessibleById(id, user.id(), role)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found"));

        try {
            entityManager.refresh(workout, LockModeType.PESSIMISTIC_WRITE);
        } catch (EntityNotFoundException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found");
        }

        policy.requireWorkoutModification(user, workout);

        if (!EDITABLE_STATUSES.contains(workout.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_EDITABLE",
                    "Workout in status " + workout.getStatus() + " cannot be edited");
        }

        var stages = workouts.lockStages(request.stages().stream()
                        .map(WorkoutStageRequest::workoutStageId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(WorkoutStage::getId, Function.identity()));
        var formats = workouts.lockFormats(request.stages().stream()
                        .map(WorkoutStageRequest::format).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(ComplexFormat::getType, Function.identity()));
        var exerciseIds = request.stages().stream().flatMap(stage -> stage.rounds().stream())
                .flatMap(round -> round.exercises().stream()).map(WorkoutExerciseRequest::exerciseId)
                .collect(Collectors.toSet());
        var exercises = workouts.lockAvailableExercises(exerciseIds, user.id()).stream()
                .collect(Collectors.toMap(Exercise::getId, Function.identity()));

        validateReferences(request, stages.keySet(), formats.keySet(), exercises.keySet());

        workout.getComplexes().clear();
        entityManager.flush();

        mapper.updateEntity(workout, request, stages, formats, exercises);
        entityManager.flush();

        return mapper.toResponse(workout);
    }

    private void validateReferences(OwnWorkoutRequest request, Set<Integer> availableStages,
        Set<ComplexFormatType> availableFormats, Set<UUID> availableExercises) {
        var errors = new ArrayList<WorkoutFieldError>();
        for (int s = 0; s < request.stages().size(); s++) {
            var stage = request.stages().get(s);
            String stagePath = "stages[" + s + "]";
            if (!availableStages.contains(stage.workoutStageId())) {
                errors.add(unknown(stagePath + ".workoutStageId", "Stage format does not exist."));
            }
            if (!availableFormats.contains(stage.format())) {
                errors.add(unknown(stagePath + ".format", "Complex format does not exist."));
            } else {
                parametersValidator.validate(stage, stagePath, errors);
            }
            for (int r = 0; r < stage.rounds().size(); r++) {
                var round = stage.rounds().get(r);
                for (int e = 0; e < round.exercises().size(); e++) {
                    if (!availableExercises.contains(round.exercises().get(e).exerciseId())) {
                        String path = stagePath + ".rounds[" + r + "].exercises[" + e + "].exerciseId";
                        errors.add(unknown(path, "Exercise does not exist or is unavailable."));
                    }
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new WorkoutValidationException(errors);
        }
      }

  private static WorkoutFieldError unknown(String path, String message) {
    return new WorkoutFieldError(path, "UNKNOWN_REFERENCE", message);
  }

}
