package ru.nsu.crossfitbuddy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpHeaders;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.SubscriptionStatus;
import ru.nsu.crossfitbuddy.core.entity.UserRole;

import java.util.List;
import java.util.Set;
import java.util.UUID;

class WorkoutAssignmentIntegrationTest extends AbstractWorkoutCreationIntegrationTest {
    @BeforeEach
    void setUpTrainer() {
        owner = account(UserRole.TRAINER);
        token = token(owner, UserRole.TRAINER);
        exercise = database.queryForObject(
            """
            insert into exercise(name, description, created_by)
            values ('Trainer squat', '', ?)
            returning id
            """,
            UUID.class,
            owner
        );
    var e = exercisesRepository.findById(exercise).get();
    var equipment = getExerciseEquipmentWithOneProperty();
    equipment.setGeneralExercises(List.of(e));
    var dbEquipment = equipmentRepository.save(equipment);

    e.setExerciseEquipments(Set.of(dbEquipment));

    this.equipment = dbEquipment.getId();
    this.propertyId = dbEquipment.getEquipmentProperties().getFirst().getId();
    database.update(
        """
            insert into exercises_equipments
                (exercise_equipment_id, general_exercise_id)
            values (?, ?)
            on conflict do nothing
            """,
        this.equipment,
        exercise);
    var metric = createMetric();
    var dbMetric = metricRepository.save(metric);
    this.metricId = dbMetric.getId();

    database.update(
        """
            insert into exercises_metrics
                (exercise_metric_id, general_exercise_id)
            values (?, ?)
            on conflict do nothing
            """,
        this.metricId,
        exercise);

    }

  
    @Test
    @DisplayName("Отдельный экземпляр для каждого активного подписчика")
    void assignsIndependentCopiesToActiveSubscribers() throws Exception {
        var firstAthlete = account(UserRole.ATHLETE);
        var secondAthlete = account(UserRole.ATHLETE);
        subscribe(firstAthlete, SubscriptionStatus.ACTIVE);
        subscribe(secondAthlete, SubscriptionStatus.ACTIVE);

        var request = request(ComplexFormatType.AMRAP).put("name", "Назначение");
        request.putArray("athleteIds")
            .add(firstAthlete.toString())
            .add(secondAthlete.toString());

        var result = create(request, token)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("createdBy").value(owner.toString()))
            .andExpect(jsonPath("type").value("OWN"))
            .andExpect(jsonPath("status").value("READY"))
            .andReturn();
        var sourceId = UUID.fromString(json.readTree(result.getResponse().getContentAsString())
            .required("id").asText());

        var copies = database.queryForList(
            """
            select id, created_by, type::text as type, status::text as status
            from workout
            where source_workout_id = ?
            order by id
            """,
            sourceId
        );
        assertThat(copies).hasSize(2);
        assertThat(copies).allSatisfy(copy -> {
            assertThat(copy.get("created_by")).isEqualTo(owner);
            assertThat(copy.get("type")).isEqualTo("ASSIGNED");
            assertThat(copy.get("status")).isEqualTo("READY");
        });
        assertThat(database.queryForList(
            """
            select participant.trainer_id, participant.athlete_id
            from workout_participant participant
            join workout on workout.id = participant.workout_id
            where workout.source_workout_id = ?
            order by participant.athlete_id
            """,
            sourceId
        )).extracting(row -> row.get("trainer_id"), row -> row.get("athlete_id"))
            .containsExactlyInAnyOrder(
                tuple(owner, firstAthlete),
                tuple(owner, secondAthlete)
            );
        assertThat(database.queryForObject(
            """
            select count(distinct complex.id)
            from complex
            join workout on workout.id = complex.workout_id
            where workout.id = ? or workout.source_workout_id = ?
            """,
            Integer.class,
            sourceId,
            sourceId
        )).isEqualTo(3);
        assertThat(database.queryForList(
            """
            select instance.status, instance.athlete_id
            from athlete_workout instance
            join workout on workout.id = instance.workout_id
            where workout.source_workout_id = ?
            order by instance.athlete_id
            """,
            sourceId
        )).extracting(row -> row.get("status"), row -> row.get("athlete_id"))
            .containsExactlyInAnyOrder(
                tuple("NEW", firstAthlete),
                tuple("NEW", secondAthlete)
            );

