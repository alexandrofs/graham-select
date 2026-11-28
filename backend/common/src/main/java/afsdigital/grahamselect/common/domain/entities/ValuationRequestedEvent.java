package afsdigital.grahamselect.common.domain.entities;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ValuationRequestedEvent(
    String userId,
    OffsetDateTime requestedAt,
    UUID eventId,
    UUID tagId
) {
    public ValuationRequestedEvent(String userId, OffsetDateTime requestedAt, UUID eventId) {
        this(userId, requestedAt, eventId, null);
    }
}
