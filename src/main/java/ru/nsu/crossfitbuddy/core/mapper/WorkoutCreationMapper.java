package ru.nsu.crossfitbuddy.core.mapper;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import ru.nsu.crossfitbuddy.core.dto.request.EquipmentValueDTO;
import ru.nsu.crossfitbuddy.core.dto.request.PropertyValueDTO;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutEditResponse;
import ru.nsu.crossfitbuddy.core.dto.workout.MetricValueDTO;
import ru.nsu.crossfitbuddy.core.dto.workout.OwnWorkoutRequest;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutExerciseRequest;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutResponse;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutRoundRequest;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutStageRequest;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormat;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.ComplexRound;
import ru.nsu.crossfitbuddy.core.entity.EquipmentValue;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.ExerciseEquipment;
import ru.nsu.crossfitbuddy.core.entity.MetricValue;
import ru.nsu.crossfitbuddy.core.entity.PropertyValue;
import ru.nsu.crossfitbuddy.core.entity.RoundExercise;
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutParticipant;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStage;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.repository.EquipmentValueRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseEquipmentPropertiesRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseEquipmentRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseMetricRepository;
import ru.nsu.crossfitbuddy.core.repository.MetricValueRepository;
import ru.nsu.crossfitbuddy.core.repository.PropertyValueRepository;

@Component
@RequiredArgsConstructor
public class WorkoutCreationMapper {
  private final EquipmentValueMapper equipmentValueMapper;
  private final MetricValueMapper metricValueMapper;
  private final PropertyValueRepository propertyValueRepository;
  private final EquipmentValueRepository equipmentValueRepository;
  private final MetricValueRepository metricValueRepository;
  private final ExerciseEquipmentPropertiesRepository propertiesRepository;
  private final ExerciseEquipmentRepository exerciseEquipmentRepository;
  private final ExerciseMetricRepository exerciseMetricRepository;

  private static final Comparator<Integer> BY_POSITION = Comparator
      .nullsLast(Comparator.naturalOrder());

<<<<<<< HEAD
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
=======
  public Workout toEntity(UUID owner, OwnWorkoutRequest request, Map<Integer, WorkoutStage> stages,
      Map<ComplexFormatType, ComplexFormat> formats, Map<UUID, Exercise> exercises) {
    var workout = Workout.builder()
        .title(request.name()).description(request.description()).coach(request.coach())
        .datetime(request.datetime()).durationSeconds(request.durationSeconds())
        .createdBy(owner).type(WorkoutType.OWN).status(WorkoutStatus.READY).build();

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

  public void updateEntity(Workout workout, OwnWorkoutRequest request,
      Map<Integer, WorkoutStage> stages,
      Map<ComplexFormatType, ComplexFormat> formats, Map<UUID, Exercise> exercises) {
    workout.setTitle(request.name());
    workout.setDescription(request.description());
    workout.setDatetime(request.datetime());
    workout.setDurationSeconds(request.durationSeconds());
    workout.setCoach(request.coach());

    addComplexes(workout, request, stages, formats, exercises);
  }

  private void addComplexes(Workout workout, OwnWorkoutRequest request,
      Map<Integer, WorkoutStage> stages,
      Map<ComplexFormatType, ComplexFormat> formats, Map<UUID, Exercise> exercises) {
    for (var stage : request.stages()) {
      var complex = toComplex(stage, workout.getComplexes().size() + 1,
          stages.get(stage.workoutStageId()), formats.get(stage.format()), exercises);
      workout.addComplex(complex);
>>>>>>> 7c6a849 (Базовая функциональность + исправление тестов)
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
      complex
          .addRound(toRound(round, complex.getRounds().size() + 1, exercises));
    }
    return complex;
  }

  private ComplexRound toRound(WorkoutRoundRequest request, int position,
      Map<UUID, Exercise> exercises) {
    var round = ComplexRound.builder()
        .position(position)
        .repeatCount(request.repeatCount())
        .build();

    for (var exercise : request.exercises()) {
      var dbExercise = exercises.get(exercise.exerciseId());
      List<EquipmentValue> equipmentsValues = setEquipmentValues(exercise.equipmentValues(),
          dbExercise);
      List<MetricValue> metricValues = createValidMetricValues(exercise.metricValues(), dbExercise);

      var roundExercise = toExercise(exercise, round.getExercises().size() + 1,
          dbExercise, equipmentsValues, metricValues);

      setRoundExerciseToEquipmentValue(equipmentsValues, roundExercise);

      setRoundExerciseToMetricValue(metricValues, roundExercise);

      round.addExercise(roundExercise);
    }
    return round;
  }

  private RoundExercise toExercise(WorkoutExerciseRequest request, int position, Exercise exercise,
      List<EquipmentValue> equipmentValues, List<MetricValue> metricValues) {
    var roundExerc = RoundExercise.builder()
        .position(position)
        .exercise(exercise)
        .repetitions(request.repetitions())
        .equipmentValues(equipmentValues)
        .metricValues(metricValues)
        .notes(request.notes())
        .build();

    return roundExerc;
  }

  public WorkoutResponse toResponse(Workout workout) {
    var stages = workout.getComplexes().stream().map(this::toStageResponse).toList();
    return new WorkoutResponse(workout.getId(), workout.getTitle(), workout.getDescription(),
        workout.getCoach(),
        workout.getDatetime(), workout.getDurationSeconds(), workout.getCreatedBy(),
        workout.getType(),
        workout.getStatus(), stages);
  }

  private WorkoutResponse.Stage toStageResponse(Complex complex) {
    var rounds = complex.getRounds().stream().map(this::toRoundResponse).toList();
    return new WorkoutResponse.Stage(complex.getId(), complex.getPosition(),
        complex.getWorkoutStage().getId(),
        complex.getComplexFormat().getType(), complex.getTimeLimitSeconds(),
        complex.getIntervalSeconds(),
        complex.getTargetRounds(), rounds);
  }

  private WorkoutResponse.Round toRoundResponse(ComplexRound round) {
    var exercises = round.getExercises().stream().map(this::toExerciseResponse).toList();
    return new WorkoutResponse.Round(round.getId(), round.getPosition(), round.getRepeatCount(),
        exercises);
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
        equipmentValueMapper.toResponseList(re.getEquipmentValues()),
        metricValueMapper.toResponseList(re.getMetricValues()),
        re.getNotes());
  }

