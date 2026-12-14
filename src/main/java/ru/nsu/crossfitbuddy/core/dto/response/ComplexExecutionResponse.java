package ru.nsu.crossfitbuddy.core.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ComplexExecutionResponse(
        UUID complexId,
        int position,
        String status,  // PENDING | IN_PROGRESS | COMPLETED
        Instant startedAt,
        Instant stoppedAt,
        Integer durationSeconds,
        Integer elapsedSeconds,
        Integer timeLimitSeconds
) {}