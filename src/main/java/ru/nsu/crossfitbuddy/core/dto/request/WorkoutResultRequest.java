package ru.nsu.crossfitbuddy.core.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record WorkoutResultRequest(
    @NotNull List<@NotNull @Valid StageResultRequest> stages,
    @Size(max = 4000) String comment
) {}
