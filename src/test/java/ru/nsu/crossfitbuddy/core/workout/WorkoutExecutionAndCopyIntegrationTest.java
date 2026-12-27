package ru.nsu.crossfitbuddy.core.workout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import ru.nsu.crossfitbuddy.core.controller.Paths;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkout;
import ru.nsu.crossfitbuddy.core.entity.AthleteWorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.ComplexExecution;
import ru.nsu.crossfitbuddy.core.entity.ComplexExecutionStatus;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.ComplexRound;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.ExerciseCategory;
import ru.nsu.crossfitbuddy.core.entity.ExerciseEquipment;
import ru.nsu.crossfitbuddy.core.entity.ExercisesMetrics;
import ru.nsu.crossfitbuddy.core.entity.MetricValue;
import ru.nsu.crossfitbuddy.core.entity.MetricsValueType;
import ru.nsu.crossfitbuddy.core.entity.RoundExercise;
import ru.nsu.crossfitbuddy.core.entity.SubscriptionStatus;
import ru.nsu.crossfitbuddy.core.entity.TrainerSubscription;
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutMaterial;
import ru.nsu.crossfitbuddy.core.entity.WorkoutMaterialType;
import ru.nsu.crossfitbuddy.core.entity.WorkoutParticipant;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResult;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResultStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStage;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.repository.AthleteWorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.ComplexExecutionRepository;
import ru.nsu.crossfitbuddy.core.repository.ComplexFormatRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseEquipmentRepository;
import ru.nsu.crossfitbuddy.core.repository.GeneralExercisesRepository;
import ru.nsu.crossfitbuddy.core.repository.TrainerSubscriptionRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutParticipantRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutResultRepository;
import ru.nsu.crossfitbuddy.core.service.JwtService;
import ru.nsu.crossfitbuddy.integration.AbstractIntegrationTest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.time.Duration;

class WorkoutExecutionAndCopyIntegrationTest extends AbstractIntegrationTest {
    private static final String WORKOUTS_API = "/api" + Paths.WORKOUTS;

