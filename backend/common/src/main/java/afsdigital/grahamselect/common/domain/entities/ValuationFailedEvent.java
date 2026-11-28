package afsdigital.grahamselect.common.domain.entities;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ValuationFailedEvent(
    String userId,
    String errorCode,
    String message,
    OffsetDateTime failedAt,
    UUID eventId,
    UUID tagId
) {
    public ValuationFailedEvent(String userId, String errorCode, String message, OffsetDateTime failedAt, UUID eventId) {
        this(userId, errorCode, message, failedAt, eventId, null);
    }
}
