package ru.nsu.crossfitbuddy.core.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.crossfitbuddy.auth.security.annotation.ActiveRoleIn;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerSubscriptionListResponse;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerSubscriptionResponse;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.service.TrainerSubscriptionService;

import java.util.UUID;

@RestController
@RequestMapping(Paths.TRAINER_SUBSCRIPTIONS)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class TrainerSubscriptionController {
    private final TrainerSubscriptionService subscriptions;

    @GetMapping(Paths.TRAINER_SUBSCRIPTIONS_INCOMING)
    @ActiveRoleIn(UserRole.TRAINER)
    @Operation(
        summary = "Получить входящие запросы"
    )
    public ResponseEntity<TrainerSubscriptionListResponse> incoming(
        @Parameter(hidden = true)
        @AuthenticationPrincipal
        CurrentUser currentUser,

        @Min(value = 0, message = "page должен быть неотрицательным")
        @RequestParam(defaultValue = "0")
        int page,

        @Min(value = 1, message = "size должен быть не меньше 1")
        @Max(value = 100, message = "size должен быть не больше 100")
        @RequestParam(defaultValue = "20")
        int size
    ) {
        return ok(subscriptions.incoming(currentUser, page, size));
    }

    @GetMapping(Paths.TRAINER_SUBSCRIPTIONS_ACTIVE)
    @ActiveRoleIn(UserRole.TRAINER)
    @Operation(
        summary = "Получить активных подписчиков"
    )
    public ResponseEntity<TrainerSubscriptionListResponse> active(
        @Parameter(hidden = true)
        @AuthenticationPrincipal
        CurrentUser currentUser,

        @Min(value = 0, message = "page должен быть неотрицательным")
        @RequestParam(defaultValue = "0")
        int page,

        @Min(value = 1, message = "size должен быть не меньше 1")
        @Max(value = 100, message = "size должен быть не больше 100")
        @RequestParam(defaultValue = "20")
        int size
    ) {
        return ok(subscriptions.activeSubscribers(currentUser, page, size));
    }

    @PatchMapping(Paths.TRAINER_SUBSCRIPTIONS_ACCEPT)
    @ActiveRoleIn(UserRole.TRAINER)
    @Operation(
        summary = "Принять запрос на подписку"
    )
    @ApiResponse(
        responseCode = "200",
        description = "Подписка активирована"
    )
    @ApiResponse(
        responseCode = "404",
        description = "Запрос не найден "
            + "или принадлежит другому тренеру"
    )
    @ApiResponse(
        responseCode = "409",
        description = "Запрос уже обработан"
    )
    public ResponseEntity<TrainerSubscriptionResponse> accept(
        @Parameter(hidden = true)
        @AuthenticationPrincipal
        CurrentUser currentUser,

        @PathVariable
        UUID subscriptionId
    ) {
        return ok(subscriptions.accept(currentUser, subscriptionId));
    }

    @PatchMapping(Paths.TRAINER_SUBSCRIPTIONS_REJECT)
    @ActiveRoleIn(UserRole.TRAINER)
    @Operation(
        summary = "Отклонить запрос на подписку"
    )
    @ApiResponse(
        responseCode = "200",
        description = "Запрос отклонён"
    )
    @ApiResponse(
        responseCode = "404",
        description = "Запрос не найден "
            + "или принадлежит другому тренеру"
    )
    @ApiResponse(
        responseCode = "409",
        description = "Запрос уже обработан"
    )
    public ResponseEntity<TrainerSubscriptionResponse> reject(
        @Parameter(hidden = true)
        @AuthenticationPrincipal
        CurrentUser currentUser,

        @PathVariable
        UUID subscriptionId
    ) {
        return ok(subscriptions.reject(currentUser, subscriptionId));
    }

    @DeleteMapping(Paths.TRAINER_SUBSCRIPTIONS_BY_ID)
    @ActiveRoleIn({UserRole.ATHLETE, UserRole.TRAINER})
    @Operation(
        summary = "Завершить подписку",
        description = "Активную подписку может завершить "
            + "участвующий в ней атлет или тренер."
    )
    @ApiResponse(
        responseCode = "204",
        description = "Подписка завершена"
    )
    @ApiResponse(
        responseCode = "404",
        description = "Подписка не найдена "
            + "или не принадлежит пользователю"
    )
    @ApiResponse(
        responseCode = "409",
        description = "Подписка не активна"
    )
    public ResponseEntity<Void> terminate(
        @Parameter(hidden = true)
        @AuthenticationPrincipal
        CurrentUser currentUser,

        @PathVariable
        UUID subscriptionId
    ) {
        subscriptions.terminate(currentUser, subscriptionId);
        return ResponseEntity.noContent().build();
    }

    private static <T> ResponseEntity<T> ok(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
