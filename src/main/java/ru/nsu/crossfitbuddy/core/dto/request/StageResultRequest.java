package ru.nsu.crossfitbuddy.core.dto.request;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import ru.nsu.crossfitbuddy.core.dto.workout.json.WholeNumberDeserializer;

import java.util.List;
import java.util.UUID;

public record StageResultRequest(
    @NotNull UUID complexId,
    @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer elapsedSeconds,
    @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer completedRounds,
    @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer additionalRepetitions,
    Boolean rx,
    @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer completedMinutes,
    @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer totalRepetitions,
    List<@NotNull @Valid RoundResultRequest> rounds
) {}
