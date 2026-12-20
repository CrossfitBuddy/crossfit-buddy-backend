package ru.nsu.crossfitbuddy.core.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import ru.nsu.crossfitbuddy.core.dto.response.StageResultResponse;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutResultResponse;
import ru.nsu.crossfitbuddy.core.entity.WorkoutComplexResult;
import ru.nsu.crossfitbuddy.core.entity.WorkoutResult;

import java.util.Comparator;
import java.util.List;

@Mapper(config = CentralMapperConfig.class)
public interface WorkoutResultMapper {
    @Mapping(target = "executionId", source = "athleteWorkout.id")
    @Mapping(target = "resultId", source = "id")
    @Mapping(target = "executionStatus", source = "athleteWorkout.status")
    @Mapping(target = "startedAt", source = "athleteWorkout.startedAt")
    @Mapping(target = "completedAt", source = "athleteWorkout.completedAt")
    @Mapping(target = "stages", source = "complexResults")
    WorkoutResultResponse toResponse(WorkoutResult result);

    @Mapping(target = "complexId", source = "complexExecution.complex.id")
    @Mapping(target = "format", source = "complexExecution.complex.complexFormat.type")
    @Mapping(target = "additionalRepetitions", source = "additionalReps")
    @Mapping(target = "rx", source = "performedAsPrescribed")
    @Mapping(target = "totalRepetitions", source = "totalReps")
    @Mapping(target = "rounds", source = "roundScores")
    StageResultResponse toStageResponse(WorkoutComplexResult stage);

    default List<StageResultResponse> toPerformedStages(List<WorkoutComplexResult> stages) {
        return stages.stream()
            .filter(WorkoutComplexResult::isPerformed)
            .sorted(Comparator.comparingInt(stage -> stage.getComplexExecution().getPosition()))
            .map(this::toStageResponse)
            .toList();
    }
}
