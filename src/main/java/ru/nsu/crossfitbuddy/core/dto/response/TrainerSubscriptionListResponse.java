package ru.nsu.crossfitbuddy.core.dto.response;

import java.util.List;

public record TrainerSubscriptionListResponse(
    List<TrainerSubscriptionResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages
) {
}
