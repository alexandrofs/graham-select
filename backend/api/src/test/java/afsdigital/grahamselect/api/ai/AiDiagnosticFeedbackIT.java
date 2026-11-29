package afsdigital.grahamselect.api.ai;

import afsdigital.grahamselect.api.ai.application.AiDiagnosticService;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.BaseRepositoryIT;
import afsdigital.grahamselect.common.ai.application.port.AiDiagnosticCachePort;
import afsdigital.grahamselect.common.ai.application.service.AiDiagnosticCacheService;
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiDiagnosticNotFoundException;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticCacheEntry;
import afsdigital.grahamselect.common.ai.domain.model.AiFeedbackRating;
import afsdigital.grahamselect.common.user.domain.entities.CommercialPlan;
import afsdigital.grahamselect.common.user.domain.entities.SubscriptionTier;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiDiagnosticFeedbackIT extends BaseRepositoryIT {

    @Autowired
    private AiDiagnosticService aiDiagnosticService;

    @Autowired
    private AiDiagnosticCacheService cacheService;

    @Autowired
    private AiDiagnosticCachePort cachePort;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User owner;
    private User intruder;

    @BeforeEach
    void setUp() {
        owner = recreateUser("ai-feedback-owner-sub", "owner@kerno.test");
        intruder = recreateUser("ai-feedback-intruder-sub", "intruder@kerno.test");
    }

    @Test
    @DisplayName("Migration adiciona colunas de feedback em tb_ai_diagnostic_cache")
    void shouldExposeFeedbackColumns() {
        Integer columns = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS "
                        + "WHERE UPPER(TABLE_NAME) = 'TB_AI_DIAGNOSTIC_CACHE' "
                        + "AND UPPER(COLUMN_NAME) IN ('FEEDBACK_RATING', 'FEEDBACK_CREATED_AT')",
                Integer.class
        );
        assertThat(columns).isEqualTo(2);
    }

    @Test
    @DisplayName("Feedback SM-5 é persistido para o titular do diagnóstico")
    void shouldPersistFeedbackForOwner() {
        AiDiagnosticCacheEntry entry = saveDiagnostic(owner.getId());

        aiDiagnosticService.submitFeedback(owner.getId(), entry.id(), AiFeedbackRating.USEFUL);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT feedback_rating, feedback_created_at FROM tb_ai_diagnostic_cache WHERE id = ?", entry.id()
        );
        assertThat(row.get("FEEDBACK_RATING")).isEqualTo("USEFUL");
        assertThat(row.get("FEEDBACK_CREATED_AT")).isNotNull();
        assertThat(cachePort.findByIdAndUserId(entry.id(), owner.getId()))
                .get()
                .extracting(AiDiagnosticCacheEntry::feedbackRating)
                .isEqualTo(AiFeedbackRating.USEFUL);
    }

    @Test
    @DisplayName("Anti-IDOR: feedback em diagnóstico de outro usuário retorna not found sem alterar a linha")
    void shouldRejectFeedbackFromAnotherUser() {
        AiDiagnosticCacheEntry entry = saveDiagnostic(owner.getId());

        assertThatThrownBy(() ->
                aiDiagnosticService.submitFeedback(intruder.getId(), entry.id(), AiFeedbackRating.NOT_USEFUL)
        ).isInstanceOf(AiDiagnosticNotFoundException.class);

        String rating = jdbcTemplate.queryForObject(
                "SELECT feedback_rating FROM tb_ai_diagnostic_cache WHERE id = ?", String.class, entry.id()
        );
        assertThat(rating).isNull();
        assertThat(cachePort.findByIdAndUserId(entry.id(), intruder.getId())).isEmpty();
    }

    @Test
    @DisplayName("Feedback em diagnóstico inexistente retorna not found")
    void shouldRejectFeedbackForUnknownDiagnostic() {
        assertThatThrownBy(() ->
                aiDiagnosticService.submitFeedback(owner.getId(), 987_654L, AiFeedbackRating.USEFUL)
        ).isInstanceOf(AiDiagnosticNotFoundException.class);
    }

    private AiDiagnosticCacheEntry saveDiagnostic(Long userId) {
        String json = "{\"blocks\":{\"resumoExecutivo\":\"a\",\"pontosFortes\":\"b\","
                + "\"alertasDeRiscoEConcentracao\":\"c\",\"racionalDoPlanoDeAporte\":\"d\"}}";
        return cacheService.saveDiagnostic(userId, "a".repeat(64), "gemini-2.5-flash", "kerno-ai-v1", json);
    }

    private User recreateUser(String googleSub, String email) {
        userRepository.findByGoogleSub(googleSub).ifPresent(existing -> {
            jdbcTemplate.update("DELETE FROM tb_ai_diagnostic_cache WHERE user_id = ?", existing.getId());
            jdbcTemplate.update("DELETE FROM tb_ai_usage_counter WHERE user_id = ?", existing.getId());
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", existing.getId());
        });
        return userRepository.save(User.builder()
                .googleSub(googleSub)
                .email(email)
                .fullName("AI Feedback IT")
                .tier(SubscriptionTier.PREMIUM)
                .commercialPlan(CommercialPlan.FOUNDER_LIFETIME)
                .build());
    }
}
