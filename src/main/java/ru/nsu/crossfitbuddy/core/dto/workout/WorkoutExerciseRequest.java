package ru.nsu.crossfitbuddy.core.dto.workout;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import ru.nsu.crossfitbuddy.core.dto.request.EquipmentValueDTO;
import ru.nsu.crossfitbuddy.core.dto.workout.json.UnsupportedWorkoutFieldException;
import ru.nsu.crossfitbuddy.core.dto.workout.json.WholeNumberDeserializer;

import java.util.List;
import java.util.UUID;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record WorkoutExerciseRequest(
    @NotNull UUID exerciseId,

    @Positive @JsonDeserialize(using = WholeNumberDeserializer.class) Integer repetitions,

    @NotNull List<@Valid EquipmentValueDTO> equipmentValues,

    @NotNull List<@Valid MetricValueDTO> metricValues,

    String notes) {
  @JsonAnySetter
  public void rejectUnknownProperty(String name, Object value) {
    throw new UnsupportedWorkoutFieldException(name);
  }
}
