package afsdigital.grahamselect.common.ai.domain.events;

import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticResult;

/**
 * Kafka event published by {@code valuation-service} on {@code ai-diagnostic-completed}
 * with the validated diagnostic result (LLM or deterministic fallback) for a given request.
 */
public record AiDiagnosticCompletedEvent(
        String requestId,
        Long userId,
        AiDiagnosticResult result
) {
}
