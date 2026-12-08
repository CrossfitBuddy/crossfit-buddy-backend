package ru.nsu.crossfitbuddy.core.mapper;

import org.springframework.stereotype.Component;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutEditResponse;
import ru.nsu.crossfitbuddy.core.dto.workout.OwnWorkoutRequest;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutExerciseRequest;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutResponse;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutRoundRequest;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutStageRequest;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormat;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.ComplexRound;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.RoundExercise;
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutParticipant;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStage;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;

import java.util.Comparator;
import java.util.Map;
import java.util.UUID;

@Component
public class WorkoutCreationMapper {
    private static final Comparator<Integer> BY_POSITION =
            Comparator.nullsLast(Comparator.naturalOrder());

    public Workout toOwnEntity(UUID owner, OwnWorkoutRequest request, Map<Integer, WorkoutStage> stages,
        Map<ComplexFormatType, ComplexFormat> formats, Map<UUID, Exercise> exercises) {
        return toEntity(owner, request, stages, formats, exercises, WorkoutType.OWN, null);
    }

    public Workout toAssignedEntity(
        UUID owner,
        UserAccount trainer,
        UserAccount athlete,
        Workout source,
        OwnWorkoutRequest request,
        Map<Integer, WorkoutStage> stages,
        Map<ComplexFormatType, ComplexFormat> formats,
        Map<UUID, Exercise> exercises
    ) {
        var workout = toEntity(
            owner,
            request,
            stages,
            formats,
            exercises,
            WorkoutType.ASSIGNED,
            source
        );
        workout.addParticipant(WorkoutParticipant.builder()
            .trainer(trainer)
            .athlete(athlete)
            .build());
        return workout;
    }

    private Workout toEntity(
        UUID owner,
        OwnWorkoutRequest request,
        Map<Integer, WorkoutStage> stages,
        Map<ComplexFormatType, ComplexFormat> formats,
        Map<UUID, Exercise> exercises,
        WorkoutType type,
        Workout source
    ) {
        var workout = Workout.builder()
            .title(request.name()).description(request.description()).coach(request.coach())
            .datetime(request.datetime()).durationSeconds(request.durationSeconds())
            .createdBy(owner).type(type).status(WorkoutStatus.READY).sourceWorkout(source).build();
        addComplexes(workout, request, stages, formats, exercises);
        return workout;
    }

    public WorkoutEditResponse toEditResponse(Workout workout) {
        var stages = workout.getComplexes().stream()
                .sorted(Comparator.comparing(Complex::getPosition, BY_POSITION))
                .map(this::toStageRequest)
                .toList();

        return new WorkoutEditResponse(
                workout.getTitle(),
                workout.getDescription(),
                workout.getCoach(),
                workout.getDatetime(),
                workout.getDurationSeconds(),
                stages);
    }

    public void updateEntity(Workout workout, OwnWorkoutRequest request, Map<Integer, WorkoutStage> stages,
                             Map<ComplexFormatType, ComplexFormat> formats, Map<UUID, Exercise> exercises) {
        workout.setTitle(request.name());
        workout.setDescription(request.description());
        workout.setDatetime(request.datetime());
        workout.setDurationSeconds(request.durationSeconds());
        workout.setCoach(request.coach());

        addComplexes(workout, request, stages, formats, exercises);
    }

    private void addComplexes(Workout workout, OwnWorkoutRequest request, Map<Integer, WorkoutStage> stages,
                              Map<ComplexFormatType, ComplexFormat> formats, Map<UUID, Exercise> exercises) {
        for (var stage : request.stages()) {
            var complex = toComplex(stage, workout.getComplexes().size() + 1,
                    stages.get(stage.workoutStageId()), formats.get(stage.format()), exercises);
            workout.addComplex(complex);
        }
    }

