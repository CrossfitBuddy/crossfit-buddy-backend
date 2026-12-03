package ru.nsu.crossfitbuddy.core.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import ru.nsu.crossfitbuddy.core.dto.request.EquipmentValueDTO;
import ru.nsu.crossfitbuddy.core.entity.EquipmentValue;

@Mapper(config = CentralMapperConfig.class, uses = PropertyValueMapper.class)
public interface EquipmentValueMapper {

  @Mapping(source = "equipment.id", target = "equipmentId")
  EquipmentValueDTO toResponse(EquipmentValue equipmentValue);

  List<EquipmentValueDTO> toResponseList(List<EquipmentValue> equipmentValue);

}