  private WorkoutResponse.Exercise toExerciseResponse(RoundExercise exercise) {
    var parameters = new WorkoutExerciseRequest(exercise.getExercise().getId(),
        exercise.getRepetitions(),
        equipmentValueMapper.toResponseList(exercise.getEquipmentValues()),
        metricValueMapper.toResponseList(exercise.getMetricValues()),
        exercise.getNotes());
    return new WorkoutResponse.Exercise(exercise.getId(), exercise.getPosition(), parameters);
  }

  @Transactional
  public List<EquipmentValue> setEquipmentValues(
      List<EquipmentValueDTO> equipmentValueRequests, Exercise exercise) {
    List<EquipmentValue> equipmentValues = equipmentValueRequests.stream()
        .map((equipmentValueRequest) -> {
          return createEquipmentValue(equipmentValueRequest, exercise);
        })
        .collect(Collectors.toList());
    return equipmentValueRepository.saveAll(equipmentValues);

  }

  private EquipmentValue createEquipmentValue(EquipmentValueDTO equipmentValueRequest,
      Exercise exercise) {
    checkExerciseContainThisEquipment(equipmentValueRequest, exercise);
    var eqVal = new EquipmentValue();

    var equipment = exerciseEquipmentRepository.findById(equipmentValueRequest.equipmentId())
        .orElseThrow(() -> new EntityNotFoundException());
    eqVal.setEquipment(equipment);

    eqVal
        .setPropertyValues(createPropertyValues(equipmentValueRequest.propertyValues(), equipment));

    eqVal.getPropertyValues().stream().forEach((prv) -> {
      prv.setEquipmentValue(eqVal);
    });
    return eqVal;
  }

  private List<PropertyValue> createPropertyValues(List<PropertyValueDTO> request,
      ExerciseEquipment equipment) {
    return request.stream().map((propertyValueReq) -> {
      return createPropertyValue(propertyValueReq, equipment);
    }).collect(Collectors.toList());

  }

  private PropertyValue createPropertyValue(PropertyValueDTO request, ExerciseEquipment equipment) {
    checkEquipmentContainThisProperty(request, equipment);
    var pr = new PropertyValue();
    pr.setValue(request.value());
    pr.setProperty(propertiesRepository.findById(request.propertyId())
        .orElseThrow(() -> new EntityNotFoundException()));
    return pr;
  }

  private void setRoundExerciseToEquipmentValue(List<EquipmentValue> equipmentValues,
      RoundExercise roundExerc) {
    equipmentValues.stream().forEach((equipmentValue) -> {
      equipmentValue.setRoundExercises(roundExerc);
    });
  }

  private void setRoundExerciseToMetricValue(List<MetricValue> metricValues,
      RoundExercise roundExerc) {
    metricValues.stream().forEach((metricValue) -> {
      metricValue.setRoundExercises(roundExerc);
    });
  }

  @Transactional
  public List<MetricValue> createValidMetricValues(List<MetricValueDTO> metricValueDTOs,
      Exercise exercises) {

    return metricValueRepository.saveAll(
        metricValueDTOs.stream().map((dto) -> {
          return createValidMetricValue(dto, exercises);
        }).collect(Collectors.toList()));

  }

  private MetricValue createValidMetricValue(MetricValueDTO metricValueDTO,
      Exercise exercise) {

    checkExerciseContainThisMetrics(metricValueDTO, exercise);

    return new MetricValue().builder()
        .value(metricValueDTO.value())
        .metric(exerciseMetricRepository.findById(metricValueDTO.metricId())
            .orElseThrow(() -> new EntityNotFoundException("metric entity not found")))
        .build();
  }

  private void checkEquipmentContainThisProperty(PropertyValueDTO request,
      ExerciseEquipment equipment) throws ApiException {
    var count = equipment.getEquipmentProperties().stream()
        .filter((property) -> property.getId().equals(request.propertyId())).count();
    if (count == 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST",
          "Свойство оборудования в запросе не принадлежит оборудованию с id " + equipment.getId());
    }
  }

  private void checkExerciseContainThisEquipment(EquipmentValueDTO request,
      Exercise exercise) throws ApiException {
    var count = exercise.getExerciseEquipments().stream()
        .filter((property) -> property.getId().equals(request.equipmentId())).count();
    if (count == 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST",
          "Оборудование с id " + request.equipmentId()
              + " в запросе не принадлежит упражнению с id " + exercise.getId());
    }
  }

  private void checkExerciseContainThisMetrics(MetricValueDTO request,
      Exercise exercise) throws ApiException {
    var count = exercise.getExercisesMetrics().stream()
        .filter((metric) -> metric.getId().equals(request.metricId())).count();
    if (count == 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST",
          "метрика с id " + request.metricId()
              + " в запросе не принадлежит упражнению с id " + exercise.getId());
    }
  }

}
