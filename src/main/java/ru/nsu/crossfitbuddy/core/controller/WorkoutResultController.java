package ru.nsu.crossfitbuddy.core.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.crossfitbuddy.auth.security.annotation.ActiveRoleIn;
import ru.nsu.crossfitbuddy.core.dto.request.StageResultRequest;
import ru.nsu.crossfitbuddy.core.dto.request.WorkoutResultRequest;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutResultResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutExecutionResponse;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.service.WorkoutResultService;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping(Paths.WORKOUTS + Paths.WORKOUTS_BY_ID + Paths.WORKOUTS_EXECUTION)
@SecurityRequirement(name = "bearerAuth")
public class WorkoutResultController {
    private final WorkoutResultService results;

    @PutMapping(Paths.WORKOUT_RESULT)
    @ActiveRoleIn(UserRole.ATHLETE)
    public WorkoutResultResponse saveDraft(@PathVariable UUID id, @PathVariable UUID resultId,
                                           @AuthenticationPrincipal CurrentUser user,
                                           @Valid @RequestBody WorkoutResultRequest request) {
        return results.save(id, resultId, user.id(), request, false);
    }

    @PostMapping(Paths.WORKOUT_RESULT_STAGE_COMPLETE)
    @ActiveRoleIn(UserRole.ATHLETE)
    public WorkoutExecutionResponse completeStage(
        @PathVariable UUID id, @PathVariable UUID resultId,
        @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody StageResultRequest request
    ) {
        return results.completeStage(id, resultId, user.id(), request);
    }

    @PostMapping(Paths.WORKOUT_RESULT_COMPLETE)
    @ActiveRoleIn(UserRole.ATHLETE)
    public WorkoutResultResponse complete(@PathVariable UUID id, @PathVariable UUID resultId,
                                          @AuthenticationPrincipal CurrentUser user,
                                          @Valid @RequestBody WorkoutResultRequest request) {
        return results.save(id, resultId, user.id(), request, true);
    }

}
