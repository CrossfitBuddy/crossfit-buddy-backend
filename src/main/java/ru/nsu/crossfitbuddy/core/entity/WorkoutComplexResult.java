package ru.nsu.crossfitbuddy.core.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Table(name = "workout_complex_result")
public class WorkoutComplexResult {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_result_id", nullable = false)
    private WorkoutResult workoutResult;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "complex_execution_id",
            nullable = false,
            unique = true
    )
    private ComplexExecution complexExecution;

    private Boolean performedAsPrescribed;

    private Integer completedRounds;

    private Integer additionalReps;

    private Integer elapsedSeconds;

    private Integer completedMinutes;

    private Integer totalReps;

    public static WorkoutComplexResult emptyFor(WorkoutResult result, ComplexExecution execution) {
        return WorkoutComplexResult.builder()
                .workoutResult(result)
                .complexExecution(execution)
                .build();
    }
}