    private Complex toComplex(WorkoutStageRequest request, int position, WorkoutStage stage,
        ComplexFormat format, Map<UUID, Exercise> exercises) {
        var complex = Complex.builder()
            .position(position)
            .workoutStage(stage)
            .complexFormat(format)
            .timeLimitSeconds(request.timeLimitSeconds())
            .intervalSeconds(request.intervalSeconds())
            .targetRounds(request.targetRounds())
            .build();

        for (var round : request.rounds()) {
            complex.addRound(toRound(round, complex.getRounds().size() + 1, exercises));
        }
        return complex;
    }

    private ComplexRound toRound(WorkoutRoundRequest request, int position, Map<UUID, Exercise> exercises) {
        var round = ComplexRound.builder()
            .position(position)
            .repeatCount(request.repeatCount())
            .build();

        for (var exercise : request.exercises()) {
            round.addExercise(toExercise(exercise, round.getExercises().size() + 1,
                exercises.get(exercise.exerciseId())));
        }
        return round;
    }

    private RoundExercise toExercise(WorkoutExerciseRequest request, int position, Exercise exercise) {
        return RoundExercise.builder()
            .position(position)
            .exercise(exercise)
            .repetitions(request.repetitions())
            .weightKg(request.weightKg())
            .durationSeconds(request.durationSeconds())
            .distanceMeters(request.distanceMeters())
            .heightCm(request.heightCm())
            .notes(request.notes())
            .build();
    }

    public WorkoutResponse toResponse(Workout workout) {
        var stages = workout.getComplexes().stream().map(this::toStageResponse).toList();
        return new WorkoutResponse(workout.getId(), workout.getTitle(), workout.getDescription(), workout.getCoach(),
            workout.getDatetime(), workout.getDurationSeconds(), workout.getCreatedBy(), workout.getType(),
            workout.getStatus(), stages);
    }

    private WorkoutResponse.Stage toStageResponse(Complex complex) {
        var rounds = complex.getRounds().stream().map(this::toRoundResponse).toList();
        return new WorkoutResponse.Stage(complex.getId(), complex.getPosition(), complex.getWorkoutStage().getId(),
            complex.getComplexFormat().getType(), complex.getTimeLimitSeconds(), complex.getIntervalSeconds(),
            complex.getTargetRounds(), rounds);
    }

    private WorkoutResponse.Round toRoundResponse(ComplexRound round) {
        var exercises = round.getExercises().stream().map(this::toExerciseResponse).toList();
        return new WorkoutResponse.Round(round.getId(), round.getPosition(), round.getRepeatCount(), exercises);
    }

    private WorkoutResponse.Exercise toExerciseResponse(RoundExercise exercise) {
        var parameters = new WorkoutExerciseRequest(exercise.getExercise().getId(), exercise.getRepetitions(),
            exercise.getWeightKg(), exercise.getDurationSeconds(), exercise.getDistanceMeters(),
            exercise.getHeightCm(), exercise.getNotes());
        return new WorkoutResponse.Exercise(exercise.getId(), exercise.getPosition(), parameters);
    }

    private WorkoutStageRequest toStageRequest(Complex complex) {
        var rounds = complex.getRounds().stream()
                .sorted(Comparator.comparing(ComplexRound::getPosition, BY_POSITION))
                .map(this::toRoundRequest)
                .toList();

        return new WorkoutStageRequest(
                complex.getWorkoutStage().getId(),
                complex.getComplexFormat().getType(),
                complex.getTimeLimitSeconds(),
                complex.getIntervalSeconds(),
                complex.getTargetRounds(),
                rounds);
    }

    private WorkoutRoundRequest toRoundRequest(ComplexRound round) {
        var exercises = round.getExercises().stream()
                .sorted(Comparator.comparing(RoundExercise::getPosition, BY_POSITION))
                .map(this::toExerciseRequest)
                .toList();

        return new WorkoutRoundRequest(round.getRepeatCount(), exercises);
    }

    private WorkoutExerciseRequest toExerciseRequest(RoundExercise re) {
        return new WorkoutExerciseRequest(
                re.getExercise().getId(),
                re.getRepetitions(),
                re.getWeightKg(),
                re.getDurationSeconds(),
                re.getDistanceMeters(),
                re.getHeightCm(),
                re.getNotes());
    }
}
