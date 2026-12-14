package ru.nsu.crossfitbuddy.core.workout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import ru.nsu.crossfitbuddy.core.controller.Paths;
import ru.nsu.crossfitbuddy.core.dto.request.WorkoutSortingKey;
import ru.nsu.crossfitbuddy.core.entity.*;
import ru.nsu.crossfitbuddy.core.repository.*;
import ru.nsu.crossfitbuddy.core.service.JwtService;
import ru.nsu.crossfitbuddy.core.service.WorkoutCopyService;
import ru.nsu.crossfitbuddy.integration.AbstractIntegrationTest;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ru.nsu.crossfitbuddy.core.entity.UserRole.*;
import static ru.nsu.crossfitbuddy.core.entity.WorkoutStatus.*;
import static ru.nsu.crossfitbuddy.core.entity.WorkoutType.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@Import(WorkoutFixtureConfiguration.class)
class WorkoutApiIntegrationTest extends AbstractIntegrationTest {
    static final Instant DAY = Instant.parse("2026-11-09T00:00:00Z");

    @Autowired UserAccountRepository accounts;
    @Autowired WorkoutRepository workouts;
    @Autowired WorkoutParticipantRepository participants;
    @Autowired TrainerSubscriptionRepository subscriptions;
    @Autowired JwtService jwt;
    @Autowired WorkoutFixtureConfiguration.FixtureTime time;
    @Autowired EntityManagerFactory factory;

    private final List<UUID> accountIds = new ArrayList<>();
    private final List<UUID> workoutIds = new ArrayList<>();
    private final List<UUID> participantIds = new ArrayList<>();
    private final List<UUID> subscriptionIds = new ArrayList<>();

    @DisplayName("Атлет получает свои, назначенные и предоставленные ему тренировки")
    @Test
    void returnsOwnAssignedAndExplicitlySharedWithRelativeSources() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        var foreignAthlete = account(ATHLETE);
        var ownDraft = workout(athlete, ASSIGNED, DRAFT, "Моя", DAY.plusSeconds(3));
        var assigned = workout(trainer, ASSIGNED, READY, "Назначенная", DAY.plusSeconds(2));
        var shared = workout(trainer, SHARED, COMPLETED, "Общая", DAY.plusSeconds(1));
        participant(assigned, trainer, athlete);
        participant(shared, null, athlete);
        participant(shared, null, athlete);
        subscribe(trainer, athlete, SubscriptionStatus.ACTIVE);
        participant(workout(trainer, OWN, READY, "Чужая own", DAY), trainer, athlete);
        participant(workout(trainer, SHARED, DRAFT, "Черновик", DAY), null, athlete);
        participant(workout(trainer, ASSIGNED, DRAFT, "Назначенный черновик", DAY), trainer, athlete);
        workout(trainer, SHARED, READY, "Не опубликована всем", DAY);
        participant(workout(trainer, SHARED, READY, "Другому атлету", DAY), null, foreignAthlete);
        String token = token(athlete, ATHLETE);

        // When
        var response = getAction(token, params());

