package ru.nsu.crossfitbuddy.core.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutEditResponse;
import ru.nsu.crossfitbuddy.core.service.WorkoutCopyService;
import ru.nsu.crossfitbuddy.core.service.WorkoutCreationService;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutResponse;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutErrorResponse;
import ru.nsu.crossfitbuddy.core.dto.workout.OwnWorkoutRequest;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PostMapping;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.crossfitbuddy.auth.security.annotation.ActiveRoleIn;
import ru.nsu.crossfitbuddy.core.dto.response.ErrorResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutDetailsResponse;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutListResponse;
import ru.nsu.crossfitbuddy.core.service.WorkoutService;
import ru.nsu.crossfitbuddy.core.dto.request.WorkoutListRequest;
import ru.nsu.crossfitbuddy.core.dto.request.WorkoutSortingKey;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping(Paths.WORKOUTS)
@RequiredArgsConstructor
public class WorkoutController {
    private final WorkoutService workoutService;
    private final WorkoutCreationService creation;
    private final WorkoutCopyService copyService;

    @PostMapping
    @Operation(summary = "Создать тренировку",
        description = "Атлет создаёт собственную тренировку. Тренер создаёт собственную тренировку "
            + "или назначает независимые экземпляры активным подписчикам через athleteIds.")
    @ActiveRoleIn({UserRole.ATHLETE, UserRole.TRAINER})
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Тренировка создана",
            content = @Content(schema = @Schema(implementation = WorkoutResponse.class))),
        @ApiResponse(responseCode = "400", description = "Некорректные данные тренировки",
            content = @Content(schema = @Schema(implementation = WorkoutErrorResponse.class))),
        @ApiResponse(responseCode = "401", description = "Требуется авторизация",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "403", description = "Активная роль не поддерживает создание или назначение",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "409", description = "Подписка выбранного атлета не активна",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "415", description = "Запрос должен быть в формате JSON",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<WorkoutResponse> create(
        @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser currentUser,
        @Valid @RequestBody OwnWorkoutRequest request) {
        var workout = creation.create(currentUser, request);
        var location = ServletUriComponentsBuilder.fromCurrentRequestUri()
            .path("/{id}").buildAndExpand(workout.id()).toUri();
        return ResponseEntity.created(location).body(workout);
    }

    @GetMapping
    @Operation(summary = "Получить доступные тренировки",
        description = "TRAINER получает созданные им тренировки. ATHLETE получает собственные, "
            + "назначенные при ACTIVE-подписке и явно shared. Фильтры применяются совместно. "
            + "Дата — время создания; чужие черновики скрыты.")
    @ApiResponse(responseCode = "200", description = "Страница доступных совпадений")
    @ApiResponse(responseCode = "400", description = "Недопустимые параметры")
    @ApiResponse(responseCode = "401", description = "Требуется действующий JWT")
    @ApiResponse(responseCode = "403", description = "Активная роль не поддерживается")
    @ActiveRoleIn({UserRole.ATHLETE, UserRole.TRAINER})
    public ResponseEntity<WorkoutListResponse> list(
        @Parameter(hidden = true)
        @AuthenticationPrincipal
        CurrentUser user,

        @Parameter(description = "Все слова должны входить в название")
        @RequestParam(required = false)
        String q,

        @Parameter(description = "Статусы: любое из значений; параметр можно повторять")
        @RequestParam(required = false)
        List<WorkoutStatus> status,

        @Parameter(description = "Источники относительно пользователя; параметр можно повторять")
        @RequestParam(required = false)
        List<WorkoutType> source,

        @Parameter(description = "Первый день включительно, UTC, YYYY-MM-DD")
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate dateFrom,

        @Parameter(description = "Последний день включительно, UTC, YYYY-MM-DD")
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate dateTo,

        @Parameter(description = "Сортировка")
        @RequestParam(defaultValue = "DATE_DESC")
        WorkoutSortingKey sort,

        @Parameter(description = "Номер страницы с нуля")
        @Min(value = 0, message = "page должен быть неотрицательным")
        @RequestParam(defaultValue = "0")
        int page,

        @Parameter(description = "Размер страницы")
        @Min(value = 1, message = "size должен быть не меньше 1")
        @Max(value = 100, message = "size должен быть не больше 100")
        @RequestParam(defaultValue = "20")
        int size
    ) {
        var request = new WorkoutListRequest(
            q,
            status,
            source,
            dateFrom,
            dateTo,
            sort,
            page,
            size
        );
        var workouts = workoutService.list(user, request);
        return ResponseEntity.ok(workouts);
    }

    @GetMapping(Paths.WORKOUTS_BY_ID)
    @Operation(
        summary = "Получить карточку тренировки",
        description = "Возвращает подробную информацию о тренировке: название, тип, статус, длительность, "
            + "комплексы с раундами и упражнениями, дополнительные материалы. "
            + "ATHLETE видит собственные, назначенные при ACTIVE-подписке и явно shared тренировки. "
            + "TRAINER видит созданные им тренировки."
            + "Для отсутствующей или недоступной карточки возвращается 404 с одинаковым телом - "
            + "существование приватной тренировки не раскрывается.")
    @ApiResponse(
        responseCode = "200",
        description = "Карточка тренировки",
        content = @Content(schema = @Schema(implementation = WorkoutDetailsResponse.class))
    )
    @ApiResponse(
        responseCode = "400",
        description = "Некорректный идентификатор тренировки",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))
    )
    @ApiResponse(
        responseCode = "401",
        description = "Требуется действующий JWT",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))
    )
    @ApiResponse(
        responseCode = "403",
        description = "Активная роль не поддерживается",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))
    )
    @ApiResponse(
        responseCode = "404",
        description = "Тренировка не найдена или недоступна",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))
    )
    @ActiveRoleIn({UserRole.ATHLETE, UserRole.TRAINER, UserRole.ADMIN})
    public ResponseEntity<WorkoutDetailsResponse> get(
        @Parameter(description = "Идентификатор тренировки", required = true)
        @PathVariable
        UUID id,
        @Parameter(hidden = true)
        @AuthenticationPrincipal
        CurrentUser currentUser) {
        return ResponseEntity.ok(workoutService.findDetails(id, currentUser.id(), UserRole.valueOf(currentUser.activeRole())));
    }

    @GetMapping(Paths.WORKOUTS_BY_ID_EDIT)
    @ActiveRoleIn({UserRole.ATHLETE, UserRole.TRAINER, UserRole.ADMIN})
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Данные для редактирования успешно получены",
                    content = @Content(schema = @Schema(implementation = WorkoutEditResponse.class))),
            @ApiResponse(responseCode = "400", description = "Некорректный формат идентификатора (UUID)",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Требуется авторизация",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Недостаточно прав роли для выполнения операции",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Тренировка не найдена, либо не принадлежит пользователю, либо не является собственной (тип OWN). Code: WORKOUT_NOT_FOUND",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Текущий статус тренировки запрещает её редактирование. Code: WORKOUT_NOT_EDITABLE",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Получение данных тренировки для редактирования")
    public ResponseEntity<WorkoutEditResponse> getEditable(
            @Parameter(description = "Идентификатор тренировки", required = true)
            @PathVariable UUID id,

            @Parameter(hidden = true)
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(workoutService.getEditable(id, currentUser));
    }

    @PutMapping(Paths.WORKOUTS_BY_ID)
    @Operation(summary = "Обновить тренировку",
            description = "Атлет обновляет свою запланированную тренировку (DRAFT/READY)")
    @ActiveRoleIn({UserRole.ATHLETE, UserRole.TRAINER, UserRole.ADMIN})
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Тренировка обновлена",
                    content = @Content(schema = @Schema(implementation = WorkoutResponse.class))),
            @ApiResponse(responseCode = "400", description = "Некорректные данные",
                    content = @Content(schema = @Schema(implementation = WorkoutErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Требуется авторизация",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Нет права редактировать. Code: WORKOUT_MODIFICATION_FORBIDDEN",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Не найдена или недоступна. Code: WORKOUT_NOT_FOUND",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Недопустимый статус. Code: WORKOUT_NOT_EDITABLE",
                content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    })
    public ResponseEntity<WorkoutResponse> update(
            @Parameter(description = "Идентификатор тренировки", required = true)
            @PathVariable UUID id,

            @Parameter(hidden = true)
            @AuthenticationPrincipal CurrentUser currentUser,

            @Valid @RequestBody
            OwnWorkoutRequest request
    ) {
        WorkoutResponse workout = creation.update(id, currentUser, request);
        return ResponseEntity.ok(workout);
    }

    @DeleteMapping(Paths.WORKOUTS_BY_ID)
    @Operation(
            summary = "Удалить тренировку",
            description = "Удаляет собственную ещё не начатую тренировку (DRAFT/READY) вместе с комплексами."
                    + "Для SHARED-тренировки требуется confirmSharedDeletion=true")
    @ActiveRoleIn({UserRole.ATHLETE, UserRole.TRAINER, UserRole.ADMIN})
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Тренировка удалена целиком"),
            @ApiResponse(responseCode = "400", description = "Некорректный идентификатор",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Требуется действующий JWT",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Нет права удалять: не создатель, ASSIGNED или чужая SHARED. Code: WORKOUT_MODIFICATION_FORBIDDEN",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Не найдена, недоступна или уже удалена. Code: WORKOUT_NOT_FOUND",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Недопустимый статус (WORKOUT_NOT_DELETABLE) или требуется подтверждение shared (SHARED_DELETE_CONFIRM_REQUIRED)",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Void> delete(
            @Parameter(description = "Идентификатор тренировки", required = true)
            @PathVariable UUID id,

            @Parameter(hidden = true)
            @AuthenticationPrincipal CurrentUser currentUser,

            @Parameter(description = "Явное подтверждение удаления SHARED-тренировки со стороны frontend: доступ исчезнет у всех участников")
            @RequestParam(defaultValue = "false", name = Parameters.CONFIRM_SHARED_DELETION)
            boolean confirmSharedDeletion
    ) {
        workoutService.delete(id, currentUser, confirmSharedDeletion);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(Paths.WORKOUTS_BY_ID + Paths.WORKOUTS_COPY)
    @Operation(summary = "Скопировать доступную тренировку",
            description = "Создаёт собственную копию доступной тренировки атлета. "
                    + "Копируются настройки, комплексы, раунды, упражнения и инвентарь. "
                    + "Копия принадлежит атлету, имеет тип OWN и статус READY. "
                    + "Для копии создаётся новый экземпляр атлета со статусом NEW. "
                    + "Назначение и результаты исходной тренировки не изменяются.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Тренировка успешно скопирована",
                    content = @Content(schema = @Schema(implementation = WorkoutDetailsResponse.class))),
            @ApiResponse(responseCode = "400", description = "Некорректный идентификатор тренировки",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Требуется действующий JWT",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Копирование доступно только пользователю с ролью ATHLETE ",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Тренировка не найдена или недоступна атлету",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Исходная тренировка находится в состоянии, не допускающем копирование",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))})
    @ActiveRoleIn(UserRole.ATHLETE)
    public ResponseEntity<WorkoutDetailsResponse> copy(
            @Parameter(description = "Идентификатор исходной тренировки", required = true)
            @PathVariable UUID id,
            @Parameter(hidden = true)
            @AuthenticationPrincipal CurrentUser user) {
        var response = copyService.copy(id, user);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
