package ru.nsu.crossfitbuddy.core.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import ru.nsu.crossfitbuddy.core.dto.request.PropertyValueDTO;
import ru.nsu.crossfitbuddy.core.entity.PropertyValue;

@Mapper(config = CentralMapperConfig.class)
public interface PropertyValueMapper {

  @Mapping(source = "property.id", target = "propertyId")
  PropertyValueDTO toResponse(PropertyValue propertyValue);

  List<PropertyValueDTO> toResponseList(List<PropertyValue> propertyValues);

}
