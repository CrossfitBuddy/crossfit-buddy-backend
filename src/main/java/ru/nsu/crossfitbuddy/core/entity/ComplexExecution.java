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

import java.time.Instant;
import java.util.UUID;

import static jakarta.persistence.FetchType.LAZY;

@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Entity
@Table(name = "athlete_complex_execution")
@Getter
public class ComplexExecution {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "athlete_workout_id", nullable = false)
    private AthleteWorkout athleteWorkout;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "complex_id", nullable = false)
    private Complex complex;

    @Column(nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ComplexExecutionStatus status;

    private Instant startedAt;
    private Instant stoppedAt;
    private Integer durationSeconds;

    public static ComplexExecution setPending(AthleteWorkout aw, Complex c, int pos) {
        return ComplexExecution.builder()
                .complex(c)
                .athleteWorkout(aw)
                .position(pos)
                .status(ComplexExecutionStatus.PENDING)
                .build();
    }

    public void markInProgress(Instant startedAt) {
        this.status = ComplexExecutionStatus.IN_PROGRESS;
        this.startedAt = startedAt;
    }

    public void markCompleted(Instant stoppedAt, int duration) {
        this.status = ComplexExecutionStatus.COMPLETED;
        this.stoppedAt = stoppedAt;
        this.durationSeconds = duration;
    }
}