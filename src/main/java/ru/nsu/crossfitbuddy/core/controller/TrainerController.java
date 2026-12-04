package ru.nsu.crossfitbuddy.core.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.crossfitbuddy.auth.security.annotation.ActiveRoleIn;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerSearchResponse;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerSubscriptionResponse;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.service.TrainerSubscriptionService;

import java.util.UUID;

@RestController
@RequestMapping(Paths.TRAINERS)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class TrainerController {
    private final TrainerSubscriptionService subscriptions;

    @GetMapping
    @ActiveRoleIn(UserRole.ATHLETE)
    @Operation(
        summary = "Найти тренера",
        description = "Ищет доступных тренеров "
            + "по имени и описанию профиля."
    )
    @ApiResponse(
        responseCode = "200",
        description = "Страница найденных тренеров"
    )
    public ResponseEntity<TrainerSearchResponse> search(
        @Parameter(hidden = true)
        @AuthenticationPrincipal
        CurrentUser currentUser,

        @Size(max = 200, message = "q должен содержать не больше 200 символов")
        @RequestParam(required = false)
        String q,

        @Min(value = 0, message = "page должен быть неотрицательным")
        @RequestParam(defaultValue = "0")
        int page,

        @Min(value = 1, message = "size должен быть не меньше 1")
        @Max(value = 100, message = "size должен быть не больше 100")
        @RequestParam(defaultValue = "20")
        int size
    ) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(subscriptions.searchTrainers(currentUser, q, page, size));
    }

    @PostMapping(Paths.TRAINERS_BY_ID_SUBSCRIPTIONS)
    @ActiveRoleIn(UserRole.ATHLETE)
    @Operation(
        summary = "Отправить запрос тренеру",
        description = "Создаёт запрос или повторно открывает "
            + "отклонённую/завершённую подписку."
    )
    @ApiResponse(
        responseCode = "201",
        description = "Запрос создан"
    )
    @ApiResponse(
        responseCode = "404",
        description = "Тренер не найден"
    )
    @ApiResponse(
        responseCode = "409",
        description = "Запрос уже ожидает ответа "
            + "или подписка активна"
    )
    public ResponseEntity<TrainerSubscriptionResponse> requestSubscription(
        @Parameter(hidden = true)
        @AuthenticationPrincipal
        CurrentUser currentUser,

        @PathVariable
        UUID trainerId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .cacheControl(CacheControl.noStore())
            .body(subscriptions.requestSubscription(currentUser, trainerId));
    }
}
