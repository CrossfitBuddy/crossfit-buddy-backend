package ru.nsu.crossfitbuddy.core.dto.response;

import ru.nsu.crossfitbuddy.core.entity.SubscriptionStatus;

import java.time.Instant;
import java.util.UUID;

public record TrainerSubscriptionResponse(
    UUID id,
    SubscriptionPartyResponse athlete,
    SubscriptionPartyResponse trainer,
    SubscriptionStatus status,
    Instant createdAt,
    Instant updatedAt
) {
}
