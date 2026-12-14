package ru.nsu.crossfitbuddy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.UserRole;

import java.util.UUID;

class WorkoutCreationAccessIntegrationTest extends AbstractWorkoutCreationIntegrationTest {
    @Test
    @DisplayName("Этап не найден")
    void rejectsUnknownStageFormat() throws Exception {
        var request = request(ComplexFormatType.AMRAP);
        ((ObjectNode) request.at("/stages/0")).put("workoutStageId", Integer.MAX_VALUE);
        assertInvalid(request, "stages[0].workoutStageId");
    }

    @Test
    @DisplayName("Упражнение не найдено")
    void rejectsUnknownExercise() throws Exception {
        var request = request(ComplexFormatType.AMRAP);
        ((ObjectNode) request.at("/stages/0/rounds/0/exercises/0"))
            .put("exerciseId", UUID.randomUUID().toString());
        assertInvalid(request, "stages[0].rounds[0].exercises[0].exerciseId");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("Доступ к чужому упражнению")
    void checksOtherOwnersExerciseVisibility(boolean common) throws Exception {
        UUID stranger = account(UserRole.ATHLETE);
        UUID otherExercise = database.queryForObject(
            """
            insert into exercise(name, description, created_by, is_common)
            values ('Other exercise', '', ?, ?)
            returning id
            """,
            UUID.class, stranger, common);

          database.update(
          """
          insert into exercises_equipments
              (exercise_equipment_id, general_exercise_id)
          values (?, ?)
          """,
          equipment,
          otherExercise

      );
            database.update(
        """
            insert into exercises_metrics
                (exercise_metric_id, general_exercise_id)
            values (?, ?)
            on conflict do nothing
            """,
        this.metricId,
        otherExercise);

//create table exercises_equipments (exercise_equipment_id uuid not null, general_exercise_id uuid not null);

        var request = request(ComplexFormatType.AMRAP);
        ((ObjectNode) request.at("/stages/0/rounds/0/exercises/0"))
            .put("exerciseId", otherExercise.toString());
        if (common) {
            var result = create(request, token).andExpect(status().isCreated()).andReturn();
            assertCommittedResponse(json.readTree(result.getResponse().getContentAsString()));
        } else {
            assertInvalid(request, "stages[0].rounds[0].exercises[0].exerciseId");
        }
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "createdBy", "created_by", "type", "status", "participants", "title", "scheduledAt",
            "durationMinutes"
        })
    @DisplayName("Подмена владельца")
    void rejectsClientControlledMetadata(String field) throws Exception {
        var request = request(ComplexFormatType.AMRAP);
        UUID other = account(UserRole.ATHLETE);
        switch (field) {
            case "type" -> request.put(field, "ASSIGNED");
            case "status" -> request.put(field, "COMPLETED");
            case "participants" -> request.putArray(field)
                .add(json.createObjectNode().put("athleteId", other.toString()));
            default -> request.put(field, other.toString());
        }
        var before = counts();
        create(request, token)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("code").value("INVALID_REQUEST"))
            .andExpect(jsonPath("fieldErrors[*].field", hasItem(field)));
        assertThat(counts()).isEqualTo(before);
    }

    @Test
    @DisplayName("Без авторизации")
    void rejectsUnauthenticatedRequest() throws Exception {
        var before = counts();
        mvc.perform(post(ENDPOINT).contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(request(ComplexFormatType.AMRAP))))
            .andExpect(status().isUnauthorized());
        assertThat(counts()).isEqualTo(before);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "ADMIN")
    @DisplayName("Неверная активная роль")
    void rejectsNonAthleteActiveRoleOnMultiRoleAccount(UserRole role) throws Exception {
        UUID user = account(role, UserRole.ATHLETE);
        var before = counts();
        create(request(ComplexFormatType.AMRAP), token(user, role)).andExpect(status().isForbidden());
        assertThat(counts()).isEqualTo(before);
    }

    @Test
    @DisplayName("Тренер создаёт собственную тренировку")
    void allowsTrainerOnlyAccount() throws Exception {
        UUID trainer = account(UserRole.TRAINER);
        exercise = database.queryForObject(
            """
            insert into exercise(name, description, created_by)
            values ('Trainer squat', '', ?)
            returning id
            """,
            UUID.class,
            owner
        );
        database.update("update exercise set is_common = true where id = ?", exercise);
        fillExerc();
        create(request(ComplexFormatType.AMRAP), token(trainer, UserRole.TRAINER))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("createdBy").value(trainer.toString()))
            .andExpect(jsonPath("type").value("OWN"));
    }

    @Test
    @DisplayName("Атлет не назначает тренировку")
    void rejectsAssignmentByAthlete() throws Exception {
        var request = request(ComplexFormatType.AMRAP);
        request.putArray("athleteIds").add(account(UserRole.ATHLETE).toString());
        var before = counts();
        create(request, token).andExpect(status().isForbidden());
        assertThat(counts()).isEqualTo(before);
    }

    @Test
    @DisplayName("Активная роль атлета")
    void allowsAthleteActiveRoleOnMultiRoleAccount() throws Exception {
        database.update("insert into user_roles(user_id, role) values (?, 'TRAINER')", owner);
        var result = create(request(ComplexFormatType.AMRAP), token)
            .andExpect(status().isCreated()).andReturn();
        assertCommittedResponse(json.readTree(result.getResponse().getContentAsString()));
    }

    @Test
    @DisplayName("Неверный токен")
    void rejectsInvalidTokenWithoutWrites() throws Exception {
        var before = counts();
        create(request(ComplexFormatType.AMRAP), "invalid-token").andExpect(status().isUnauthorized());
        assertThat(counts()).isEqualTo(before);
    }

    @Test
    @DisplayName("Заблокированный аккаунт")
    void rejectsDisabledAccountWithoutWrites() throws Exception {
        database.update("update user_account set enabled = false where id = ?", owner);
        var before = counts();
        create(request(ComplexFormatType.AMRAP), token).andExpect(status().isUnauthorized());
        assertThat(counts()).isEqualTo(before);
    }
}
