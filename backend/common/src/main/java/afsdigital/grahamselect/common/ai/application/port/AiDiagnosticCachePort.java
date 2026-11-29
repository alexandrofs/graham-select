package afsdigital.grahamselect.common.ai.application.port;

import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticCacheEntry;
import afsdigital.grahamselect.common.ai.domain.model.AiFeedbackRating;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Outbound port for persisting and querying Kerno AI diagnostic cache entries.
 */
public interface AiDiagnosticCachePort {

    Optional<AiDiagnosticCacheEntry> findValidCache(
            Long userId,
            String portfolioStateHash,
            String modelVersion,
            String promptVersion,
            LocalDateTime nowUtc
    );

    Optional<AiDiagnosticCacheEntry> findLatestByUserId(Long userId);

    AiDiagnosticCacheEntry save(AiDiagnosticCacheEntry entry);

    /**
     * Finds a cache entry strictly owned by {@code userId} (anti-IDOR).
     */
    Optional<AiDiagnosticCacheEntry> findByIdAndUserId(Long id, Long userId);

    /**
     * Persists SM-5 feedback only when the row {@code id} belongs to {@code userId} (anti-IDOR).
     *
     * @return {@code true} if exactly one owned row was updated, {@code false} otherwise.
     */
    boolean updateFeedback(Long id, Long userId, AiFeedbackRating rating, LocalDateTime feedbackCreatedAtUtc);

    void deleteByUserId(Long userId);
}
