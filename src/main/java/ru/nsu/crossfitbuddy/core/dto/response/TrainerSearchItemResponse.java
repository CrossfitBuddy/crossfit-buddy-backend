package ru.nsu.crossfitbuddy.core.dto.response;

import ru.nsu.crossfitbuddy.core.entity.SubscriptionStatus;

import java.util.UUID;

public record TrainerSearchItemResponse(
    UUID id,
    String displayName,
    String description,
    UUID subscriptionId,
    SubscriptionStatus subscriptionStatus
) {
}
