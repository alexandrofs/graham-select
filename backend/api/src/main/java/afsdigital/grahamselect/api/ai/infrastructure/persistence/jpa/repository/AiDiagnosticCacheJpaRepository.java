package afsdigital.grahamselect.api.ai.infrastructure.persistence.jpa.repository;

import afsdigital.grahamselect.api.ai.infrastructure.persistence.jpa.entities.AiDiagnosticCacheEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface AiDiagnosticCacheJpaRepository extends JpaRepository<AiDiagnosticCacheEntity, Long> {

    Optional<AiDiagnosticCacheEntity> findFirstByUserIdAndPortfolioStateHashAndModelVersionAndPromptVersionAndExpiresAtAfterOrderByCreatedAtDesc(
            Long userId,
            String portfolioStateHash,
            String modelVersion,
            String promptVersion,
            LocalDateTime nowUtc
    );

    Optional<AiDiagnosticCacheEntity> findFirstByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<AiDiagnosticCacheEntity> findByIdAndUserId(Long id, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE AiDiagnosticCacheEntity c
            SET c.feedbackRating = :rating, c.feedbackCreatedAt = :feedbackCreatedAt
            WHERE c.id = :id AND c.userId = :userId
            """)
    int updateFeedbackByIdAndUserId(
            @Param("id") Long id,
            @Param("userId") Long userId,
            @Param("rating") String rating,
            @Param("feedbackCreatedAt") LocalDateTime feedbackCreatedAt
    );

    void deleteByUserId(Long userId);
}
