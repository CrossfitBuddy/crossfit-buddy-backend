package ru.nsu.crossfitbuddy.core.mapper;

import org.springframework.stereotype.Component;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.ComplexRound;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.RoundExercise;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutMaterial;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;

import java.util.Comparator;
import java.util.UUID;
import java.util.function.Function;

@Component
public class WorkoutCopyMapper {

    public Workout copyForAthlete(Workout source, UUID athleteId, Function<Exercise, Exercise> exerciseResolver) {
        var copy = Workout.builder()
                .title(source.getTitle())
                .description(source.getDescription())
                .coach(source.getCoach())
                .datetime(source.getDatetime())
                .durationSeconds(source.getDurationSeconds())
                .createdBy(athleteId)
                .type(WorkoutType.OWN)
                .status(WorkoutStatus.READY)
                .build();

        source.getComplexes().stream()
                .sorted(Comparator.comparing(Complex::getPosition))
                .map(complex -> copyComplex(complex, exerciseResolver)).forEach(copy::addComplex);

        source.getMaterials().forEach(material -> copy.getMaterials()
                .add(WorkoutMaterial.builder().workout(copy)
                        .workoutMaterialType(material.getWorkoutMaterialType())
                        .title(material.getTitle()).url(material.getUrl()).build()));

        return copy;
    }

    private Complex copyComplex(Complex source, Function<Exercise, Exercise> exerciseResolver) {
        var copy = Complex.builder()
                .position(source.getPosition())
                .workoutStage(source.getWorkoutStage())
                .complexFormat(source.getComplexFormat())
                .timeLimitSeconds(source.getTimeLimitSeconds())
                .targetRounds(source.getTargetRounds())
                .intervalSeconds(source.getIntervalSeconds()).build();

        source.getRounds().stream()
                .sorted(Comparator.comparing(ComplexRound::getPosition))
                .map(round -> copyRound(round, exerciseResolver)).forEach(copy::addRound);

        return copy;
    }

    private ComplexRound copyRound(ComplexRound source, Function<Exercise, Exercise> exerciseResolver) {
        var copy = ComplexRound.builder()
                .position(source.getPosition())
                .repeatCount(source.getRepeatCount()).build();

        source.getExercises().stream()
                .sorted(Comparator.comparing(RoundExercise::getPosition))
                .map(exercise -> copyExercise(exercise, exerciseResolver)).forEach(copy::addExercise);

        return copy;
    }

    private RoundExercise copyExercise(RoundExercise source, Function<Exercise, Exercise> exerciseResolver) {
        return RoundExercise.builder()
                .exercise(exerciseResolver.apply(source.getExercise()))
                .position(source.getPosition())
                .repetitions(source.getRepetitions())
                .weightKg(source.getWeightKg())
                .durationSeconds(source.getDurationSeconds())
                .distanceMeters(source.getDistanceMeters())
                .heightCm(source.getHeightCm())
                .notes(source.getNotes())
                .build();
    }
}