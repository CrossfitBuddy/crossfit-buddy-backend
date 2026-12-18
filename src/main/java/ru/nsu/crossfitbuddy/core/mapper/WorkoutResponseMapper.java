package ru.nsu.crossfitbuddy.core.mapper;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutDetailsResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutResultResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutSummaryResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutListResponse;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class WorkoutResponseMapper {
    private final ComplexResponseMapper complexMapper;
    private final WorkoutMaterialMapper materialMapper;

    public WorkoutSummaryResponse toResponse(Workout workout, UUID userId, AthleteWorkoutStatus instanceStatus) {
        return new WorkoutSummaryResponse(
                workout.getId(),
                workout.getTitle(),
                getDate(workout.getDatetime()),
                workout.getStatus(),
                source(workout, userId),
                instanceStatus
        );
    }

    private Instant getDate(OffsetDateTime datetime) {
        return datetime != null ? datetime.toInstant() : null;
    }

    public WorkoutListResponse toResponse(Page<Workout> page, UUID userId, Map<UUID, AthleteWorkoutStatus> statuses) {
        return new WorkoutListResponse(
                page.getContent().stream()
                        .map(workout -> toResponse(workout, userId, statuses.get(workout.getId()))).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    private WorkoutType source(Workout workout, UUID userId) {
        if (workout.getType() == WorkoutType.ASSIGNED
            && workout.getSourceWorkout() != null) {
            return WorkoutType.ASSIGNED;
        }
        return workout.getCreatedBy().equals(userId) ? WorkoutType.OWN : workout.getType();
    }

    public WorkoutDetailsResponse toDetails(Workout w, AthleteWorkoutStatus instanceStatus) {
        return toDetails(w, instanceStatus, null);
    }

    public WorkoutDetailsResponse toDetails(Workout w, AthleteWorkoutStatus instanceStatus,
                                            WorkoutResultResponse result) {
        var complexes = w.getComplexes().stream()
                .sorted(Comparator.comparing(Complex::getPosition, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparingInt(c -> c.getWorkoutStage().getPosition()))
                .map(complexMapper::toResponse)
                .toList();

        var materials = w.getMaterials().stream()
                .map(materialMapper::toResponse)
                .toList();

        return new WorkoutDetailsResponse(
                w.getId(), w.getTitle(), w.getDescription(),
                w.getType(), w.getStatus(), duration(w),
                complexes, materials,
                instanceStatus, result
        );
    }

    private Integer duration(Workout workout) {
        if (workout.getDurationSeconds() != null) {
            return workout.getDurationSeconds();
        }
        var complexes = workout.getComplexes();
        if (complexes.isEmpty()) {
            return null;
        }
        boolean anyMissing = complexes.stream()
                .anyMatch(s -> s.getTimeLimitSeconds() == null);
        if (anyMissing) {
            return null;
        }
        return complexes.stream()
                .mapToInt(Complex::getTimeLimitSeconds)
                .sum();
    }
}
