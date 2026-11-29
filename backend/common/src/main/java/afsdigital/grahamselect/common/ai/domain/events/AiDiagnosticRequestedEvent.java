package afsdigital.grahamselect.common.ai.domain.events;

import afsdigital.grahamselect.common.ai.domain.model.SanitizedPortfolioSnapshot;

import java.time.OffsetDateTime;

/**
 * Kafka event published by {@code api} on {@code ai-diagnostic-requested} asking the
 * {@code valuation-service} worker to analyze an LGPD-sanitized portfolio snapshot.
 * Carries only percentages, grades and canonical tickers (zero PII / zero BRL values).
 *
 * @param requestId         correlation id used to complete the pending request in the originating pod
 * @param userId            internal numeric {@code users.id} (never sent to the external LLM)
 * @param sanitizedSnapshot snapshot produced by {@code PiiSanitizer}
 * @param timestamp         UTC publication instant, used by the worker to skip stale requests
 */
public record AiDiagnosticRequestedEvent(
        String requestId,
        Long userId,
        SanitizedPortfolioSnapshot sanitizedSnapshot,
        OffsetDateTime timestamp
) {
}
