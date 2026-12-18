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

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.List;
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
    private Integer completedRounds;

    private Integer additionalReps;

    private Boolean performedAsPrescribed;

    private Integer completedMinutes;

    private Integer totalReps;

    private Integer elapsedSeconds;

    private boolean performed;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    private List<RoundScore> roundScores = List.of();

    public record MetricScore(UUID metricId, BigDecimal value) {}

    public record ExerciseScore(UUID roundExerciseId, List<MetricScore> metricValues) {}

    public record RoundScore(UUID roundId, int iteration, List<ExerciseScore> exercises) {}

    public void update(Integer elapsedSeconds, Integer completedRounds, Integer additionalReps,
                       Boolean rx, Integer completedMinutes, Integer totalReps, List<RoundScore> rounds) {
        this.elapsedSeconds = elapsedSeconds;
        this.completedRounds = completedRounds;
        this.additionalReps = additionalReps;
        this.performedAsPrescribed = rx;
        this.completedMinutes = completedMinutes;
        this.totalReps = totalReps;
        this.roundScores = List.copyOf(rounds);
        this.performed = true;
    }

    public void clear() {
        update(null, null, null, null, null, null, List.of());
        performed = false;
    }

    public static WorkoutComplexResult emptyFor(WorkoutResult result, ComplexExecution execution) {
        return WorkoutComplexResult.builder()
                .workoutResult(result)
                .complexExecution(execution)
                .build();
    }
}
