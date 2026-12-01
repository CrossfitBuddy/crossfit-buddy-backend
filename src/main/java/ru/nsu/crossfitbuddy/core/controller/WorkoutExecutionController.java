package ru.nsu.crossfitbuddy.core.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.crossfitbuddy.auth.security.annotation.ActiveRoleIn;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutExecutionResponse;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.service.WorkoutExecutionService;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workouts/{workoutId}/execution")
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
            @PathVariable UUID workoutId,
            @AuthenticationPrincipal CurrentUser user
    ) {
        var role = UserRole.valueOf(user.activeRole());
        var execution = executionService.start(workoutId, user.id(), role);
        return ResponseEntity.status(HttpStatus.CREATED).body(execution);
    }
}