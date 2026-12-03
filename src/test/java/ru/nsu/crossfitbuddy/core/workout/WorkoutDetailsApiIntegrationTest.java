package ru.nsu.crossfitbuddy.core.workout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import ru.nsu.crossfitbuddy.core.controller.Paths;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormat;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.ComplexRound;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.ExerciseCategory;
import ru.nsu.crossfitbuddy.core.entity.RoundExercise;
import ru.nsu.crossfitbuddy.core.entity.SubscriptionStatus;
import ru.nsu.crossfitbuddy.core.entity.TrainerSubscription;
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutMaterial;
import ru.nsu.crossfitbuddy.core.entity.WorkoutMaterialType;
import ru.nsu.crossfitbuddy.core.entity.WorkoutParticipant;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStage;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.repository.TrainerSubscriptionRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutParticipantRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.service.JwtService;
import ru.nsu.crossfitbuddy.integration.AbstractIntegrationTest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ru.nsu.crossfitbuddy.core.entity.UserRole.ATHLETE;
import static ru.nsu.crossfitbuddy.core.entity.UserRole.TRAINER;

@Import(WorkoutFixtureConfiguration.class)
class WorkoutDetailsApiIntegrationTest extends AbstractIntegrationTest {
    static final Instant DAY = Instant.parse("2026-11-09T00:00:00Z");

    @Autowired UserAccountRepository accounts;
    @Autowired WorkoutRepository workouts;
    @Autowired WorkoutParticipantRepository participants;
    @Autowired TrainerSubscriptionRepository subscriptions;
    @Autowired JwtService jwt;
    @Autowired WorkoutFixtureConfiguration.FixtureTime time;
    @Autowired PlatformTransactionManager txManager;
    @PersistenceContext EntityManager em;

    private final List<UUID> accountIds = new ArrayList<>();
    private final List<UUID> workoutIds = new ArrayList<>();
    private final List<UUID> participantIds = new ArrayList<>();
    private final List<UUID> subscriptionIds = new ArrayList<>();

    @DisplayName("Владелец получает карточку с комплексами, упражнениями и материалами без приватных полей")
    @Test
    void ownWorkoutReturnsFullCardWithoutPrivateFields() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var workout = workout(athlete, WorkoutType.OWN, WorkoutStatus.READY, "AMRAP для всего тела", DAY);

        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            var amrap = new ComplexFormat(ComplexFormatType.AMRAP, "AMRAP", "AMRAP описание");
            var wod = WorkoutStage.builder().id(3).code("WOD").name("WOD").build();
            var burpee = new Exercise();
            burpee.setName("Приседания");
            burpee.setDescription("Описание приседания");
            burpee.setCategory(ExerciseCategory.CARDIO);
            burpee.setCommon(true);
            em.persist(burpee);

            var complex = Complex.builder()
                    .workout(workout).workoutStage(wod).complexFormat(amrap)
                    .timeLimitSeconds(600).targetRounds(5).intervalSeconds(30)
                    .build();
            em.persist(complex);

            var round = ComplexRound.builder()
                    .complex(complex).position(1).repeatCount(3)
                    .build();
            em.persist(round);

            var roundExercise = RoundExercise.builder()
                    .round(round).exercise(burpee).position(1)
                    .repetitions(10)
                    .weightKg(new BigDecimal("60.00"))
                    .notes("Без прыжка")
                    .build();
            em.persist(roundExercise);

            em.persist(WorkoutMaterial.builder()
                    .workout(workout)
                    .workoutMaterialType(WorkoutMaterialType.VIDEO)
                    .title("Демонстрация")
                    .url("https://youtu.be/demo")
                    .build());