        assertAssignedWorkoutVisible(firstAthlete);
        assertAssignedWorkoutVisible(secondAthlete);
        assertOnlySourceVisibleToTrainer();
    }

    @Test
    @DisplayName("Пустой список сохраняет собственную тренировку тренера")
    void createsOwnTrainerWorkoutWithoutAssignments() throws Exception {
        var request = request(ComplexFormatType.FREE);
        request.putArray("athleteIds");

        var result = create(request, token)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("type").value("OWN"))
            .andReturn();
        var sourceId = UUID.fromString(json.readTree(result.getResponse().getContentAsString())
            .required("id").asText());

        assertThat(database.queryForObject(
            "select count(*) from workout where source_workout_id = ?",
            Integer.class,
            sourceId
        )).isZero();
        assertThat(database.queryForObject(
            "select count(*) from athlete_workout where workout_id = ?",
            Integer.class,
            sourceId
        )).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = SubscriptionStatus.class, names = "ACTIVE", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("Назначение требует активную подписку")
    void rejectsInactiveSubscription(SubscriptionStatus status) throws Exception {
        var athlete = account(UserRole.ATHLETE);
        subscribe(athlete, status);
        var request = withAthlete(request(ComplexFormatType.EMOM), athlete);
        var before = counts();

        create(request, token)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("code").value("SUBSCRIPTION_NOT_ACTIVE"));

        assertThat(counts()).isEqualTo(before);
    }

    @Test
    @DisplayName("Отсутствующая подписка отклоняет всё назначение")
    void rejectsMissingSubscriptionWithoutPartialWrites() throws Exception {
        var activeAthlete = account(UserRole.ATHLETE);
        var unrelatedAthlete = account(UserRole.ATHLETE);
        subscribe(activeAthlete, SubscriptionStatus.ACTIVE);
        var request = request(ComplexFormatType.FOR_TIME);
        request.putArray("athleteIds")
            .add(activeAthlete.toString())
            .add(unrelatedAthlete.toString());
        var before = counts();

        create(request, token)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("code").value("SUBSCRIPTION_NOT_ACTIVE"));

        assertThat(counts()).isEqualTo(before);
    }

    @Test
    @DisplayName("Аккаунт с двумя ролями назначает тренировку себе")
    void supportsSelfAssignmentForDualRoleAccount() throws Exception {
        owner = account(UserRole.ATHLETE, UserRole.TRAINER);
        token = token(owner, UserRole.TRAINER);
        exercise = database.queryForObject(
                    """
                    insert into exercise(name, description, created_by)
                    values ('Trainer squat', '', ?)
                    returning id
                    """,
                    UUID.class,
                    owner
                );
    var e = exercisesRepository.findById(exercise).get();
    var equipment = getExerciseEquipmentWithOneProperty();
    equipment.setGeneralExercises(List.of(e));
    var dbEquipment = equipmentRepository.save(equipment);

    e.setExerciseEquipments(Set.of(dbEquipment));

    this.equipment = dbEquipment.getId();
    this.propertyId = dbEquipment.getEquipmentProperties().getFirst().getId();
    database.update(
        """
            insert into exercises_equipments
                (exercise_equipment_id, general_exercise_id)
            values (?, ?)
            on conflict do nothing
            """,
        this.equipment,
        exercise);
    var metric = createMetric();
    var dbMetric = metricRepository.save(metric);
    this.metricId = dbMetric.getId();

    database.update(
        """
            insert into exercises_metrics
                (exercise_metric_id, general_exercise_id)
            values (?, ?)
            on conflict do nothing
            """,
        this.metricId,
        exercise);

        database.update("update exercise set created_by = ? where id = ?", owner, exercise);
        subscribe(owner, SubscriptionStatus.ACTIVE);

        create(withAthlete(request(ComplexFormatType.AMRAP), owner), token)
            .andExpect(status().isCreated());

        mvc.perform(get(ENDPOINT).contextPath("/api")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(owner, UserRole.ATHLETE))
                .param("source", "ASSIGNED"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("totalElements").value(1))
            .andExpect(jsonPath("items[0].source").value("ASSIGNED"))
            .andExpect(jsonPath("items[0].instanceStatus").value("NEW"));
    }

    @Test
    @DisplayName("Статусы назначенных экземпляров изменяются независимо")
    void keepsAssignedInstanceStatusesIndependent() throws Exception {
        var firstAthlete = account(UserRole.ATHLETE);
        var secondAthlete = account(UserRole.ATHLETE);
        subscribe(firstAthlete, SubscriptionStatus.ACTIVE);
        subscribe(secondAthlete, SubscriptionStatus.ACTIVE);

        var request = request(ComplexFormatType.AMRAP);
        request.putArray("athleteIds")
            .add(firstAthlete.toString())
            .add(secondAthlete.toString());
        var result = create(request, token).andExpect(status().isCreated()).andReturn();
        var sourceId = UUID.fromString(json.readTree(result.getResponse().getContentAsString())
            .required("id").asText());
        var firstWorkout = assignedWorkoutId(sourceId, firstAthlete);

        mvc.perform(post(ENDPOINT + "/{id}/execution", firstWorkout)
                .contextPath("/api")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(firstAthlete, UserRole.ATHLETE)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("status").value("IN_PROGRESS"));

        assertInstanceStatus(firstAthlete, "IN_PROGRESS");
        assertInstanceStatus(secondAthlete, "NEW");
    }

    private ObjectNode withAthlete(ObjectNode request, UUID athleteId) {
        request.putArray("athleteIds").add(athleteId.toString());
        return request;
    }

    private void subscribe(UUID athleteId, SubscriptionStatus status) {
        database.update(
            """
            insert into trainer_subscription(trainer_id, athlete_id, status)
            values (?, ?, cast(? as subscription_status))
            """,
            owner,
            athleteId,
            status.name()
        );
    }

    private void assertAssignedWorkoutVisible(UUID athleteId) throws Exception {
        mvc.perform(get(ENDPOINT).contextPath("/api")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(athleteId, UserRole.ATHLETE)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("totalElements").value(1))
            .andExpect(jsonPath("items[0].source").value("ASSIGNED"))
            .andExpect(jsonPath("items[0].status").value("READY"))
            .andExpect(jsonPath("items[0].instanceStatus").value("NEW"));
    }

    private void assertOnlySourceVisibleToTrainer() throws Exception {
        mvc.perform(get(ENDPOINT).contextPath("/api")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("totalElements").value(1))
            .andExpect(jsonPath("items[0].source").value("OWN"));
    }

    private UUID assignedWorkoutId(UUID sourceId, UUID athleteId) {
        return database.queryForObject(
            """
            select workout.id
            from workout
            join workout_participant participant on participant.workout_id = workout.id
            where workout.source_workout_id = ? and participant.athlete_id = ?
            """,
            UUID.class,
            sourceId,
            athleteId
        );
    }

    private void assertInstanceStatus(UUID athleteId, String expectedStatus) throws Exception {
        mvc.perform(get(ENDPOINT).contextPath("/api")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(athleteId, UserRole.ATHLETE))
                .param("source", "ASSIGNED"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("totalElements").value(1))
            .andExpect(jsonPath("items[0].instanceStatus").value(expectedStatus));
    }
}
