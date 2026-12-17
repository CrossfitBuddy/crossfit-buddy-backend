package ru.nsu.crossfitbuddy.core.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.crossfitbuddy.auth.security.annotation.ActiveRoleIn;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerComplexResultsResponse;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerWorkoutAthleteResultsResponse;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.service.TrainerWorkoutResultsService;

import java.util.UUID;

@RestController
@RequestMapping("/v1/trainers/workouts")
@RequiredArgsConstructor
public class TrainerWorkoutResultsController {

    private final TrainerWorkoutResultsService resultsService;

    @GetMapping("/{workoutId}/athletes/{athleteId}/results")
    @ActiveRoleIn(UserRole.TRAINER)
    @Operation(summary = "Получить результаты выбранного атлета по всем этапам тренировки")
    @ApiResponse(responseCode = "200", description = "Успешный ответ")
    @ApiResponse(responseCode = "403", description = "Нет прав или нет активной подписки")
    @ApiResponse(responseCode = "404", description = "Тренировка или атлет не найдены")
    public ResponseEntity<TrainerWorkoutAthleteResultsResponse> getAthleteResults(
            @PathVariable UUID workoutId,
            @PathVariable UUID athleteId,
            @AuthenticationPrincipal CurrentUser user) {

        return ResponseEntity.ok(resultsService.getAthleteResults(workoutId, athleteId, user.id()));
    }

    @GetMapping("/{workoutId}/complexes/{complexId}/results")
    @ActiveRoleIn(UserRole.TRAINER)
    @Operation(summary = "Получить результаты всех атлетов на выбранном этапе тренировки")
    @ApiResponse(responseCode = "200", description = "Успешный ответ")
    @ApiResponse(responseCode = "403", description = "Нет прав (тренер не создатель тренировки)")
    @ApiResponse(responseCode = "404", description = "Тренировка или этап не найдены")
    public ResponseEntity<TrainerComplexResultsResponse> getComplexResults(
            @PathVariable UUID workoutId,
            @PathVariable UUID complexId,
            @AuthenticationPrincipal CurrentUser user) {

        return ResponseEntity.ok(resultsService.getComplexResults(workoutId, complexId, user.id()));
    }
}