            em.flush();
            em.clear();
        });

        var token = token(athlete, ATHLETE);

        // When
        var response = getById(token, workout.getId());

        // Then
        response.andExpect(status().isOk());

        var body = parseBody(response);

        assertThat(body.path("id").asText()).isEqualTo(workout.getId().toString());
        assertThat(body.path("title").asText()).isEqualTo("AMRAP для всего тела");
        assertThat(body.path("status").asText()).isEqualTo("READY");
        assertThat(body.path("actions").path("canEdit").asBoolean()).isTrue();
        assertThat(body.path("actions").path("canDelete").asBoolean()).isTrue();
        assertThat(body.path("durationSec").asInt()).isEqualTo(600);

        // Then (complexes)
        assertThat(body.path("complexes")).hasSize(1);
        var stageJson = body.path("complexes").get(0);
        assertThat(stageJson.path("complexFormat").asText()).isEqualTo("AMRAP");
        assertThat(stageJson.path("workoutStage").asText()).isEqualTo("WOD");
        assertThat(stageJson.path("timeLimitSeconds").asInt()).isEqualTo(600);
        assertThat(stageJson.path("targetRounds").asInt()).isEqualTo(5);
        assertThat(stageJson.path("intervalSeconds").asInt()).isEqualTo(30);

        // Then (rounds)
        assertThat(stageJson.path("rounds")).hasSize(1);
        var roundJson = stageJson.path("rounds").get(0);
        assertThat(roundJson.path("position").asInt()).isEqualTo(1);
        assertThat(roundJson.path("repeatCount").asInt()).isEqualTo(3);

        // Then (exercises)
        assertThat(roundJson.path("exercises")).hasSize(1);
        var exerciseJson = roundJson.path("exercises").get(0);
        assertThat(exerciseJson.path("name").asText()).isEqualTo("Приседания");
        assertThat(exerciseJson.path("position").asInt()).isEqualTo(1);
        assertThat(exerciseJson.path("repetitions").asInt()).isEqualTo(10);
        assertThat(exerciseJson.path("weightKg").decimalValue())
                .isEqualByComparingTo("60.00");
        assertThat(exerciseJson.path("notes").asText()).isEqualTo("Без прыжка");

        // Then (materials)
        assertThat(body.path("materials")).hasSize(1);
        var materialJson = body.path("materials").get(0);
        assertThat(materialJson.path("type").asText()).isEqualTo("VIDEO");
        assertThat(materialJson.path("title").asText()).isEqualTo("Демонстрация");
        assertThat(materialJson.path("url").asText()).isEqualTo("https://youtu.be/demo");

        // Then (приватных полей нет)
        assertNoPrivateFields(body);

        Set<String> stageFields = new HashSet<>();
        stageJson.fieldNames().forEachRemaining(stageFields::add);
        assertThat(stageFields).doesNotContain("workout");

        Set<String> roundFields = new HashSet<>();
        roundJson.fieldNames().forEachRemaining(roundFields::add);
        assertThat(roundFields).doesNotContain("complex");

        Set<String> exerciseFields = new HashSet<>();
        exerciseJson.fieldNames().forEachRemaining(exerciseFields::add);
        assertThat(exerciseFields).doesNotContain("round", "exercise");
    }

    @DisplayName("TRAINER видит свою карточку")
    @Test
    void trainerSeesOwnWorkout() throws Exception {
        var trainer = account(TRAINER);
        var own = workout(trainer, WorkoutType.OWN, WorkoutStatus.READY, "Своя", DAY);
        getById(token(trainer, TRAINER), own.getId())
                .andExpect(status().isOk());
    }

    @DisplayName("TRAINER видит назначенную тренировку своего атлета при ACTIVE-подписке")
    @Test
    void trainerSeesAssignedOfAthleteWithActiveSubscription() throws Exception {
        var trainer = account(TRAINER);
        var athlete = account(ATHLETE);
        var assigned = workout(trainer, WorkoutType.ASSIGNED, WorkoutStatus.READY, "План", DAY);
        participant(assigned, trainer, athlete);
        subscribe(trainer, athlete, SubscriptionStatus.ACTIVE);

        getById(token(trainer, TRAINER), assigned.getId())
                .andExpect(status().isOk());
    }

    @DisplayName("Атлет видит назначенную карточку только при ACTIVE-подписке на тренера-автора")
    @ParameterizedTest
    @EnumSource(SubscriptionStatus.class)
    void assignedVisibleOnlyWithActiveSubscriptionToSameTrainer(SubscriptionStatus status) throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        var assigned = workout(trainer, WorkoutType.ASSIGNED, WorkoutStatus.READY, "План", DAY);
        participant(assigned, trainer, athlete);
        subscribe(trainer, athlete, status);
        var token = token(athlete, ATHLETE);

        // When / Then
        if (status == SubscriptionStatus.ACTIVE) {
            var response = getById(token, assigned.getId());
            response.andExpect(status().isOk());
            var body = parseBody(response);
            assertThat(body.path("id").asText()).isEqualTo(assigned.getId().toString());
            assertNoPrivateFields(body);
        } else {
            var response = getById(token, assigned.getId());
            response.andExpect(status().isNotFound());
            var body = parseBody(response);
            assertThat(body.path("code").asText()).isEqualTo("WORKOUT_NOT_FOUND");
        }
    }

    @DisplayName("Подписка на другого тренера не открывает назначение")
    @Test
    void assignmentRequiresSubscriptionToTheSameTrainer() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var authorTrainer = account(TRAINER);
        var otherTrainer = account(TRAINER);
        var assigned = workout(authorTrainer, WorkoutType.ASSIGNED, WorkoutStatus.READY, "План", DAY);
        participant(assigned, authorTrainer, athlete);
        subscribe(otherTrainer, athlete, SubscriptionStatus.ACTIVE);
        subscribe(authorTrainer, athlete, SubscriptionStatus.CANCELLED);

        // When / Then
        var response = getById(token(athlete, ATHLETE), assigned.getId());
        response.andExpect(status().isNotFound());
        var body = parseBody(response);
        assertThat(body.path("code").asText()).isEqualTo("WORKOUT_NOT_FOUND");
    }

    @DisplayName("Shared виден только участнику")
    @Test
    void sharedVisibleOnlyToParticipant() throws Exception {
        // Given
        var participantAthlete = account(ATHLETE);
        var strangerAthlete = account(ATHLETE);
        var trainer = account(TRAINER);
        var shared = workout(trainer, WorkoutType.SHARED, WorkoutStatus.READY, "Общая", DAY);
        participant(shared, null, participantAthlete);

        // When / Then
        var ok = getById(token(participantAthlete, ATHLETE), shared.getId());
        ok.andExpect(status().isOk());
        var okBody = parseBody(ok);
        assertThat(okBody.path("id").asText()).isEqualTo(shared.getId().toString());
        assertNoPrivateFields(okBody);
        assertThat(okBody.path("actions").path("canEdit").asBoolean()).isFalse();
        assertThat(okBody.path("actions").path("canDelete").asBoolean()).isFalse();

        var denied = getById(token(strangerAthlete, ATHLETE), shared.getId());
        denied.andExpect(status().isNotFound());
        var deniedBody = parseBody(denied);
        assertThat(deniedBody.path("code").asText()).isEqualTo("WORKOUT_NOT_FOUND");
    }

    @DisplayName("Своя карточка видна в DRAFT")
    @Test
    void ownDraftVisibleToOwner() throws Exception {
        var athlete = account(ATHLETE);
        var own = workout(athlete, WorkoutType.OWN, WorkoutStatus.DRAFT, "Черновик", DAY);

        var response = getById(token(athlete, ATHLETE), own.getId());
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(body.path("id").asText()).isEqualTo(own.getId().toString());
        assertThat(body.path("status").asText()).isEqualTo("DRAFT");
        assertThat(body.path("actions").path("canEdit").asBoolean()).isFalse();
        assertThat(body.path("actions").path("canDelete").asBoolean()).isTrue();
    }

    @DisplayName("Черновики assigned и shared не видны атлету")
    @Test
    void draftAssignedAndSharedHiddenFromAthlete() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        var assignedDraft = workout(trainer, WorkoutType.ASSIGNED, WorkoutStatus.DRAFT, "Назначенный черновик", DAY);
        var sharedDraft = workout(trainer, WorkoutType.SHARED, WorkoutStatus.DRAFT, "Общий черновик", DAY);
        participant(assignedDraft, trainer, athlete);
        participant(sharedDraft, null, athlete);
        subscribe(trainer, athlete, SubscriptionStatus.ACTIVE);
        var token = token(athlete, ATHLETE);

        // When / Then
        getById(token, assignedDraft.getId()).andExpect(status().isNotFound());
        getById(token, sharedDraft.getId()).andExpect(status().isNotFound());
    }

    @DisplayName("Отсутствующая и недоступная карточки возвращают одинаковый ответ")
    @Test
    void missingAndInaccessibleReturnSameResponse() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var foreignTrainer = account(TRAINER);
        var foreignWorkout = workout(foreignTrainer, WorkoutType.OWN, WorkoutStatus.READY, "Чужая", DAY);
        var token = token(athlete, ATHLETE);

        // When
        var missing = getById(token, UUID.randomUUID());
        var noAccess = getById(token, foreignWorkout.getId());

        // Then
        missing.andExpect(status().isNotFound());
        noAccess.andExpect(status().isNotFound());

        var missingBody = parseBody(missing);
        var noAccessBody = parseBody(noAccess);

        assertThat(missingBody.path("code").asText()).isEqualTo("WORKOUT_NOT_FOUND");
        assertThat(noAccessBody.path("code").asText()).isEqualTo("WORKOUT_NOT_FOUND");
        assertThat(missingBody.path("message").asText())
                .isEqualTo(noAccessBody.path("message").asText());
    }

    @DisplayName("durationSec == сумма timeLimitSeconds всех стадий")
    @Test
    void durationIsSumOfAllStagesWhenAllHaveTimeLimit() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var workout = workout(athlete, WorkoutType.OWN, WorkoutStatus.READY, "Две стадии", DAY);

        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            var amrap = new ComplexFormat(ComplexFormatType.AMRAP, "AMRAP", "AMRAP описание");
            var wod = WorkoutStage.builder().id(1).code("WOD").name("WOD").build();

            em.persist(Complex.builder()
                    .workout(workout).workoutStage(wod).complexFormat(amrap)
                    .timeLimitSeconds(300)
                    .build());
            em.persist(Complex.builder()
                    .workout(workout).workoutStage(wod).complexFormat(amrap)
                    .timeLimitSeconds(200)
                    .build());
            em.flush();
            em.clear();
        });

        // When
        var response = getById(token(athlete, ATHLETE), workout.getId());

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(body.has("durationSec")).isTrue();
        assertThat(body.path("durationSec").isNull()).isFalse();
        assertThat(body.path("durationSec").asInt()).isEqualTo(500);
        assertThat(body.path("complexes")).hasSize(2);
    }

    @DisplayName("durationSec = null, если хотя бы у одной стадии нет timeLimitSeconds")
    @Test
    void durationIsNullWhenAnyStageHasNoTimeLimit() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var workout = workout(athlete, WorkoutType.OWN, WorkoutStatus.READY, "Частично с лимитом", DAY);

        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            var amrap = new ComplexFormat(ComplexFormatType.AMRAP, "AMRAP", "AMRAP описание");
            var wod = WorkoutStage.builder().id(1).code("WOD").name("WOD").build();

            em.persist(Complex.builder()
                    .workout(workout).workoutStage(wod).complexFormat(amrap)
                    .timeLimitSeconds(300)
                    .build());
            em.persist(Complex.builder()
                    .workout(workout).workoutStage(wod).complexFormat(amrap)
                    .timeLimitSeconds(null)
                    .build());
            em.flush();
            em.clear();
        });

        // When
        var response = getById(token(athlete, ATHLETE), workout.getId());

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        var duration = body.path("durationSec");
        assertThat(duration.isMissingNode() || duration.isNull()).isTrue();
        assertThat(body.path("complexes")).hasSize(2);
        var nullLimit = false;
        for (var s : body.path("complexes")) {
            if (s.path("timeLimitSeconds").isNull() || s.path("timeLimitSeconds").isMissingNode()) {
                nullLimit = true;
            }
        }
        assertThat(nullLimit).isTrue();
    }

    @DisplayName("materials == пустой массив, если у тренировки нет материалов")
    @Test
    void materialsEmptyArrayWhenNonePresent() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var workout = workout(athlete, WorkoutType.OWN, WorkoutStatus.READY, "Без материалов", DAY);

        // When
        var response = getById(token(athlete, ATHLETE), workout.getId());

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);

        assertThat(body.has("materials")).isTrue();
        assertThat(body.path("materials").isArray()).isTrue();
        assertThat(body.path("materials").isNull()).isFalse();
        assertThat(body.path("materials")).isEmpty();
    }

    @DisplayName("Без токена - 401")
    @Test
    void noTokenUnauthorized() throws Exception {
        var athlete = account(ATHLETE);
        var own = workout(athlete, WorkoutType.OWN, WorkoutStatus.DRAFT, "Title", DAY);

        getById(null, own.getId())
                .andExpect(status().isUnauthorized());
    }

    private UserAccount account(UserRole... roles) {
        var result = accounts.saveAndFlush(UserAccount.builder()
                .email(UUID.randomUUID() + "@workout.test")
                .passwordHash("unused").enabled(true)
                .roles(new HashSet<>(List.of(roles)))
                .activeRole(roles[0])
                .build());
        accountIds.add(result.getId());
        return result;
    }

    private Workout workout(UserAccount creator, WorkoutType type,
                            WorkoutStatus status, String title, Instant date) {
        time.set(date);
        var result = workouts.saveAndFlush(Workout.builder()
                .createdBy(creator.getId())
                .type(type).status(status).title(title)
                .build());
        workoutIds.add(result.getId());
        return result;
    }

    private void assertNoPrivateFields(JsonNode body) {
        Set<String> top = new HashSet<>();
        body.fieldNames().forEachRemaining(top::add);
        assertThat(top).doesNotContain(
                "createdBy", "participants", "sharedWith", "updatedAt", "createdAt");
    }

    private WorkoutParticipant participant(Workout workout, UserAccount trainer, UserAccount athlete) {
        var result = participants.saveAndFlush(WorkoutParticipant.builder()
                .workout(workout).trainer(trainer).athlete(athlete).build());
        participantIds.add(result.getId());
        return result;
    }

    private TrainerSubscription subscribe(UserAccount trainer, UserAccount athlete, SubscriptionStatus status) {
        var result = subscriptions.saveAndFlush(TrainerSubscription.builder()
                .trainer(trainer).athlete(athlete).status(status).build());
        subscriptionIds.add(result.getId());
        return result;
    }

    private String token(UserAccount account, UserRole role) {
        return jwt.issue(account, role).value();
    }

    private ResultActions getById(String token, UUID id) throws Exception {
        var request = get(Paths.WORKOUTS + "/" + id);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request);
    }

    private JsonNode parseBody(ResultActions response) throws Exception {
        var json = response.andReturn().getResponse().getContentAsString();
        return new ObjectMapper().readTree(json);
    }

    @AfterEach
    void cleanup() {
        subscriptions.deleteAllByIdInBatch(subscriptionIds);
        participants.deleteAllByIdInBatch(participantIds);
        workouts.deleteAllByIdInBatch(workoutIds);
        accountIds.forEach(accounts::deleteById);
    }
}
