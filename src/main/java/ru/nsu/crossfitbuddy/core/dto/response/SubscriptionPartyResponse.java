package ru.nsu.crossfitbuddy.core.dto.response;

import java.util.UUID;

public record SubscriptionPartyResponse(
    UUID id,
    String displayName,
    String description
) {
}
