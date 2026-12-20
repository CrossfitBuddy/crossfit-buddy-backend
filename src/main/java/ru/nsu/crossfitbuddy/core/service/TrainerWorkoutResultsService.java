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
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.UserProfile;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutComplexResult;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResult;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.TrainerSubscriptionRepository;
import ru.nsu.crossfitbuddy.core.repository.UserProfileRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutResultRepository;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrainerWorkoutResultsService {

    private final WorkoutRepository workoutRepository;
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

        List<AthleteWorkout> athleteWorkouts = athleteWorkoutRepository
                .findAllByWorkout_SourceWorkout_IdAndAthlete_Id(workoutId, athleteId);

        if (athleteWorkouts.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_ASSIGNED", "Тренировка не назначена этому атлету");
        }

        AthleteWorkout athleteWorkout = athleteWorkouts.getFirst();
        String athleteName = userProfileRepository.findById(athleteId)
                .map(UserProfile::getDisplayName)
                .orElse("Неизвестный атлет");

        WorkoutResult result = workoutResultRepository.findByAthleteWorkout_Id(athleteWorkout.getId()).orElse(null);

        List<Complex> copyComplexes = athleteWorkout.getWorkout().getComplexes();

        Map<Integer, UUID> positionToOriginalComplexId = workout.getComplexes().stream()
                .collect(Collectors.toMap(Complex::getPosition, Complex::getId));

        Map<UUID, WorkoutComplexResult> resultMap = result != null
                ? result.getComplexResults().stream()
                .collect(Collectors.toMap(
                        cr -> cr.getComplexExecution().getComplex().getId(),
                        cr -> cr))
                : Map.of();



        List<TrainerStageResultDto> stages = copyComplexes.stream().map(copyComplex -> {
            WorkoutComplexResult complexResult = resultMap.get(copyComplex.getId());
            String status = determineStatus(copyComplex, complexResult);
            UUID originalComplexId = positionToOriginalComplexId.get(copyComplex.getPosition());
            WorkoutComplexResultResponse responseDto = complexResult != null
                    ? mapToResponse(complexResult, originalComplexId != null ? originalComplexId : copyComplex.getId()) : null;

            return new TrainerStageResultDto(
                    originalComplexId != null ? originalComplexId : copyComplex.getId(),
                    copyComplex.getWorkoutStage().getName(),
                    copyComplex.getComplexFormat().getType().name(),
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

        Complex originalComplex = workout.getComplexes().stream()
                .filter(c -> c.getId().equals(complexId))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COMPLEX_NOT_FOUND", "Этап не найден в этой тренировке"));

        int originalPosition = originalComplex.getPosition();

        List<Workout> copies = workoutRepository.findAllBySourceWorkout_Id(workoutId);

        if (copies.isEmpty()) {
            return new TrainerComplexResultsResponse(
                    workout.getId(), workout.getTitle(), complexId,
                    originalComplex.getWorkoutStage().getName(),
                    originalComplex.getComplexFormat().getType().name(), List.of());
        }

        Set<UUID> activeAthleteIds = subscriptionRepository
                .findAllByTrainer_IdAndStatus(trainerId, SubscriptionStatus.ACTIVE)
                .stream()
                .map(TrainerSubscription::getAthlete)
                .map(UserAccount::getId)
                .collect(Collectors.toSet());

        List<TrainerAthleteResultDto> athletesResults = copies.stream()
                .flatMap(copy -> {
                    Complex copyComplex = copy.getComplexes().stream()
                            .filter(c -> c.getPosition() != null
                                    && c.getPosition() == originalPosition)
                            .findFirst().orElse(null);

                    if (copyComplex == null) {
                        return java.util.stream.Stream.empty();
                    }

                    return athleteWorkoutRepository
                            .findAllByWorkout_Id(copy.getId()).stream()
                            .filter(aw -> activeAthleteIds.contains(aw.getAthlete().getId()))
                            .map(aw -> {
                                WorkoutResult result = workoutResultRepository
                                        .findByAthleteWorkout_Id(aw.getId()).orElse(null);

                                WorkoutComplexResult complexResult = null;
                                if (result != null) {
                                    complexResult = result.getComplexResults().stream()
                                            .filter(cr -> cr.getComplexExecution()
                                                    .getComplex().getId().equals(copyComplex.getId()))
                                            .findFirst().orElse(null);
                                }

                                String status = determineStatus(copyComplex, complexResult);
                                WorkoutComplexResultResponse responseDto = complexResult != null
                                        ? mapToResponse(complexResult, complexId) : null;

                                String athleteName = userProfileRepository
                                        .findById(aw.getAthlete().getId())
                                        .map(UserProfile::getDisplayName)
                                        .orElse("Неизвестный атлет");

                                return new TrainerAthleteResultDto(
                                        aw.getAthlete().getId(), athleteName,
                                        status, responseDto);
                            });
                })
                .toList();

        return new TrainerComplexResultsResponse(
                workout.getId(), workout.getTitle(), complexId,
                originalComplex.getWorkoutStage().getName(),
                originalComplex.getComplexFormat().getType().name(), athletesResults);
    }

    private String determineStatus(Complex complex, WorkoutComplexResult result) {
        if (complex.getComplexFormat().getType() == ComplexFormatType.FREE) {
            return "NOT_APPLICABLE";
        }
        if (result != null && (result.getCompletedRounds() != null
                || result.getTotalReps() != null
                || result.getCompletedMinutes() != null
                || result.getComplexExecution().getDurationSeconds() != null)) {
            return "COMPLETED";
        }
        return "NO_RESULT";
    }

    private WorkoutComplexResultResponse mapToResponse(WorkoutComplexResult result, UUID originalComplexId) {
        return new WorkoutComplexResultResponse(
                result.getComplexExecution().getId(),
                originalComplexId,
                result.getComplexExecution().getPosition(),
                result.getPerformedAsPrescribed(),
                result.getCompletedRounds(),
                result.getAdditionalReps(),
                result.getComplexExecution().getDurationSeconds(),
                result.getCompletedMinutes(),
                result.getTotalReps()
        );
    }
}