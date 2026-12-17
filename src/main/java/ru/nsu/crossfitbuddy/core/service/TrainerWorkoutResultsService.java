package ru.nsu.crossfitbuddy.core.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerAthleteResultDto;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerComplexResultsResponse;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerStageResultDto;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerWorkoutAthleteResultsResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutComplexResultResponse;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.SubscriptionStatus;
import ru.nsu.crossfitbuddy.core.entity.TrainerSubscription;
import ru.nsu.crossfitbuddy.core.entity.UserProfile;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutComplexResult;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResult;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.ComplexRepository;
import ru.nsu.crossfitbuddy.core.repository.TrainerSubscriptionRepository;
import ru.nsu.crossfitbuddy.core.repository.UserProfileRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutResultRepository;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrainerWorkoutResultsService {

    private final WorkoutRepository workoutRepository;
    private final ComplexRepository complexRepository;
    private final AthleteWorkoutRepository athleteWorkoutRepository;
    private final WorkoutResultRepository workoutResultRepository;
    private final TrainerSubscriptionRepository subscriptionRepository;
    private final UserProfileRepository userProfileRepository;

    @Transactional(readOnly = true)
    public TrainerWorkoutAthleteResultsResponse getAthleteResults(UUID workoutId, UUID athleteId, UUID trainerId) {
        Workout workout = workoutRepository.findById(workoutId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Тренировка не найдена"));

        if (!workout.getCreatedBy().equals(trainerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Тренер не является создателем этой тренировки");
        }

        subscriptionRepository.findByTrainer_IdAndAthlete_IdAndStatus(trainerId, athleteId, SubscriptionStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "SUBSCRIPTION_NOT_ACTIVE", "Нет активной подписки на этого атлета"));

        String athleteName = userProfileRepository.findById(athleteId)
                .map(UserProfile::getDisplayName)
                .orElse("Неизвестный атлет");

        AthleteWorkout athleteWorkout = athleteWorkoutRepository.findByWorkout_IdAndAthlete_Id(workoutId, athleteId).orElse(null);
        WorkoutResult result = athleteWorkout != null ?
                workoutResultRepository.findByAthleteWorkout_Id(athleteWorkout.getId()).orElse(null) : null;

        List<Complex> complexes = complexRepository.findAllByWorkout_IdOrderByPositionAsc(workoutId);

        Map<UUID, WorkoutComplexResult> resultMap = result != null ?
                result.getComplexResults().stream()
                        .collect(Collectors.toMap(cr -> cr.getComplexExecution().getComplex().getId(), cr -> cr)) : Map.of();

        List<TrainerStageResultDto> stages = complexes.stream().map(complex -> {
            WorkoutComplexResult complexResult = resultMap.get(complex.getId());
            String status = determineStatus(complex, complexResult);
            WorkoutComplexResultResponse responseDto = complexResult != null ? mapToResponse(complexResult) : null;

            return new TrainerStageResultDto(
                    complex.getId(),
                    complex.getWorkoutStage().getName(),
                    complex.getComplexFormat().getType().name(),
                    status,
                    responseDto
            );
        }).toList();

        return new TrainerWorkoutAthleteResultsResponse(workout.getId(), workout.getTitle(), athleteId, athleteName, stages);
    }

    @Transactional(readOnly = true)
    public TrainerComplexResultsResponse getComplexResults(UUID workoutId, UUID complexId, UUID trainerId) {
        Workout workout = workoutRepository.findById(workoutId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Тренировка не найдена"));

        if (!workout.getCreatedBy().equals(trainerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Тренер не является создателем этой тренировки");
        }

        Complex complex = complexRepository.findById(complexId)
                .filter(c -> c.getWorkout().getId().equals(workoutId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COMPLEX_NOT_FOUND", "Этап не найден в этой тренировке"));

        List<TrainerSubscription> activeSubscriptions = subscriptionRepository.findAllByTrainer_IdAndStatus(trainerId, SubscriptionStatus.ACTIVE);
        List<UUID> athleteIds = activeSubscriptions.stream().map(s -> s.getAthlete().getId()).toList();

        if (athleteIds.isEmpty()) {
            return new TrainerComplexResultsResponse(workout.getId(), workout.getTitle(), complex.getId(),
                    complex.getWorkoutStage().getName(), complex.getComplexFormat().getType().name(), List.of());
        }

        List<AthleteWorkout> athleteWorkouts = athleteWorkoutRepository.findAllByWorkout_IdAndAthlete_IdIn(workoutId, athleteIds);

        List<TrainerAthleteResultDto> athletesResults = athleteWorkouts.stream().map(aw -> {
            WorkoutResult result = workoutResultRepository.findByAthleteWorkout_Id(aw.getId()).orElse(null);
            WorkoutComplexResult complexResult = null;

            if (result != null) {
                complexResult = result.getComplexResults().stream()
                        .filter(cr -> cr.getComplexExecution().getComplex().getId().equals(complexId))
                        .findFirst()
                        .orElse(null);
            }

            String status = determineStatus(complex, complexResult);
            WorkoutComplexResultResponse responseDto = complexResult != null ? mapToResponse(complexResult) : null;
            String athleteName = userProfileRepository.findById(aw.getAthlete().getId())
                    .map(UserProfile::getDisplayName).orElse("Неизвестный атлет");

            return new TrainerAthleteResultDto(aw.getAthlete().getId(), athleteName, status, responseDto);
        }).toList();

        return new TrainerComplexResultsResponse(workout.getId(), workout.getTitle(), complex.getId(),
                complex.getWorkoutStage().getName(), complex.getComplexFormat().getType().name(), athletesResults);
    }

    private String determineStatus(Complex complex, WorkoutComplexResult result) {
        if (complex.getComplexFormat().getType() == ComplexFormatType.FREE) {
            return "NOT_APPLICABLE";
        }
        if (result != null && (result.getCompletedRounds() != null || result.getTotalReps() != null ||
                result.getCompletedMinutes() != null || result.getElapsedSeconds() != null)) {
            return "COMPLETED";
        }
        return "NO_RESULT";
    }

    private WorkoutComplexResultResponse mapToResponse(WorkoutComplexResult result) {
        return new WorkoutComplexResultResponse(
                result.getComplexExecution().getId(),
                result.getComplexExecution().getComplex().getId(),
                result.getComplexExecution().getPosition(),
                result.getPerformedAsPrescribed(),
                result.getCompletedRounds(),
                result.getAdditionalReps(),
                result.getElapsedSeconds(),
                result.getCompletedMinutes(),
                result.getTotalReps()
        );
    }
}