    @Autowired
    private ObjectMapper json;
    @Autowired
    private JwtService jwt;
    @Autowired
    private UserAccountRepository accounts;
    @Autowired
    private WorkoutRepository workouts;
    @Autowired
    private AthleteWorkoutRepository athleteWorkouts;
    @Autowired
    private ComplexExecutionRepository complexExecutions;
    @Autowired
    private WorkoutResultRepository results;
    @Autowired
    private WorkoutParticipantRepository participants;
    @Autowired
    private TrainerSubscriptionRepository subscriptions;
    @Autowired
    private ComplexFormatRepository formats;
    @Autowired
    private GeneralExercisesRepository exercises;
    @Autowired
    private ExerciseEquipmentRepository equipmentRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @DisplayName("Старт создаёт экземпляр, этапы и черновик результата")
    void startCreatesInstanceExecutionsAndDraft() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 2);

        var body = start(workout.getId(), athlete);

        entityManager.flush();
        entityManager.clear();

        var instance = athleteWorkouts.findByWorkout_IdAndAthlete_Id(workout.getId(), athlete.getId()).orElseThrow();
        var executions = complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(instance.getId());
        var draft = results.findByAthleteWorkout_Id(instance.getId()).orElseThrow();

        assertThat(body.path("status").asText()).isEqualTo(AthleteWorkoutStatus.IN_PROGRESS.name());
        assertThat(body.path("draft").path("status").asText()).isEqualTo(WorkoutResultStatus.DRAFT.name());
        assertThat(instance.getStatus()).isEqualTo(AthleteWorkoutStatus.IN_PROGRESS);
        assertThat(instance.getStartedAt()).isNotNull();
        assertThat(executions).hasSize(2);
        assertThat(executions).extracting(ComplexExecution::getStatus).containsExactly(ComplexExecutionStatus.IN_PROGRESS, ComplexExecutionStatus.PENDING);
        assertThat(executions.get(0).getStartedAt()).isEqualTo(instance.getStartedAt());
        assertThat(draft.getStatus()).isEqualTo(WorkoutResultStatus.DRAFT);
        assertThat(draft.getAthleteWorkout().getAthlete().getId()).isEqualTo(athlete.getId());
        assertThat(draft.getComplexResults()).hasSize(2);
    }

    @Test
    @DisplayName("Возврат к выполнению восстанавливает существующий таймер и черновик")
    void getCurrentExecutionRestoresExistingExecutionAndDraft() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 2);
        var started = start(workout.getId(), athlete);
        var instanceId = UUID.fromString(started.path("instanceId").asText());
        var originalStartedAt = athleteWorkouts.findById(instanceId).orElseThrow().getStartedAt();
        var draft = results.findByAthleteWorkout_Id(instanceId).orElseThrow();
        var draftId = draft.getId();
        draft.updateComment("Сохранённый комментарий");
        results.saveAndFlush(draft);

        var resumedResult = mvc.perform(get(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isOk()).andReturn();
        var resumed = json.readTree(resumedResult.getResponse().getContentAsString());

        assertThat(resumed.path("instanceId").asText()).isEqualTo(instanceId.toString());
        assertThat(resumed.path("status").asText()).isEqualTo(AthleteWorkoutStatus.IN_PROGRESS.name());
        assertThat(resumed.path("currentComplexId").asText()).isEqualTo(started.path("currentComplexId").asText());
        assertThat(resumed.path("complexes")).hasSize(2);
        assertThat(resumed.path("complexes").get(0).path("elapsedSeconds").isNumber()).isTrue();
        assertThat(resumed.path("draft").path("resultId").asText()).isEqualTo(draftId.toString());
        assertThat(resumed.path("draft").path("comment").asText()).isEqualTo("Сохранённый комментарий");
        assertThat(athleteWorkouts.findById(instanceId).orElseThrow().getStartedAt()).isEqualTo(originalStartedAt);
        assertThat(complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(instanceId)).hasSize(2);
    }

    @Test
    @DisplayName("Отмена удаляет черновик и этапы, экземпляр возвращается в NEW")
    void cancelDeletesDraftAndExecutionsAndResetsInstance() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 2);
        var started = start(workout.getId(), athlete);
        var instanceId = UUID.fromString(started.path("instanceId").asText());

        mvc.perform(delete(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isNoContent());
        entityManager.flush();
        entityManager.clear();

        var instance = athleteWorkouts.findById(instanceId).orElseThrow();
        assertThat(instance.getStatus()).isEqualTo(AthleteWorkoutStatus.NEW);
        assertThat(instance.getStartedAt()).isNull();
        assertThat(instance.getCompletedAt()).isNull();
        assertThat(results.findByAthleteWorkout_Id(instance.getId())).isEmpty();
        assertThat(complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(instance.getId())).isEmpty();
    }

    @Test
    @DisplayName("Список и карточка возвращают NEW, IN_PROGRESS и NEW после отмены")
    void listAndCardReturnAthleteInstanceStatus() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 1);

        assertInstanceStatusInListAndCard(workout.getId(), athlete, AthleteWorkoutStatus.NEW);

        start(workout.getId(), athlete);
        assertInstanceStatusInListAndCard(workout.getId(), athlete, AthleteWorkoutStatus.IN_PROGRESS);

        mvc.perform(delete(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isNoContent());

        assertInstanceStatusInListAndCard(workout.getId(), athlete, AthleteWorkoutStatus.NEW);
    }

    @Test
    @DisplayName("Копирование доступной тренировки создаёт собственную копию без назначения и результата")
    void copyCreatesIndependentOwnWorkoutAndKeepsSourceAssignmentAndResult() throws Exception {
        var trainer = account(UserRole.TRAINER);
        var athlete = account(UserRole.ATHLETE);
        var equipment = new ExerciseEquipment();
        equipment.setName("Штанга");
        equipment = equipmentRepository.saveAndFlush(equipment);
        var repetitions = ExercisesMetrics.builder().name("Повторения").metricCode("repetitions")
                .metricsValueType(MetricsValueType.INTEGER).unit("раз").build();

        var sourceExercise = new Exercise();
        sourceExercise.setName("Приседания со штангой");
        sourceExercise.setDescription("Тестовое упражнение");
        sourceExercise.setCategory(ExerciseCategory.STRENGTH);
        sourceExercise.setCreatedBy(trainer);
        sourceExercise.setExerciseEquipments(new HashSet<>(Set.of(equipment)));
        sourceExercise.setExercisesMetrics(new HashSet<>(Set.of(repetitions)));
        sourceExercise = exercises.saveAndFlush(sourceExercise);

        var subscription = subscriptions.saveAndFlush(TrainerSubscription.builder().trainer(trainer).athlete(athlete).status(SubscriptionStatus.ACTIVE).build());
        var source = assignedWorkout(trainer, sourceExercise);
        var sourceValue = MetricValue.builder().metric(repetitions).value(10)
                .roundExercises(source.getComplexes().getFirst().getRounds().getFirst().getExercises().getFirst())
                .build();
        entityManager.persist(sourceValue);
        var participant = participants.saveAndFlush(WorkoutParticipant.builder().workout(source).trainer(trainer).athlete(athlete).build());
        var sourceInstance = AthleteWorkout.newFor(source, athlete);
        sourceInstance.markInProgress(Instant.now());
        sourceInstance.markDone();
        sourceInstance = athleteWorkouts.saveAndFlush(sourceInstance);
        var sourceResult = WorkoutResult.draftFor(sourceInstance);
        sourceResult.markCompleted();
        sourceResult = results.saveAndFlush(sourceResult);
        entityManager.clear();

        var copyResult = mvc.perform(post(WORKOUTS_API + "/" + source.getId() + Paths.WORKOUTS_COPY).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isCreated()).andReturn();
        var copiedBody = json.readTree(copyResult.getResponse().getContentAsString());
        var copiedMetrics = copiedBody.at("/complexes/0/rounds/0/exercises/0/metricValues");
        assertThat(copiedMetrics).hasSize(1);
        assertThat(copiedMetrics.get(0).required("metricId").asText()).isEqualTo(repetitions.getId().toString());
        assertThat(copiedMetrics.get(0).required("value").asDouble()).isEqualTo(10);
        var copiedId = UUID.fromString(copiedBody.path("id").asText());
        entityManager.flush();
        entityManager.clear();

        var copied = workouts.findById(copiedId).orElseThrow();
        var copiedInstance = athleteWorkouts.findByWorkout_IdAndAthlete_Id(copied.getId(), athlete.getId()).orElseThrow();
        var sourceComplex = workouts.findById(source.getId()).orElseThrow().getComplexes().get(0);
        var copiedComplex = copied.getComplexes().get(0);
        var sourceRound = sourceComplex.getRounds().get(0);
        var copiedRound = copiedComplex.getRounds().get(0);
        var sourceOccurrence = sourceRound.getExercises().get(0);
        var copiedOccurrence = copiedRound.getExercises().get(0);
        var copiedExercise = exercises.findByIdWithDetails(copiedOccurrence.getExercise().getId()).orElseThrow();

        assertThat(copied.getId()).isNotEqualTo(source.getId());
        assertThat(copied.getCreatedBy()).isEqualTo(athlete.getId());
        assertThat(copied.getType()).isEqualTo(WorkoutType.OWN);
        assertThat(copied.getStatus()).isEqualTo(WorkoutStatus.READY);
        assertThat(copiedInstance.getStatus()).isEqualTo(AthleteWorkoutStatus.NEW);
        assertThat(copiedBody.path("instanceStatus").asText()).isEqualTo(AthleteWorkoutStatus.NEW.name());

        assertThat(copiedComplex.getId()).isNotEqualTo(sourceComplex.getId());
        assertThat(copiedComplex.getPosition()).isEqualTo(sourceComplex.getPosition());
        assertThat(copiedComplex.getTimeLimitSeconds()).isEqualTo(sourceComplex.getTimeLimitSeconds());
        assertThat(copiedRound.getId()).isNotEqualTo(sourceRound.getId());
        assertThat(copiedRound.getRepeatCount()).isEqualTo(sourceRound.getRepeatCount());
        assertThat(copiedOccurrence.getId()).isNotEqualTo(sourceOccurrence.getId());
        assertThat(copiedOccurrence.getRepetitions()).isEqualTo(sourceOccurrence.getRepetitions());
        assertThat(sourceOccurrence.getMetricValues()).extracting(MetricValue::getId).containsExactly(sourceValue.getId());
        assertThat(copiedOccurrence.getMetricValues()).singleElement().satisfies(value -> {
            assertThat(value.getId()).isNotEqualTo(sourceValue.getId());
            assertThat(value.getMetric().getId()).isEqualTo(repetitions.getId());
            assertThat(value.getValue()).isEqualTo(10);
        });
        assertThat(copiedExercise.getId()).isNotEqualTo(sourceExercise.getId());
        assertThat(copiedExercise.getCreatedBy().getId()).isEqualTo(athlete.getId());
        assertThat(copiedExercise.getExerciseEquipments()).extracting(ExerciseEquipment::getId).containsExactly(equipment.getId());

        assertThat(copied.getMaterials()).hasSize(1);
        assertThat(copied.getMaterials().get(0).getTitle()).isEqualTo("Technique video");
        assertThat(participants.findById(participant.getId())).isPresent();
        assertThat(subscriptions.findById(subscription.getId())).isPresent();
        var retainedSourceResult = results.findByAthleteWorkout_Id(sourceInstance.getId()).orElseThrow();
        assertThat(retainedSourceResult.getId()).isEqualTo(sourceResult.getId());
        assertThat(retainedSourceResult.getStatus()).isEqualTo(WorkoutResultStatus.COMPLETED);
        assertThat(results.findByAthleteWorkout_Id(copiedInstance.getId())).isEmpty();
        assertThat(participants.findAll().stream().filter(item -> item.getWorkout().getId().equals(copied.getId()))).isEmpty();
    }

    @Test
    @DisplayName("Запуск и копирование требуют действительной авторизации")
    void startAndCopyRejectUnauthenticatedAndInvalidToken() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 1);

        mvc.perform(post(executionEndpoint(workout.getId())).contextPath("/api")).andExpect(status().isUnauthorized());

        mvc.perform(post(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")).andExpect(status().isUnauthorized());

        mvc.perform(post(copyEndpoint(workout.getId())).contextPath("/api")).andExpect(status().isUnauthorized());

        mvc.perform(get(executionEndpoint(workout.getId())).contextPath("/api")).andExpect(status().isUnauthorized());

        mvc.perform(delete(executionEndpoint(workout.getId())).contextPath("/api")).andExpect(status().isUnauthorized());

        assertThat(athleteWorkouts.findByWorkout_IdAndAthlete_Id(workout.getId(), athlete.getId())).isEmpty();
    }

    @Test
    @DisplayName("Недоступную тренировку нельзя запустить или скопировать")
    void inaccessibleWorkoutCannotBeStartedOrCopied() throws Exception {
        var owner = account(UserRole.ATHLETE);
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(owner, 1);

        mvc.perform(post(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isNotFound());

        mvc.perform(post(copyEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isNotFound());

        assertThat(athleteWorkouts.findByWorkout_IdAndAthlete_Id(workout.getId(), athlete.getId())).isEmpty();
    }

    @Test
    @DisplayName("Нельзя запустить тренировку, не находящуюся в READY")
    void startRejectsWorkoutThatIsNotReady() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 1, WorkoutStatus.DRAFT);

        var response = mvc.perform(post(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isConflict()).andReturn();

        var error = json.readTree(response.getResponse().getContentAsString());
        assertThat(error.path("code").asText()).isEqualTo("WORKOUT_NOT_STARTABLE");
        assertThat(athleteWorkouts.findByWorkout_IdAndAthlete_Id(workout.getId(), athlete.getId())).isEmpty();
    }

    @Test
    @DisplayName("Нельзя запустить тренировку без комплексов")
    void startRejectsWorkoutWithoutComplexes() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 0);

        var response = mvc.perform(post(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isConflict()).andReturn();

        var error = json.readTree(response.getResponse().getContentAsString());
        assertThat(error.path("code").asText()).isEqualTo("WORKOUT_HAS_NO_COMPLEXES");
        assertThat(athleteWorkouts.findByWorkout_IdAndAthlete_Id(workout.getId(), athlete.getId())).isEmpty();
    }

    @Test
    @DisplayName("Нельзя начать тренировку, если у атлета уже есть другая активная")
    void startRejectsWhenAnotherWorkoutIsActive() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var activeWorkout = ownWorkout(athlete, 1);
        var activeInstance = AthleteWorkout.newFor(activeWorkout, athlete);
        activeInstance.markInProgress(Instant.now());
        athleteWorkouts.saveAndFlush(activeInstance);

        var requestedWorkout = ownWorkout(athlete, 1);
        var response = mvc.perform(post(executionEndpoint(requestedWorkout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isConflict()).andReturn();

        var error = json.readTree(response.getResponse().getContentAsString());
        assertThat(error.path("code").asText()).isEqualTo("ACTIVE_WORKOUT_EXISTS");
        assertThat(athleteWorkouts.findById(activeInstance.getId()).orElseThrow().getStatus()).isEqualTo(AthleteWorkoutStatus.IN_PROGRESS);
        assertThat(athleteWorkouts.findByWorkout_IdAndAthlete_Id(requestedWorkout.getId(), athlete.getId())).isEmpty();
    }

    @Test
    @DisplayName("Таймер рассчитывается по сохранённому серверному времени начала этапа")
    void timerUsesPersistedServerStartTime() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 1);
        var started = start(workout.getId(), athlete);
        var instanceId = UUID.fromString(started.path("instanceId").asText());

        var execution = complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(instanceId).get(0);
        var fixedStartedAt = Instant.now().minusSeconds(90);
        execution.markInProgress(fixedStartedAt);
        complexExecutions.saveAndFlush(execution);

        var requestStartedAt = Instant.now();
        var response = mvc.perform(get(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isOk()).andReturn();
        var requestFinishedAt = Instant.now();
        var body = json.readTree(response.getResponse().getContentAsString());
        var elapsedSeconds = body.path("complexes").get(0).path("elapsedSeconds").asInt();

        var minimumElapsed = (int) Duration.between(fixedStartedAt, requestStartedAt).getSeconds();
        var maximumElapsed = (int) Duration.between(fixedStartedAt, requestFinishedAt).getSeconds();
        assertThat(elapsedSeconds).isBetween(minimumElapsed, maximumElapsed);
        assertThat(Instant.parse(body.path("complexes").get(0).path("startedAt").asText())).isEqualTo(fixedStartedAt);
    }

    @Test
    @DisplayName("Повторный старт уже выполняемой тренировки не пересоздаёт выполнение и Draft")
    void startRejectsAlreadyInProgressInstanceWithoutChangingIt() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 2);
        var firstResponse = start(workout.getId(), athlete);
        var instanceId = UUID.fromString(firstResponse.path("instanceId").asText());
        var draftId = results.findByAthleteWorkout_Id(instanceId).orElseThrow().getId();
        var executionIds = complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(instanceId).stream().map(ComplexExecution::getId).toList();

        mvc.perform(post(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isConflict());

        assertThat(athleteWorkouts.findById(instanceId).orElseThrow().getStatus()).isEqualTo(AthleteWorkoutStatus.IN_PROGRESS);
        assertThat(results.findByAthleteWorkout_Id(instanceId).orElseThrow().getId()).isEqualTo(draftId);
        assertThat(complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(instanceId)).extracting(ComplexExecution::getId).containsExactlyElementsOf(executionIds);
    }

    @Test
    @DisplayName("Нельзя повторно запустить завершённый экземпляр")
    void startRejectsDoneInstance() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 1);
        var instance = AthleteWorkout.newFor(workout, athlete);
        instance.markInProgress(Instant.now());
        instance.markDone();
        instance = athleteWorkouts.saveAndFlush(instance);

        mvc.perform(post(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isConflict());

        assertThat(athleteWorkouts.findById(instance.getId()).orElseThrow().getStatus()).isEqualTo(AthleteWorkoutStatus.DONE);
    }

    @Test
    @DisplayName("Продолжение и отмена недопустимы для экземпляра в NEW")
    void resumeAndCancelRejectNewInstance() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 1);
        var instance = athleteWorkouts.saveAndFlush(AthleteWorkout.newFor(workout, athlete));

        mvc.perform(get(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isConflict());

        mvc.perform(delete(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isConflict());

        assertThat(athleteWorkouts.findById(instance.getId()).orElseThrow().getStatus()).isEqualTo(AthleteWorkoutStatus.NEW);
        assertThat(results.findByAthleteWorkout_Id(instance.getId())).isEmpty();
    }

    @Test
    @DisplayName("После отмены тренировку можно запустить повторно с новым Draft и этапами")
    void cancelledWorkoutCanBeStartedAgainWithFreshDraftAndExecutions() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(athlete, 2);
        var firstStart = start(workout.getId(), athlete);
        var instanceId = UUID.fromString(firstStart.path("instanceId").asText());
        var oldDraftId = results.findByAthleteWorkout_Id(instanceId).orElseThrow().getId();
        var oldExecutionIds = complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(instanceId).stream().map(ComplexExecution::getId).toList();

        mvc.perform(delete(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isNoContent());
        entityManager.flush();
        entityManager.clear();

        var secondStart = start(workout.getId(), athlete);
        var secondInstanceId = UUID.fromString(secondStart.path("instanceId").asText());
        var newDraft = results.findByAthleteWorkout_Id(instanceId).orElseThrow();
        var newExecutionIds = complexExecutions.findAllByAthleteWorkout_IdOrderByPositionAsc(instanceId).stream().map(ComplexExecution::getId).toList();

        assertThat(secondInstanceId).isEqualTo(instanceId);
        assertThat(newDraft.getId()).isNotEqualTo(oldDraftId);
        assertThat(newDraft.getStatus()).isEqualTo(WorkoutResultStatus.DRAFT);
        assertThat(newExecutionIds).hasSize(2);
        assertThat(newExecutionIds.stream().noneMatch(oldExecutionIds::contains)).isTrue();
        assertThat(athleteWorkouts.findById(instanceId).orElseThrow().getStatus()).isEqualTo(AthleteWorkoutStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("Атлет не может продолжить или отменить экземпляр другого атлета")
    void athleteCannotResumeOrCancelAnotherAthletesInstance() throws Exception {
        var owner = account(UserRole.ATHLETE);
        var anotherAthlete = account(UserRole.ATHLETE);
        var workout = ownWorkout(owner, 1);
        var instance = AthleteWorkout.newFor(workout, owner);
        instance.markInProgress(Instant.now());
        instance = athleteWorkouts.saveAndFlush(instance);

        mvc.perform(get(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(anotherAthlete))).andExpect(status().isNotFound());

        mvc.perform(delete(executionEndpoint(workout.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(anotherAthlete))).andExpect(status().isNotFound());

        assertThat(athleteWorkouts.findById(instance.getId()).orElseThrow().getStatus()).isEqualTo(AthleteWorkoutStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("Повторное копирование создаёт отдельные независимые тренировки и экземпляры")
    void copyingSameWorkoutTwiceCreatesIndependentCopies() throws Exception {
        var athlete = account(UserRole.ATHLETE);
        var source = ownWorkout(athlete, 2);

        var firstResponse = mvc.perform(post(copyEndpoint(source.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isCreated()).andReturn();
        var secondResponse = mvc.perform(post(copyEndpoint(source.getId())).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isCreated()).andReturn();

        var firstId = UUID.fromString(json.readTree(firstResponse.getResponse().getContentAsString()).path("id").asText());
        var secondId = UUID.fromString(json.readTree(secondResponse.getResponse().getContentAsString()).path("id").asText());
        entityManager.flush();
        entityManager.clear();

        var firstCopy = workouts.findById(firstId).orElseThrow();
        var secondCopy = workouts.findById(secondId).orElseThrow();
        var firstInstance = athleteWorkouts.findByWorkout_IdAndAthlete_Id(firstId, athlete.getId()).orElseThrow();
        var secondInstance = athleteWorkouts.findByWorkout_IdAndAthlete_Id(secondId, athlete.getId()).orElseThrow();

        assertThat(firstId).isNotEqualTo(secondId).isNotEqualTo(source.getId());
        assertThat(firstInstance.getStatus()).isEqualTo(AthleteWorkoutStatus.NEW);
        assertThat(secondInstance.getStatus()).isEqualTo(AthleteWorkoutStatus.NEW);
        assertThat(firstCopy.getComplexes()).hasSize(2);
        assertThat(secondCopy.getComplexes()).hasSize(2);
        assertThat(firstCopy.getComplexes().get(0).getId()).isNotEqualTo(secondCopy.getComplexes().get(0).getId());
        assertThat(athleteWorkouts.findByWorkout_IdAndAthlete_Id(source.getId(), athlete.getId())).isEmpty();
    }

    private void assertInstanceStatusInListAndCard(UUID workoutId, UserAccount athlete, AthleteWorkoutStatus expectedStatus) throws Exception {
        var listResult = mvc.perform(get(WORKOUTS_API).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isOk()).andReturn();
        var list = json.readTree(listResult.getResponse().getContentAsString());
        var item = java.util.stream.StreamSupport.stream(list.path("items").spliterator(), false).filter(candidate -> candidate.path("id").asText().equals(workoutId.toString())).findFirst().orElseThrow();

        var cardResult = mvc.perform(get(WORKOUTS_API + "/" + workoutId).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isOk()).andReturn();
        var card = json.readTree(cardResult.getResponse().getContentAsString());

        assertThat(item.path("instanceStatus").asText()).isEqualTo(expectedStatus.name());
        assertThat(card.path("instanceStatus").asText()).isEqualTo(expectedStatus.name());
    }

    private JsonNode start(UUID workoutId, UserAccount athlete) throws Exception {
        var result = mvc.perform(post(executionEndpoint(workoutId)).contextPath("/api").header(HttpHeaders.AUTHORIZATION, bearer(athlete))).andExpect(status().isCreated()).andReturn();
        return json.readTree(result.getResponse().getContentAsString());
    }

    private String executionEndpoint(UUID workoutId) {
        return WORKOUTS_API + "/" + workoutId + Paths.WORKOUTS_EXECUTION;
    }

    private String copyEndpoint(UUID workoutId) {
        return WORKOUTS_API + "/" + workoutId + Paths.WORKOUTS_COPY;
    }

    private String bearer(UserAccount account) {
        return "Bearer " + jwt.issue(account, UserRole.ATHLETE).value();
    }

    private UserAccount account(UserRole role) {
        var account = UserAccount.builder().email(UUID.randomUUID() + "@integration.test").passwordHash("integration-test-password").enabled(true).roles(new HashSet<>(Set.of(role))).activeRole(role).build();
        return accounts.saveAndFlush(account);
    }

    private Workout ownWorkout(UserAccount owner, int complexCount) {
        return ownWorkout(owner, complexCount, WorkoutStatus.READY);
    }

    private Workout ownWorkout(UserAccount owner, int complexCount, WorkoutStatus status) {
        var format = formats.findById(ComplexFormatType.AMRAP).orElseThrow();
        var stage = entityManager.getReference(WorkoutStage.class, 3);
        var workout = Workout.builder().title("Integration workout " + UUID.randomUUID()).description("Workout fixture").type(WorkoutType.OWN).status(status).createdBy(owner.getId()).durationSeconds(600).build();
        for (int i = 0; i < complexCount; i++) {
            workout.addComplex(Complex.builder().position(i + 1).workoutStage(stage).complexFormat(format).timeLimitSeconds(300).build());
        }
        return workouts.saveAndFlush(workout);
    }

    private Workout assignedWorkout(UserAccount owner, Exercise exercise) {
        var format = formats.findById(ComplexFormatType.AMRAP).orElseThrow();
        var stage = entityManager.getReference(WorkoutStage.class, 3);
        var workout = Workout.builder().title("Assigned source workout").description("Workout to copy").type(WorkoutType.ASSIGNED).status(WorkoutStatus.READY).createdBy(owner.getId()).durationSeconds(600).build();

        var roundExercise = RoundExercise.builder().exercise(exercise).position(1).repetitions(12).build();
        var round = ComplexRound.builder().position(1).repeatCount(3).build();
        round.addExercise(roundExercise);

        var complex = Complex.builder().position(1).workoutStage(stage).complexFormat(format).timeLimitSeconds(600).build();
        complex.addRound(round);
        workout.addComplex(complex);
        workout.getMaterials().add(WorkoutMaterial.builder().workout(workout).workoutMaterialType(WorkoutMaterialType.LINK).title("Technique video").url("https://example.test/technique").build());

        return workouts.saveAndFlush(workout);
    }
}
