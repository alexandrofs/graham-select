package afsdigital.grahamselect.common.ai.application.dto;

import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticBlocks;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticSource;
import afsdigital.grahamselect.common.ai.domain.model.AiFeedbackRating;
import afsdigital.grahamselect.common.ai.domain.model.AiUsageStatus;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.OffsetDateTime;

/**
 * REST contract of {@code /api/v1/ai/diagnostic}: hybrid Kerno AI diagnostic combining the
 * 4 percentage-only narrative blocks with deterministic local BRL metrics.
 *
 * @param diagnosticId   cache row id (required for SM-5 feedback); null for non-persisted fallbacks
 * @param source         {@code LLM} or {@code DETERMINISTIC_FALLBACK}
 * @param isCached       true when served from the 24h cache (no FinOps debit)
 * @param isFreeTier     true for FREE post-trial accounts (only block 1 is populated)
 * @param blocks         the 4 narrative blocks (blocks 2-4 are null on the FREE tier)
 * @param localMetrics   deterministic local BRL metrics for badges
 * @param usage          current daily/monthly FinOps quota usage; null on the FREE tier
 * @param feedbackRating persisted SM-5 rating, if any
 * @param generatedAt    UTC generation instant
 */
public record AiDiagnosticResponseDto(
        Long diagnosticId,
        AiDiagnosticSource source,
        @JsonProperty("isCached") boolean isCached,
        @JsonProperty("isFreeTier") boolean isFreeTier,
        AiDiagnosticBlocks blocks,
        AiLocalMetricsDto localMetrics,
        AiUsageStatus usage,
        AiFeedbackRating feedbackRating,
        OffsetDateTime generatedAt
) {
}