        // Then
        response.andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));

        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(
                ownDraft.getId().toString(),
                assigned.getId().toString(),
                shared.getId().toString()
        );
        assertThat(body.path("totalElements").asInt()).isEqualTo(3);
        assertThat(body.path("items").get(0).path("source").asText()).isEqualTo("OWN");
        assertThat(body.path("items").get(1).path("source").asText()).isEqualTo("ASSIGNED");
        assertThat(body.path("items").get(2).path("source").asText()).isEqualTo("SHARED");
        Set<String> fields = new HashSet<>();
        body.path("items").get(0).fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("id", "title", "date", "status", "source", "instanceStatus");
        assertThat(body.path("items").get(0).path("instanceStatus").asText()).isEqualTo("NEW");
    }

    @DisplayName("Назначение видно только при активной подписке на тренера из назначения")
    @ParameterizedTest
    @EnumSource(SubscriptionStatus.class)
    void checksSubscriptionForTheExactAssignmentPair(SubscriptionStatus status) throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        var author = account(TRAINER);
        var otherAthlete = account(ATHLETE);
        var assigned = workout(author, ASSIGNED, READY, "План", DAY);
        participant(assigned, trainer, athlete);
        subscribe(trainer, athlete, status);
        subscribe(author, athlete, SubscriptionStatus.ACTIVE);
        subscribe(trainer, otherAthlete, SubscriptionStatus.ACTIVE);
        var noAssignment = workout(author, ASSIGNED, READY, "Нет назначения", DAY);
        participant(noAssignment, trainer, otherAthlete);
        var noTrainer = workout(author, ASSIGNED, READY, "Нет тренера", DAY);
        participant(noTrainer, null, athlete);
        var token = token(athlete, ATHLETE);

        // When
        var response = getAction(token, params("source", "ASSIGNED"));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactlyElementsOf(status == SubscriptionStatus.ACTIVE
                ? List.of(assigned.getId().toString()) : List.of());
    }

    @DisplayName("При нескольких назначениях доступная тренировка возвращается один раз")
    @Test
    void usesAnyMatchingActiveAssignmentWithoutMultiplyingResults() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var firstTrainer = account(TRAINER);
        var secondTrainer = account(TRAINER);
        var assigned = workout(firstTrainer, ASSIGNED, READY, "План", DAY);
        participant(assigned, firstTrainer, athlete);
        participant(assigned, secondTrainer, athlete);
        subscribe(firstTrainer, athlete, SubscriptionStatus.CANCELLED);
        subscribe(secondTrainer, athlete, SubscriptionStatus.ACTIVE);

        // When
        var response = getAction(token(athlete, ATHLETE), params("size", "1"));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(assigned.getId().toString());
        assertThat(body.path("totalElements").asInt()).isEqualTo(1);
    }

    @DisplayName("После отмены подписки из двух тренировок остаётся предоставленная")
    @Test
    void revokesAssignedButKeepsSharedAfterSubscriptionCancellation() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        var assigned = workout(trainer, ASSIGNED, READY, "План", DAY);
        var shared = workout(trainer, SHARED, READY, "Общая", DAY);
        participant(assigned, trainer, athlete);
        participant(shared, trainer, athlete);
        var subscription = subscribe(trainer, athlete, SubscriptionStatus.ACTIVE);
        var token = token(athlete, ATHLETE);
        subscription.changeStatus(SubscriptionStatus.CANCELLED);
        subscriptions.saveAndFlush(subscription);

        // When
        var response = getAction(token, params());

        // Then
        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(shared.getId().toString());
        assertThat(body.path("totalElements").asInt()).isEqualTo(1);
    }

    @DisplayName("После удаления назначения список тренировок атлета пуст")
    @Test
    void revokesAccessWhenAssignmentIsDeleted() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        var assigned = workout(trainer, ASSIGNED, READY, "План", DAY);
        var participation = participant(assigned, trainer, athlete);
        subscribe(trainer, athlete, SubscriptionStatus.ACTIVE);
        participants.deleteById(participation.getId());

        // When
        var response = getAction(token(athlete, ATHLETE), params());

        // Then
        var body = parseBody(response);
        assertThat(ids(body)).isEmpty();
        assertThat(body.path("totalElements").asInt()).isZero();
    }

    @DisplayName("Поиск с фильтрами за один день возвращает оба граничных совпадения")
    @Test
    void combinesKeywordsAndAllFiltersWithInclusiveUtcDay() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        subscribe(trainer, athlete, SubscriptionStatus.ACTIVE);
        var start = workout(trainer, ASSIGNED, READY, "Сила НОГ", DAY);
        var end = workout(trainer, ASSIGNED, COMPLETED, "Ног и сила", DAY.plusSeconds(86400).minusNanos(1000));
        participant(start, trainer, athlete);
        participant(end, trainer, athlete);
        participant(workout(trainer, ASSIGNED, READY, "Сила ног завтра", DAY.plusSeconds(86400)), trainer, athlete);
        participant(workout(trainer, ASSIGNED, READY, "Сила ног вчера", DAY.minusNanos(1000)), trainer, athlete);
        participant(workout(trainer, ASSIGNED, CANCELLED, "Сила ног отмена", DAY), trainer, athlete);
        participant(workout(trainer, ASSIGNED, READY, "Сила рук", DAY), trainer, athlete);
        workout(athlete, OWN, READY, "Сила ног личная", DAY);
        var filters = params(
                "q", "  нОг\tсила  ",
                "source", "ASSIGNED",
                "status", "READY",
                "status", "COMPLETED",
                "dateFrom", "2026-11-09",
                "dateTo", "2026-11-09"
        );

        // When
        var response = getAction(token(athlete, ATHLETE), filters);

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(end.getId().toString(), start.getId().toString());
        assertThat(body.path("totalElements").asInt()).isEqualTo(2);
    }

    @DisplayName("Поиск по спецсимволам возвращает только буквальное совпадение")
    @ParameterizedTest
    @ValueSource(strings = {"%", "_", "!", "' OR 1=1 --"})
    void treatsSearchMetacharactersAsLiteralText(String keyword) throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var match = workout(athlete, OWN, READY, "Текст " + keyword, DAY);
        workout(athlete, OWN, READY, "Обычное название", DAY);
        workout(athlete, OWN, READY, null, DAY);

        // When
        var response = getAction(token(athlete, ATHLETE), params("q", keyword));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(match.getId().toString());
    }

    @DisplayName("Добавление недоступных тренировок сохраняет состав страницы и счётчики")
    @ParameterizedTest
    @ValueSource(strings = {"DATE_ASC", "DATE_DESC", "TITLE_ASC", "TITLE_DESC"})
    void inaccessibleRecordsNeverChangeFilteredResultsOrCounts(String sort) throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var foreign = account(TRAINER);
        var visible = workout(athlete, OWN, READY, "Сила ног", DAY);
        var filter = params(
                "q", "сила",
                "status", "READY",
                "source", "OWN",
                "source", "SHARED",
                "source", "ASSIGNED",
                "dateFrom", "2026-11-09",
                "dateTo", "2026-11-09",
                "sort", sort,
                "size", "1"
        );
        var token = token(athlete, ATHLETE);
        for (WorkoutType type : WorkoutType.values()) {
            workout(foreign, type, READY, "ААА сила ног", DAY.plusSeconds(1));
            workout(foreign, type, READY, "ЯЯЯ сила ног", DAY.plusSeconds(2));
        }

        // When
        var response = getAction(token, filter);

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(visible.getId().toString());
        assertThat(body.path("totalElements").asInt()).isEqualTo(1);
        assertThat(body.path("totalPages").asInt()).isEqualTo(1);
    }

    @DisplayName("Поиск по скрытому или отсутствующему названию возвращает пустую страницу")
    @ParameterizedTest
    @ValueSource(strings = {"секретноеимя", "несуществующееимя"})
    void searchWithoutAccessibleMatchesReturnsEmptyPage(String keyword) throws Exception {
        // Given
        var athlete = account(ATHLETE);
        workout(account(TRAINER), SHARED, READY, "секретноеимя", DAY);

        // When
        var response = getAction(token(athlete, ATHLETE), params("q", keyword));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).isEmpty();
        assertThat(body.path("totalElements").asInt()).isZero();
        assertThat(body.path("totalPages").asInt()).isZero();
    }

    @DisplayName("При совпадающих ключах сортировки страницы сохраняют заданный порядок")
    @ParameterizedTest
    @CsvSource({
            "DATE_ASC, 0", "DATE_ASC, 1", "DATE_ASC, 2",
            "DATE_DESC, 0", "DATE_DESC, 1", "DATE_DESC, 2",
            "TITLE_ASC, 0", "TITLE_ASC, 1", "TITLE_ASC, 2",
            "TITLE_DESC, 0", "TITLE_DESC, 1", "TITLE_DESC, 2"
    })
    void sortsAndPaginatesBeforeReturningWithStableTiesAndNullTitles(String sort, int page) throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var alpha = workout(athlete, OWN, READY, "alpha", DAY.plusSeconds(1));
        var bravo = workout(athlete, OWN, READY, "Bravo", DAY.plusSeconds(2));
        var bravoTie = workout(athlete, OWN, READY, "bravo", DAY.plusSeconds(2));
        var unnamed = workout(athlete, OWN, READY, null, DAY.plusSeconds(3));
        var tied = new ArrayList<>(List.of(bravo.getId().toString(), bravoTie.getId().toString()));
        tied.sort(Comparator.reverseOrder());
        var expected = new ArrayList<String>();
        if (sort.equals(WorkoutSortingKey.DATE_DESC.name())) expected.add(unnamed.getId().toString());
        if (sort.endsWith("ASC")) expected.add(alpha.getId().toString());
        expected.addAll(tied);
        if (sort.endsWith("DESC")) expected.add(alpha.getId().toString());
        if (!sort.equals(WorkoutSortingKey.DATE_DESC.name())) expected.add(unnamed.getId().toString());
        var token = token(athlete, ATHLETE);

        int start = Math.min(page * 2, expected.size());
        int end = Math.min(start + 2, expected.size());

        // When
        var response = getAction(token, params("sort", sort, "page", Integer.toString(page), "size", "2", "q", "   "));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactlyElementsOf(expected.subList(start, end));
        assertThat(body.path("totalElements").asInt()).isEqualTo(4);
        assertThat(body.path("totalPages").asInt()).isEqualTo(2);
        assertThat(body.path("size").asInt()).isEqualTo(2);
        for (var item : body.path("items")) {
            if (item.path("id").asText().equals(unnamed.getId().toString())) {
                assertThat(item.path("title").isNull()).isTrue();
            }
        }
    }

    @DisplayName("JWT с ролью атлета или тренера открывает список")
    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ATHLETE", "TRAINER"})
    void acceptsSupportedJwtRole(UserRole role) throws Exception {
        // Given
        var dual = account(ATHLETE, TRAINER);
        var bearer = token(dual, role);
        dual.setActiveRole(TRAINER);
        accounts.saveAndFlush(dual);

        // When
        var response = getAction(bearer, params());

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(body.path("totalPages").asInt()).isZero();
    }

    @DisplayName("Запрос администратора возвращает 403")
    @Test
    void rejectsAdministrator() throws Exception {
        // Given
        var admin = account(ADMIN);

        // When
        var response = getAction(token(admin, ADMIN), params());

        // Then
        assertError(response, 403, "ACCESS_DENIED");
    }

    @DisplayName("Тренер видит одну собственную при совместных фильтрах")
    @ParameterizedTest
    @ValueSource(strings = {"DATE_ASC", "DATE_DESC", "TITLE_ASC", "TITLE_DESC"})
    void filtersWorkoutsForTrainer(String sort) throws Exception {
        // Given
        var data = createRoleWorkouts();
        var filters = params(
                "q", "сила ног",
                "status", "READY",
                "source", "OWN",
                "source", "ASSIGNED",
                "source", "SHARED",
                "dateFrom", "2026-11-09",
                "dateTo", "2026-11-09",
                "sort", sort,
                "size", "1"
        );

        // When
        var response = getAction(token(data.user(), TRAINER), filters);

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(body.path("totalElements").asInt()).isEqualTo(1);
        assertThat(ids(body)).containsExactly(data.own().getId().toString());
        assertThat(body.path("items").get(0).path("source").asText()).isEqualTo("OWN");
    }

    @DisplayName("Атлет видит три доступные при совместных фильтрах")
    @ParameterizedTest
    @ValueSource(strings = {"DATE_ASC", "DATE_DESC", "TITLE_ASC", "TITLE_DESC"})
    void filtersWorkoutsForAthlete(String sort) throws Exception {
        // Given
        var data = createRoleWorkouts();
        var filters = params(
                "q", "сила ног",
                "status", "READY",
                "source", "OWN",
                "source", "ASSIGNED",
                "source", "SHARED",
                "dateFrom", "2026-11-09",
                "dateTo", "2026-11-09",
                "sort", sort,
                "size", "1"
        );

        // When
        var response = getAction(token(data.user(), ATHLETE), filters);

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(body.path("totalElements").asInt()).isEqualTo(3);
    }

    @DisplayName("Без фильтров тренер получает все три свои тренировки")
    @Test
    void trainerListsAllOwn() throws Exception {
        // Given
        var data = createRoleWorkouts();

        // When
        var response = getAction(token(data.user(), TRAINER), params());

        // Then
        var body = parseBody(response);
        assertThat(ids(body)).containsExactlyInAnyOrder(
                data.own().getId().toString(),
                data.draft().getId().toString(),
                data.other().getId().toString()
        );
    }

    @DisplayName("Фильтр ASSIGNED или SHARED возвращает тренеру пустую страницу")
    @ParameterizedTest
    @ValueSource(strings = {"ASSIGNED", "SHARED"})
    void trainerFiltersForeignSources(String source) throws Exception {
        // Given
        var data = createRoleWorkouts();

        // When
        var response = getAction(token(data.user(), TRAINER), params("source", source));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).isEmpty();
        assertThat(body.path("totalElements").asInt()).isZero();
    }

    @DisplayName("Недопустимые параметры списка приводят к ошибке 400")
    @ParameterizedTest
    @ValueSource(strings = {"status=INVALID", "source=invalid", "dateFrom=2026-02-30",
            "dateTo=invalid", "dateFrom=2026-11-10&dateTo=2026-11-09", "sort=id,asc",
            "sort=title;drop table workout", "page=-1", "page=2147483648", "page=no",
            "page=2147483647&size=100", "size=0", "size=101"})
    void rejectsInvalidFiltersWithoutExecutingAnUnrestrictedQuery(String query) throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var values = params();
        for (String pair : query.split("&")) {
            var parts = pair.split("=", 2);
            values.add(parts[0], parts[1]);
        }

        // When
        var response = getAction(token(athlete, ATHLETE), values);

        // Then
        assertError(response, 400, "VALIDATION_ERROR");
    }

    @DisplayName("С нижней границей даты видна только поздняя тренировка")
    @Test
    void filtersFromDate() throws Exception {
        // Given
        var data = createDatedWorkouts();

        // When
        var response = getAction(token(data.athlete(), ATHLETE), params("dateFrom", "2026-11-10"));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(data.shared().getId().toString());
    }

    @DisplayName("С верхней границей даты видна только ранняя тренировка")
    @Test
    void filtersToDate() throws Exception {
        // Given
        var data = createDatedWorkouts();

        // When
        var response = getAction(token(data.athlete(), ATHLETE), params("dateTo", "2026-11-09"));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(data.own().getId().toString());
    }

    @DisplayName("Фильтр OWN возвращает собственную тренировку атлета")
    @Test
    void filtersOwn() throws Exception {
        // Given
        var data = createDatedWorkouts();

        // When
        var response = getAction(token(data.athlete(), ATHLETE), params("source", "OWN"));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(data.own().getId().toString());
    }

    @DisplayName("При выборе двух источников видны обе тренировки без повторов")
    @Test
    void filtersSourceUnion() throws Exception {
        // Given
        var data = createDatedWorkouts();

        // When
        var response = getAction(token(data.athlete(), ATHLETE), params(
                "source", "OWN",
                "source", "SHARED",
                "source", "SHARED",
                "status", "CANCELLED",
                "status", "COMPLETED"
        ));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(data.shared().getId().toString(), data.own().getId().toString());
    }

    @DisplayName("Страница из одной или 25 тренировок требует не более четырёх запросов к БД")
    @ParameterizedTest
    @CsvSource({"1, 1", "100, 25"})
    void listingDoesNotFetchParticipantsSubscriptionsOrAccountsPerWorkout(int size, int expectedCount) throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        subscribe(trainer, athlete, SubscriptionStatus.ACTIVE);
        for (int i = 0; i < 25; i++) {
            participant(workout(trainer, ASSIGNED, READY, "План " + i, DAY.plusSeconds(i)), trainer, athlete);
        }
        var token = token(athlete, ATHLETE);
        var stats = factory.unwrap(SessionFactory.class).getStatistics();
        long initial = stats.getPrepareStatementCount();

        // When
        var response = getAction(token, params("size", Integer.toString(size)));

        // Then
        response.andExpect(status().isOk());
        var body = parseBody(response);
        assertThat(ids(body)).hasSize(expectedCount);
        assertThat(stats.getPrepareStatementCount() - initial).isLessThanOrEqualTo(4);
    }

    @Test
    void shouldFilterWorkoutsByDateRange() throws Exception {
        // Given
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        subscribe(trainer, athlete, SubscriptionStatus.ACTIVE);

        var nextDay = DAY.plus(1, ChronoUnit.DAYS);

        var before = workout(
                trainer, ASSIGNED, READY, "Тренировка", DAY.minusNanos(1000));
        var onDateStart = workout(
                trainer, ASSIGNED, READY, "Тренировка", DAY);
        var onDateEnd = workout(
                trainer, ASSIGNED, READY, "Тренировка", nextDay.minusNanos(1000));
        var after = workout(
                trainer, ASSIGNED, READY, "Тренировка", nextDay);

        participant(before, trainer, athlete);
        participant(onDateStart, trainer, athlete);
        participant(onDateEnd, trainer, athlete);
        participant(after, trainer, athlete);

        var filters = params(
                "dateFrom", "2026-11-09",
                "dateTo", "2026-11-09"
        );

        // When
        var response = getAction(token(athlete, ATHLETE), filters);

        // Then
        response.andExpect(status().isOk());

        var body = parseBody(response);
        assertThat(ids(body)).containsExactly(
                onDateEnd.getId().toString(),
                onDateStart.getId().toString()
        );
        assertThat(body.path("totalElements").asInt()).isEqualTo(2);
    }

    private record RoleWorkouts(UserAccount user, Workout own, Workout draft, Workout other) {}

    private RoleWorkouts createRoleWorkouts() {
        var trainer = account(TRAINER, ATHLETE);
        var otherTrainer = account(TRAINER);
        var own = workout(trainer, ASSIGNED, READY, "Сила ног", DAY);
        var ownDraft = workout(trainer, SHARED, DRAFT, "Сила ног черновик", DAY);
        var ownOther = workout(trainer, OWN, COMPLETED, "Другое", DAY);
        var foreignAssigned = workout(otherTrainer, ASSIGNED, READY, "Сила ног извне", DAY);
        var foreignShared = workout(otherTrainer, SHARED, READY, "Сила ног общая", DAY);
        participant(foreignAssigned, otherTrainer, trainer);
        participant(foreignShared, trainer, trainer);
        subscribe(otherTrainer, trainer, SubscriptionStatus.ACTIVE);
        return new RoleWorkouts(trainer, own, ownDraft, ownOther);
    }

    private record DatedWorkouts(UserAccount athlete, Workout own, Workout shared) {}

    private DatedWorkouts createDatedWorkouts() {
        var athlete = account(ATHLETE);
        var trainer = account(TRAINER);
        var own = workout(athlete, SHARED, CANCELLED, "Своя", DAY);
        var shared = workout(trainer, SHARED, COMPLETED, "Общая", DAY.plusSeconds(86400));
        participant(shared, null, athlete);
        return new DatedWorkouts(athlete, own, shared);
    }

    UserAccount account(UserRole... roles) {
        var result = accounts.saveAndFlush(UserAccount.builder()
                .email(UUID.randomUUID() + "@workout.test")
                .passwordHash("unused")
                .enabled(true)
                .roles(new HashSet<>(List.of(roles)))
                .activeRole(roles[0])
                .build());
        accountIds.add(result.getId());
        return result;
    }

    Workout workout(UserAccount creator, WorkoutType type, WorkoutStatus status, String title, Instant date) {
        time.set(date);
        var result = workouts.saveAndFlush(Workout.builder()
                .createdBy(creator.getId())
                .type(type)
                .datetime(date.atOffset(ZoneOffset.UTC))
                .status(status)
                .title(title)
                .build());
        workoutIds.add(result.getId());
        return result;
    }

    WorkoutParticipant participant(Workout workout, UserAccount trainer, UserAccount athlete) {
        var result = participants.saveAndFlush(WorkoutParticipant.builder()
                .workout(workout)
                .trainer(trainer)
                .athlete(athlete)
                .build());
        participantIds.add(result.getId());
        return result;
    }

    TrainerSubscription subscribe(UserAccount trainer, UserAccount athlete, SubscriptionStatus status) {
        var result = subscriptions.saveAndFlush(TrainerSubscription.builder()
                .trainer(trainer)
                .athlete(athlete)
                .status(status)
                .build());
        subscriptionIds.add(result.getId());
        return result;
    }

    String token(UserAccount account, UserRole role) {
        return jwt.issue(account, role).value();
    }

    ResultActions getAction(String token, MultiValueMap<String, String> params) throws Exception {
        var requestBuilder = get(Paths.WORKOUTS);

        params.forEach((key, values) -> {
            for (var value : values) {
                requestBuilder.param(key, value);
            }
        });

        if (token != null) {
            requestBuilder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }

        return mvc.perform(requestBuilder);
    }

    MultiValueMap<String, String> params(String... entries) {
        var params = new LinkedMultiValueMap<String, String>();
        for (int i = 0; i < entries.length; i += 2) {
            params.add(entries[i], entries[i + 1]);
        }
        return params;
    }

    List<String> ids(JsonNode body) {
        List<String> ids = new ArrayList<>();
        body.path("items").forEach(item -> ids.add(item.path("id").asText()));
        return ids;
    }

    JsonNode parseBody(ResultActions response) throws Exception {
        var json = response.andReturn().getResponse().getContentAsString();
        return new ObjectMapper().readTree(json);
    }

    void assertError(ResultActions response, int status, String code) throws Exception {
        response.andExpect(status().is(status));
        var body = parseBody(response);
        assertThat(body.path("code").asText()).isEqualTo(code);
        assertThat(body.path("status").asInt()).isEqualTo(status);
    }

    @AfterEach
    void cleanup() {
        subscriptions.deleteAll();
        participants.deleteAll();
        workouts.deleteAll();
        accounts.deleteAll();
    }
}