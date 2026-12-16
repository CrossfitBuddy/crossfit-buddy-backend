package ru.nsu.crossfitbuddy.core.dto.request;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.Valid;
import ru.nsu.crossfitbuddy.core.dto.workout.json.WholeNumberDeserializer;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record WorkoutResultRequest(
    @NotNull List<@NotNull @Valid Stage> stages,
    @Size(max = 4000) String comment
) {
    public record Stage(
        @NotNull UUID complexId,
        @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer elapsedSeconds,
        @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer completedRounds,
        @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer additionalRepetitions,
        Boolean rx,
        @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer completedMinutes,
        @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer totalRepetitions,
        List<@NotNull @Valid Round> rounds
    ) {}

    public record Round(
        @NotNull UUID roundId,
        @NotNull @Positive @JsonDeserialize(using = WholeNumberDeserializer.class) Integer iteration,
        @NotEmpty List<@NotNull @Valid Exercise> exercises
    ) {}

    public record Exercise(
        @NotNull UUID roundExerciseId,
        @PositiveOrZero @JsonDeserialize(using = WholeNumberDeserializer.class) Integer repetitions,
        @DecimalMin("0") @Digits(integer = 5, fraction = 2) BigDecimal weightKg
    ) {}
}
