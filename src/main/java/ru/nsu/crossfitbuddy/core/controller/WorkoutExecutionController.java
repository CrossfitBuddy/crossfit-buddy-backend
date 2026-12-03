package ru.nsu.crossfitbuddy.core.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.crossfitbuddy.auth.security.annotation.ActiveRoleIn;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutDetailsResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutExecutionResponse;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.service.WorkoutExecutionService;

import java.util.UUID;

@RestController
@RequestMapping(Paths.WORKOUTS + Paths.WORKOUTS_BY_ID + Paths.WORKOUTS_EXECUTION)
@RequiredArgsConstructor
public class WorkoutExecutionController {
    private final WorkoutExecutionService executionService;

    @PostMapping
    @ActiveRoleIn({UserRole.ATHLETE})
    @Operation(summary = "Запустить выполнение тренировки")
    @ApiResponse(responseCode = "201", description = "Экземпляр переведён в IN_PROGRESS")
    @ApiResponse(responseCode = "404", description = "Тренировка недоступна")
    @ApiResponse(responseCode = "409", description = "Уже есть активная тренировка или неверный статус")
    public ResponseEntity<WorkoutExecutionResponse> start(
            @PathVariable UUID id,
            @AuthenticationPrincipal CurrentUser user
    ) {
        var role = UserRole.valueOf(user.activeRole());
        var execution = executionService.start(id, user.id(), role);
        return ResponseEntity.status(HttpStatus.CREATED).body(execution);
    }

    @GetMapping
    @ActiveRoleIn(UserRole.ATHLETE)
    @Operation(summary = "Получить текущее выполнение тренировки")
    public ResponseEntity<WorkoutExecutionResponse> get(
            @PathVariable UUID id,
            @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(
                executionService.getCurrentExecution(id, user.id())
        );
    }

    @DeleteMapping
    @ActiveRoleIn(UserRole.ATHLETE)
    @Operation(summary = "Отменить выполнение тренировки")
    @ApiResponse(responseCode = "204", description = "Выполнение отменено")
    @ApiResponse(responseCode = "404", description = "Экземпляр не найден")
    @ApiResponse(responseCode = "409", description = "Экземпляр не находится в IN_PROGRESS")
    public ResponseEntity<Void> cancel(
            @PathVariable UUID id,
            @AuthenticationPrincipal CurrentUser user
    ) {
        executionService.cancel(id, user.id());
        return ResponseEntity.noContent().build();
    }
}