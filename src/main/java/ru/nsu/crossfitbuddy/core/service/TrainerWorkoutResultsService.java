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

import java.time.LocalDate;
import java.time.Period;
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
        Workout workout = findWorkoutCreatedByTrainer(workoutId, trainerId);
        requireActiveSubscription(trainerId, athleteId);

        AthleteWorkout athleteWorkout = athleteWorkoutRepository
                .findAllByWorkout_SourceWorkout_IdAndAthlete_Id(workoutId, athleteId)
                .stream()
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_ASSIGNED", "Тренировка не назначена этому атлету"));

        String athleteName = findDisplayName(athleteId);
        WorkoutResult result = workoutResultRepository.findByAthleteWorkout_Id(athleteWorkout.getId()).orElse(null);

        Map<Integer, UUID> positionToOriginalId = buildPositionToOriginalComplexIdMap(workout);
        Map<UUID, WorkoutComplexResult> resultMap = buildComplexResultMap(result);

        List<TrainerStageResultDto> stages = athleteWorkout.getWorkout().getComplexes().stream()
                .map(copyComplex -> mapToStageResultDto(copyComplex, resultMap.get(copyComplex.getId()), positionToOriginalId))
                .toList();

        return new TrainerWorkoutAthleteResultsResponse(workout.getId(), workout.getTitle(), athleteId, athleteName, stages);
    }

    @Transactional(readOnly = true)
    public TrainerComplexResultsResponse getComplexResults(UUID workoutId, UUID complexId, UUID trainerId) {
        Workout workout = findWorkoutCreatedByTrainer(workoutId, trainerId);

        Complex originalComplex = workout.getComplexes().stream()
                .filter(c -> c.getId().equals(complexId))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COMPLEX_NOT_FOUND", "Этап не найден в этой тренировке"));

        List<Workout> copies = workoutRepository.findAllBySourceWorkout_Id(workoutId);
        if (copies.isEmpty()) {
            return emptyComplexResultsResponse(workout, originalComplex);
        }

        Set<UUID> activeAthleteIds = findActiveAthleteIds(trainerId);

        List<TrainerAthleteResultDto> athletesResults = copies.stream()
                .flatMap(copy -> findCopyComplex(copy, originalComplex.getPosition())
                        .map(copyComplex -> buildAthleteResults(copy, copyComplex, complexId, activeAthleteIds).stream())
                        .orElse(java.util.stream.Stream.empty()))
                .toList();

        return new TrainerComplexResultsResponse(
                workout.getId(), workout.getTitle(), complexId,
                originalComplex.getWorkoutStage().getName(),
                originalComplex.getComplexFormat().getType().name(), athletesResults);
    }

    private Workout findWorkoutCreatedByTrainer(UUID workoutId, UUID trainerId) {
        Workout workout = workoutRepository.findById(workoutId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Тренировка не найдена"));
        if (!workout.getCreatedBy().equals(trainerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Тренер не является создателем этой тренировки");
        }
        return workout;
    }

    private void requireActiveSubscription(UUID trainerId, UUID athleteId) {
        subscriptionRepository.findByTrainer_IdAndAthlete_IdAndStatus(trainerId, athleteId, SubscriptionStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "SUBSCRIPTION_NOT_ACTIVE", "Нет активной подписки на этого атлета"));
    }

    private Set<UUID> findActiveAthleteIds(UUID trainerId) {
        return subscriptionRepository.findAllByTrainer_IdAndStatus(trainerId, SubscriptionStatus.ACTIVE)
                .stream()
                .map(TrainerSubscription::getAthlete)
                .map(UserAccount::getId)
                .collect(Collectors.toSet());
    }

    private String findDisplayName(UUID athleteId) {
        return userProfileRepository.findById(athleteId)
                .map(UserProfile::getDisplayName)
                .orElse("Неизвестный атлет");
    }

    private Map<Integer, UUID> buildPositionToOriginalComplexIdMap(Workout workout) {
        return workout.getComplexes().stream()
                .collect(Collectors.toMap(Complex::getPosition, Complex::getId));
    }

    private Map<UUID, WorkoutComplexResult> buildComplexResultMap(WorkoutResult result) {
        if (result == null) {
            return Map.of();
        }
        return result.getComplexResults().stream()
                .collect(Collectors.toMap(
                        cr -> cr.getComplexExecution().getComplex().getId(),
                        cr -> cr));
    }

    private TrainerStageResultDto mapToStageResultDto(Complex copyComplex, WorkoutComplexResult complexResult,
                                                      Map<Integer, UUID> positionToOriginalId) {
        UUID originalComplexId = positionToOriginalId.getOrDefault(copyComplex.getPosition(), copyComplex.getId());
        return new TrainerStageResultDto(
                originalComplexId,
                copyComplex.getWorkoutStage().getName(),
                copyComplex.getComplexFormat().getType().name(),
                determineStatus(copyComplex, complexResult),
                complexResult != null ? mapToResponse(complexResult, originalComplexId) : null
        );
    }

    private java.util.Optional<Complex> findCopyComplex(Workout copy, int originalPosition) {
        return copy.getComplexes().stream()
                .filter(c -> c.getPosition() != null && c.getPosition() == originalPosition)
                .findFirst();
    }

    private List<TrainerAthleteResultDto> buildAthleteResults(Workout copy, Complex copyComplex,
                                                              UUID originalComplexId, Set<UUID> activeAthleteIds) {
        return athleteWorkoutRepository.findAllByWorkout_Id(copy.getId()).stream()
                .filter(aw -> activeAthleteIds.contains(aw.getAthlete().getId()))
                .map(aw -> mapToAthleteResultDto(aw, copyComplex, originalComplexId))
                .toList();
    }

    private TrainerAthleteResultDto mapToAthleteResultDto(AthleteWorkout aw, Complex copyComplex, UUID originalComplexId) {
        WorkoutResult result = workoutResultRepository.findByAthleteWorkout_Id(aw.getId()).orElse(null);
        WorkoutComplexResult complexResult = findComplexResult(result, copyComplex.getId());
        UserProfile profile = userProfileRepository.findById(aw.getAthlete().getId()).orElse(null);

        return new TrainerAthleteResultDto(
                aw.getAthlete().getId(),
                extractDisplayName(profile),
                profile != null ? profile.getGender() : null,
                calculateAge(profile),
                determineStatus(copyComplex, complexResult),
                complexResult != null ? mapToResponse(complexResult, originalComplexId) : null
        );
    }

    private WorkoutComplexResult findComplexResult(WorkoutResult result, UUID complexId) {
        if (result == null) {
            return null;
        }
        return result.getComplexResults().stream()
                .filter(cr -> cr.getComplexExecution().getComplex().getId().equals(complexId))
                .findFirst()
                .orElse(null);
    }

    private String extractDisplayName(UserProfile profile) {
        if (profile != null && profile.getDisplayName() != null) {
            return profile.getDisplayName();
        }
        return "Неизвестный атлет";
    }

    private Integer calculateAge(UserProfile profile) {
        if (profile == null || profile.getBirthDate() == null) {
            return null;
        }
        return Period.between(profile.getBirthDate(), LocalDate.now()).getYears();
    }

    private TrainerComplexResultsResponse emptyComplexResultsResponse(Workout workout, Complex originalComplex) {
        return new TrainerComplexResultsResponse(
                workout.getId(), workout.getTitle(), originalComplex.getId(),
                originalComplex.getWorkoutStage().getName(),
                originalComplex.getComplexFormat().getType().name(), List.of());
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
        Integer elapsedSeconds = result.getElapsedSeconds() != null
                ? result.getElapsedSeconds()
                : result.getComplexExecution().getDurationSeconds();

        return new WorkoutComplexResultResponse(
                result.getComplexExecution().getId(),
                originalComplexId,
                result.getComplexExecution().getPosition(),
                result.getPerformedAsPrescribed(),
                result.getCompletedRounds(),
                result.getAdditionalReps(),
                elapsedSeconds,
                result.getCompletedMinutes(),
                result.getTotalReps(),
                result.getRoundScores()
        );
    }
}