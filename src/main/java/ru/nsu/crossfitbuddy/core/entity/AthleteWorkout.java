package ru.nsu.crossfitbuddy.core.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

import static jakarta.persistence.FetchType.LAZY;

@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Entity
@Table(name = "athlete_workout")
@Getter
public class AthleteWorkout {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "workout_id", nullable = false)
    private Workout workout;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "athlete_id", nullable = false)
    private UserAccount athlete;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private WorkoutInstanceStatus status;

    private Instant startedAt;
    private Instant completedAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    public static AthleteWorkout newFor(Workout workout, UserAccount athlete) {
        return AthleteWorkout.builder()
                .workout(workout)
                .athlete(athlete)
                .status(WorkoutInstanceStatus.NEW)
                .build();
    }

    public void markInProgress(Instant startedAt) {
        this.status = WorkoutInstanceStatus.IN_PROGRESS;
        this.startedAt = startedAt;
        this.completedAt = null;
    }

    public void reset() {
        this.status = WorkoutInstanceStatus.NEW;
        this.startedAt = null;
        this.completedAt = null;
    }

    public void markDone() {
        this.status = WorkoutInstanceStatus.DONE;
        this.completedAt = Instant.now();
    }
}
