package ru.nsu.crossfitbuddy.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.nsu.crossfitbuddy.core.entity.Complex;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormat;
import ru.nsu.crossfitbuddy.core.entity.ComplexFormatType;
import ru.nsu.crossfitbuddy.core.entity.ComplexRound;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.ExerciseCategory;
import ru.nsu.crossfitbuddy.core.entity.ExercisesMetrics;
import ru.nsu.crossfitbuddy.core.entity.MetricsValueType;
import ru.nsu.crossfitbuddy.core.entity.RoundExercise;
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStage;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.service.JwtService;

import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkoutResultIntegrationTest extends AbstractIntegrationTest {
    @Autowired EntityManager entityManager;
    @Autowired WorkoutRepository workouts;
    @Autowired UserAccountRepository accounts;
    @Autowired JwtService jwt;
    @Autowired ObjectMapper json;

    private UserAccount athlete;
    private String token;
    private String card;
    private String execution;
    private String result;
    private UUID stageId;
    private UUID nextStageId;
    private UUID roundId;
    private UUID roundExerciseId;
    private UUID metricId;

    @BeforeEach
    void createAthlete() {
        athlete = account(UserRole.ATHLETE);
        token = jwt.issue(athlete, UserRole.ATHLETE).value();
    }

    @Test
    void savesDraftAndCompletesBothRecords() throws Exception {
        createWorkout(ComplexFormatType.AMRAP);
        startExecution();

        mvc.perform(auth(post(execution))).andExpect(status().isConflict());

        mvc.perform(body(put(result), "{\"completedRounds\":3}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("DRAFT"));
        mvc.perform(body(post(result + "/complete"), "{\"completedRounds\":3}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("EXECUTION_NOT_FINISHED"));

        entityManager.flush();
        entityManager.clear();
        mvc.perform(auth(get(card))).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.status").value("DRAFT"))
            .andExpect(jsonPath("$.result.stages[0].completedRounds").value(3));

        String completed = """
            {"completedRounds":3,"additionalRepetitions":0,"rx":false,
             "rounds":[{"roundId":"%s","iteration":1,
                        "exercises":[{"roundExerciseId":"%s","metricValues":[{"metricId":"%s","value":12.5}]}]}]}
            """.formatted(roundId, roundExerciseId, metricId);
        mvc.perform(stageCompletion(stageId, completed.replace(metricId.toString(), UUID.randomUUID().toString())))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors[*].field",
                hasItem("stage.rounds[0].exercises[0].metricValues[0].metricId")));

        mvc.perform(stageCompletion(stageId, completed))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
            .andExpect(jsonPath("$.executionFinished").value(true))
            .andExpect(jsonPath("$.draft.status").value("DRAFT"));

        mvc.perform(body(post(result + "/complete"), completed))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.executionStatus").value("DONE"));

        entityManager.flush();
        entityManager.clear();
        mvc.perform(auth(get(card))).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.status").value("COMPLETED"))
            .andExpect(jsonPath("$.result.executionStatus").value("DONE"))
            .andExpect(jsonPath("$.result.stages[0].rx").value(false))
            .andExpect(jsonPath("$.result.stages[0].rounds[0].exercises[0].metricValues[0].value").value(12.5))
            .andExpect(jsonPath("$.complexes[0].rounds[0].exercises[0].roundExerciseId")
                .value(roundExerciseId.toString()))
            .andExpect(jsonPath("$.result.comment").value("Отлично"));
        mvc.perform(body(put(result), "{}")).andExpect(status().isConflict());
    }

    @ParameterizedTest
    @CsvSource({"FOR_TIME,rx", "EMOM,completedMinutes"})
    void requiresFormatSpecificFields(ComplexFormatType format, String field) throws Exception {
        createWorkout(format);
        startExecution();
        mvc.perform(stageCompletion(stageId, "{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("stage." + field)));
    }

    @Test
    void completesStagesInOrderAndReturnsDraftAfterLastStage() throws Exception {
        createWorkout(ComplexFormatType.EMOM, true);
        startExecution();

        mvc.perform(stageCompletion(nextStageId, "{\"completedMinutes\":2}"))
            .andExpect(status().isConflict());
        mvc.perform(stageCompletion(stageId, "{\"completedMinutes\":5}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.currentComplexId").value(nextStageId.toString()))
            .andExpect(jsonPath("$.executionFinished").value(false))
            .andExpect(jsonPath("$.complexes[0].stoppedAt").isNotEmpty())
            .andExpect(jsonPath("$.complexes[1].startedAt").isNotEmpty());

        mvc.perform(stageCompletion(stageId, "{\"completedMinutes\":99}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.currentComplexId").value(nextStageId.toString()));

        mvc.perform(stageCompletion(nextStageId, "{\"completedMinutes\":2}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.executionFinished").value(true))
            .andExpect(jsonPath("$.currentComplexId").doesNotExist())
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        entityManager.flush();
        entityManager.clear();
        mvc.perform(auth(get(execution)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.executionFinished").value(true))
            .andExpect(jsonPath("$.draft.status").value("DRAFT"))
            .andExpect(jsonPath("$.draft.complexes[*].completedMinutes", hasItem(5)))
            .andExpect(jsonPath("$.draft.complexes[*].completedMinutes", hasItem(2)));
    }

    @Test
    void cancelsDraftAndProtectsAccess() throws Exception {
        createWorkout(ComplexFormatType.EMOM);
        startExecution();

        String otherAthlete = jwt.issue(account(UserRole.ATHLETE), UserRole.ATHLETE).value();
        mvc.perform(get(card).contextPath("/api").header(HttpHeaders.AUTHORIZATION, "Bearer " + otherAthlete))
            .andExpect(status().isNotFound());
        mvc.perform(delete(execution).contextPath("/api").header(HttpHeaders.AUTHORIZATION, "Bearer " + otherAthlete))
            .andExpect(status().isNotFound());

        String cancelledResult = result;
        mvc.perform(auth(delete(execution))).andExpect(status().isNoContent());
        entityManager.flush();
        entityManager.clear();
        mvc.perform(auth(get(card))).andExpect(status().isOk()).andExpect(jsonPath("$.result").doesNotExist());

        startExecution();
        mvc.perform(body(put(cancelledResult), "{\"completedMinutes\":5}")).andExpect(status().isNotFound());
        mvc.perform(auth(get(card))).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.stages").isEmpty());
    }

    private void createWorkout(ComplexFormatType format) {
        createWorkout(format, false);
    }

    private void createWorkout(ComplexFormatType format, boolean withNextStage) {
        var workout = Workout.builder().title("Workout").type(WorkoutType.OWN)
            .status(WorkoutStatus.READY).createdBy(athlete.getId()).build();
        var complex = Complex.builder().position(1).workoutStage(entityManager.getReference(WorkoutStage.class, 1))
            .complexFormat(entityManager.getReference(ComplexFormat.class, format)).build();
        var exercise = new Exercise();
        exercise.setName("Squat");
        exercise.setDescription("");
        exercise.setCategory(ExerciseCategory.values()[0]);
        exercise.setCreatedBy(athlete);
        var metric = ExercisesMetrics.builder().name("Weight")
            .metricsValueType(MetricsValueType.FLOAT).unit("kg").build();
        entityManager.persist(metric);
        metricId = metric.getId();
        exercise.setExercisesMetrics(Set.of(metric));
        entityManager.persist(exercise);
        var round = ComplexRound.builder().position(1).repeatCount(1).build();
        var occurrence = RoundExercise.builder().position(1).exercise(exercise).build();
        round.addExercise(occurrence);
        complex.addRound(round);
        workout.addComplex(complex);
        if (withNextStage) {
            var next = Complex.builder().position(2)
                .workoutStage(entityManager.getReference(WorkoutStage.class, 1))
                .complexFormat(entityManager.getReference(ComplexFormat.class, format)).build();
            workout.addComplex(next);
            workouts.saveAndFlush(workout);
            nextStageId = next.getId();
        } else {
            workouts.saveAndFlush(workout);
        }
        stageId = complex.getId();
        roundId = round.getId();
        roundExerciseId = occurrence.getId();
        card = "/api/v1/workouts/" + workout.getId();
        execution = card + "/execution";

    }

    private String startExecution() throws Exception {
        var started = mvc.perform(auth(post(execution)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.draft.status").value("DRAFT"))
            .andReturn();
        var body = json.readTree(started.getResponse().getContentAsString());
        String resultId = body.get("draft").get("resultId").asText();
        result = execution + "/result/" + resultId;
        return resultId;
    }

    private UserAccount account(UserRole role) {
        return accounts.save(UserAccount.builder().email(UUID.randomUUID() + "@example.com")
            .passwordHash("test-only").enabled(true).roles(Set.of(role)).activeRole(role).build());
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.contextPath("/api").header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder stageCompletion(UUID complexId, String fields) throws Exception {
        var stage = (ObjectNode) json.readTree(fields);
        stage.put("complexId", complexId.toString());
        return auth(post(result + "/stages/complete"))
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(stage));
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, String fields) throws Exception {
        var stage = (ObjectNode) json.readTree(fields);
        stage.put("complexId", stageId.toString());
        var payload = json.createObjectNode().put("comment", "Отлично");
        payload.putArray("stages").add(stage);
        return auth(request).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(payload));
    }
}
