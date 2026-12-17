package ru.nsu.crossfitbuddy.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.service.JwtService;

@Isolated
@Execution(ExecutionMode.SAME_THREAD)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class TrainerWorkoutResultsIntegrationTest extends AbstractIntegrationTest {

    private static final String ENDPOINT = "/api/v1/trainers/workouts";

    @Autowired
    JdbcTemplate database;

    @Autowired
    JwtService jwt;

    @Autowired
    UserAccountRepository accounts;

    private UUID trainerId;
    private UUID athleteId;
    private UUID workoutId;
    private UUID complexId;
    private String trainerToken;
    private String athleteToken;

    @BeforeEach
    void setUp() {
        database.update(
                "INSERT INTO workout_stage (id, code, name, position, created_at, updated_at) " +
                        "VALUES (1, 'TEST_STAGE', 'Test Stage', 1, NOW(), NOW()) " +
                        "ON CONFLICT (id) DO NOTHING");

        trainerId = createAccount(UserRole.TRAINER);
        athleteId = createAccount(UserRole.ATHLETE);
        trainerToken = createToken(trainerId, UserRole.TRAINER);
        athleteToken = createToken(athleteId, UserRole.ATHLETE);

        database.update(
                "INSERT INTO trainer_subscription (id, athlete_id, trainer_id, status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, 'ACTIVE', NOW(), NOW())",
                UUID.randomUUID(), athleteId, trainerId);

        workoutId = UUID.randomUUID();
        database.update(
                "INSERT INTO workout (id, title, description, type, status, created_by, created_at, updated_at) " +
                        "VALUES (?, 'Test workout', '', 'OWN', 'READY', ?, NOW(), NOW())",
                workoutId, trainerId);

        complexId = UUID.randomUUID();
        database.update(
                "INSERT INTO complex (id, workout_id, position, workout_stage_id, complex_format_type, created_at, updated_at) " +
                        "VALUES (?, ?, 1, 1, 'AMRAP', NOW(), NOW())",
                complexId, workoutId);

        UUID athleteWorkoutId = UUID.randomUUID();
        database.update(
                "INSERT INTO athlete_workout (id, workout_id, athlete_id, status, started_at, completed_at, created_at, updated_at) " +
                        "VALUES (?, ?, ?, 'DONE', NOW(), NOW(), NOW(), NOW())",
                athleteWorkoutId, workoutId, athleteId);

        UUID resultId = UUID.randomUUID();
        database.update(
                "INSERT INTO workout_result (id, athlete_workout_id, status, comment, created_at, updated_at) " +
                        "VALUES (?, ?, 'COMPLETED', 'Test comment', NOW(), NOW())",
                resultId, athleteWorkoutId);

        UUID executionId = UUID.randomUUID();
        database.update(
                "INSERT INTO athlete_complex_execution (id, athlete_workout_id, complex_id, position, status, started_at, stopped_at, duration_seconds) " +
                        "VALUES (?, ?, ?, 1, 'COMPLETED', NOW(), NOW(), 300)",
                executionId, athleteWorkoutId, complexId);

        database.update(
                "INSERT INTO workout_complex_result (id, workout_result_id, complex_execution_id, performed_as_prescribed, completed_rounds, additional_reps, elapsed_seconds, completed_minutes, total_reps) " +
                        "VALUES (?, ?, ?, true, 5, 2, NULL, NULL, NULL)",
                UUID.randomUUID(), resultId, executionId);
    }

    @Test
    void getAthleteResults_shouldReturnCompletedStages() throws Exception {
        mvc.perform(get(ENDPOINT + "/" + workoutId + "/athletes/" + athleteId + "/results")
                        .contextPath("/api")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + trainerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workoutId").value(workoutId.toString()))
                .andExpect(jsonPath("$.athleteId").value(athleteId.toString()))
                .andExpect(jsonPath("$.stages[0].complexId").value(complexId.toString()))
                .andExpect(jsonPath("$.stages[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.stages[0].format").value("AMRAP"))
                .andExpect(jsonPath("$.stages[0].result.completedRounds").value(5))
                .andExpect(jsonPath("$.stages[0].result.additionalReps").value(2))
                .andExpect(jsonPath("$.stages[0].result.performedAsPrescribed").value(true));
    }

    @Test
    void getComplexResults_shouldReturnAthletesWithResults() throws Exception {
        mvc.perform(get(ENDPOINT + "/" + workoutId + "/complexes/" + complexId + "/results")
                        .contextPath("/api")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + trainerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workoutId").value(workoutId.toString()))
                .andExpect(jsonPath("$.complexId").value(complexId.toString()))
                .andExpect(jsonPath("$.athletes[0].athleteId").value(athleteId.toString()))
                .andExpect(jsonPath("$.athletes[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.athletes[0].result.completedRounds").value(5))
                .andExpect(jsonPath("$.athletes[0].result.additionalReps").value(2));
    }

    @Test
    void getAthleteResults_shouldReturn403_whenNoActiveSubscription() throws Exception {
        database.update("DELETE FROM trainer_subscription WHERE athlete_id = ? AND trainer_id = ?",
                athleteId, trainerId);

        mvc.perform(get(ENDPOINT + "/" + workoutId + "/athletes/" + athleteId + "/results")
                        .contextPath("/api")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + trainerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void getComplexResults_shouldReturn403_whenTrainerIsNotCreator() throws Exception {
        UUID otherTrainerId = createAccount(UserRole.TRAINER);
        String otherTrainerToken = createToken(otherTrainerId, UserRole.TRAINER);
        UUID otherWorkoutId = UUID.randomUUID();
        database.update(
                "INSERT INTO workout (id, title, description, type, status, created_by, created_at, updated_at) " +
                        "VALUES (?, 'Other workout', '', 'OWN', 'READY', ?, NOW(), NOW())",
                otherWorkoutId, otherTrainerId);

        mvc.perform(get(ENDPOINT + "/" + otherWorkoutId + "/complexes/" + complexId + "/results")
                        .contextPath("/api")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + trainerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void getAthleteResults_shouldReturn403_whenUsingAthleteToken() throws Exception {
        mvc.perform(get(ENDPOINT + "/" + workoutId + "/athletes/" + athleteId + "/results")
                        .contextPath("/api")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + athleteToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void getComplexResults_shouldReturnNoResult_whenAthleteHasNoResult() throws Exception {
        UUID secondAthleteId = createAccount(UserRole.ATHLETE);
        database.update(
                "INSERT INTO trainer_subscription (id, athlete_id, trainer_id, status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, 'ACTIVE', NOW(), NOW())",
                UUID.randomUUID(), secondAthleteId, trainerId);

        UUID secondAthleteWorkoutId = UUID.randomUUID();
        database.update(
                "INSERT INTO athlete_workout (id, workout_id, athlete_id, status, started_at, completed_at, created_at, updated_at) " +
                        "VALUES (?, ?, ?, 'DONE', NOW(), NOW(), NOW(), NOW())",
                secondAthleteWorkoutId, workoutId, secondAthleteId);

        mvc.perform(get(ENDPOINT + "/" + workoutId + "/complexes/" + complexId + "/results")
                        .contextPath("/api")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + trainerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.athletes[?(@.athleteId=='" + secondAthleteId + "')].status").value("NO_RESULT"));
    }

    @Test
    void getAthleteResults_shouldReturnNotApplicable_forFreeFormat() throws Exception {
        UUID freeComplexId = UUID.randomUUID();
        database.update(
                "INSERT INTO complex (id, workout_id, position, workout_stage_id, complex_format_type, created_at, updated_at) " +
                        "VALUES (?, ?, 2, 1, 'FREE', NOW(), NOW())",
                freeComplexId, workoutId);

        mvc.perform(get(ENDPOINT + "/" + workoutId + "/athletes/" + athleteId + "/results")
                        .contextPath("/api")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + trainerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stages[?(@.complexId=='" + freeComplexId + "')].status").value("NOT_APPLICABLE"));
    }

    private UUID createAccount(UserRole role) {
        UUID id = UUID.randomUUID();
        database.update(
                "INSERT INTO user_account(id, email, password_hash, enabled, active_role) VALUES (?, ?, 'test-only', true, cast(? as user_role))",
                id, id + "@example.com", role.name());
        database.update(
                "INSERT INTO user_roles(user_id, role) VALUES (?, cast(? as user_role))",
                id, role.name());
        return id;
    }

    private String createToken(UUID id, UserRole role) {
        return jwt.issue(accounts.findById(id).orElseThrow(), role).value();
    }
}