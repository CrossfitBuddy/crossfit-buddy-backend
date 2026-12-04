package ru.nsu.crossfitbuddy.core.dto.response;

import java.util.List;

public record TrainerSearchResponse(
    List<TrainerSearchItemResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages
) {
}
