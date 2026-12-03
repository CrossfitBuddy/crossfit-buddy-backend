package ru.nsu.crossfitbuddy.core.mapper;

import java.util.List;
import java.util.Set;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import ru.nsu.crossfitbuddy.core.dto.response.exercises.ExerciseEquipmentResponse;
import ru.nsu.crossfitbuddy.core.entity.ExerciseEquipment;

@Mapper(config = CentralMapperConfig.class, uses = PropertiesRequestMapper.class)
public interface ExerciseEquipmentMapper {

  @Mapping(source = "image.id", target = "imageFileId")
  ExerciseEquipmentResponse toResponse(ExerciseEquipment exerciseEquipment);

  List<ExerciseEquipmentResponse> toResponseList(Set<ExerciseEquipment> exerciseEquipment);
}
