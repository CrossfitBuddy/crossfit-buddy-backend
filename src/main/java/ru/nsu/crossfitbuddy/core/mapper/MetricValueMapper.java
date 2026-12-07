package ru.nsu.crossfitbuddy.core.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import ru.nsu.crossfitbuddy.core.dto.workout.MetricValueDTO;
import ru.nsu.crossfitbuddy.core.entity.MetricValue;

@Mapper(config = CentralMapperConfig.class, uses = PropertyValueMapper.class)
public interface MetricValueMapper {

  @Mapping(source = "metric.id", target = "metricId")
  MetricValueDTO toResponse(MetricValue equipmentValue);

  List<MetricValueDTO> toResponseList(List<MetricValue> equipmentValue);

}
