package ru.nsu.crossfitbuddy.core.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Table(name = "workout_result")
public class WorkoutResult {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "athlete_workout_id",
            nullable = false,
            unique = true
    )
    private AthleteWorkout athleteWorkout;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "athlete_id", nullable = false)
    private UserAccount athlete;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private WorkoutResultStatus status;

    @Column(columnDefinition = "text")
    private String comment;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @Builder.Default
    @OneToMany(
            mappedBy = "workoutResult",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<WorkoutComplexResult> complexResults = new ArrayList<>();

    public void addComplexResult(WorkoutComplexResult result) {
        complexResults.add(result);
    }

    public static WorkoutResult draftFor(AthleteWorkout athleteWorkout, UserAccount athlete) {
        return WorkoutResult.builder()
                .athleteWorkout(athleteWorkout)
                .athlete(athlete)
                .status(WorkoutResultStatus.DRAFT)
                .build();
    }

    public void updateComment(String comment) {
        if (status != WorkoutResultStatus.DRAFT) {
            throw new IllegalStateException(
                    "Completed result cannot be edited"
            );
        }
        this.comment = comment;
    }

    public void markCompleted() {
        if (status != WorkoutResultStatus.DRAFT) {
            throw new IllegalStateException(
                    "Result is already completed"
            );
        }
        this.status = WorkoutResultStatus.COMPLETED;
    }
}
