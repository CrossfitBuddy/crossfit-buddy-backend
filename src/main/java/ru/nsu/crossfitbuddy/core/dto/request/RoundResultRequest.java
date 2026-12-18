package ru.nsu.crossfitbuddy.core.dto.request;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotEmpty;
import ru.nsu.crossfitbuddy.core.dto.workout.json.WholeNumberDeserializer;

import java.util.List;
import java.util.UUID;

public record RoundResultRequest(
    @NotNull UUID roundId,
    @NotNull @Positive @JsonDeserialize(using = WholeNumberDeserializer.class) Integer iteration,
    @NotEmpty List<@NotNull @Valid ExerciseResultRequest> exercises
) {}
