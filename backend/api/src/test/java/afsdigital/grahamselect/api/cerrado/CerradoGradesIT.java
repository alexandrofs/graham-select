package afsdigital.grahamselect.api.cerrado;

import afsdigital.grahamselect.api.valuation.infrastructure.persistence.BaseRepositoryIT;
import afsdigital.grahamselect.common.ai.application.service.AiDiagnosticCacheService;
import afsdigital.grahamselect.common.portfolio.application.repository.TradePort;
import afsdigital.grahamselect.common.portfolio.domain.entities.Trade;
import afsdigital.grahamselect.common.user.domain.entities.CommercialPlan;
import afsdigital.grahamselect.common.user.domain.entities.SubscriptionTier;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class CerradoGradesIT extends BaseRepositoryIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TradePort tradePort;

    @Autowired
    private AiDiagnosticCacheService aiDiagnosticCacheService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM tb_ai_diagnostic_cache");
        jdbcTemplate.update("DELETE FROM tb_cerrado_asset_grade");
        jdbcTemplate.update("DELETE FROM tb_cerrado_preferences");
        jdbcTemplate.update("DELETE FROM trades");
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("GET /api/v1/cerrado/grades should allow FREE users and return default grade 6 with broad ETF / TESOURO exemptions")
    void shouldAllowGetForFreeUserWithDefaults() throws Exception {
        mockMvc.perform(get("/api/v1/cerrado/grades"))
                .andExpect(status().isUnauthorized());

        User freeUser = createUser("grades-free-sub", "free-grades@kerno.test", SubscriptionTier.FREE, CommercialPlan.FREE);
        mockJwt("free-grades-token", freeUser);

        saveBuyTrade(freeUser.getGoogleSub(), "WEGE3", "Ações");
        saveBuyTrade(freeUser.getGoogleSub(), "BOVA11F", "Ações");
        saveBuyTrade(freeUser.getGoogleSub(), "TESOURO SELIC 2029", "Renda Fixa");

        mockMvc.perform(get("/api/v1/cerrado/grades")
                        .header("Authorization", "Bearer free-grades-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasPreferences").value(false))
                .andExpect(jsonPath("$.defaultNeutralGrade").value(6))
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.items[0].ticker").value("BOVA11F"))
                .andExpect(jsonPath("$.items[0].qualityGrade").value(6))
                .andExpect(jsonPath("$.items[0].ceilingExempt").value(true))
                .andExpect(jsonPath("$.items[0].riskCeilingPct").value(nullValue()))
                .andExpect(jsonPath("$.items[1].ticker").value("TESOURO SELIC 2029"))
                .andExpect(jsonPath("$.items[1].subClass").value("TREASURY_POST_FIXED"))
                .andExpect(jsonPath("$.items[1].ceilingExempt").value(true))
                .andExpect(jsonPath("$.items[2].ticker").value("WEGE3"))
                .andExpect(jsonPath("$.items[2].qualityGrade").value(6))
                .andExpect(jsonPath("$.items[2].riskCeilingPct").value(6.00));
    }

    @Test
    @DisplayName("PUT /api/v1/cerrado/grades should return 403 upgrade-required for FREE users")
    void shouldBlockPutForFreeUser() throws Exception {
        User freeUser = createUser("grades-put-free-sub", "put-free@kerno.test", SubscriptionTier.FREE, CommercialPlan.FREE);
        mockJwt("put-free-token", freeUser);

        String payload = """
                {
                  "items": [
                    {
                      "ticker": "WEGE3",
                      "macroClass": "ACOES_BR",
                      "subClass": "EQUITY_GROWTH",
                      "qualityGrade": 9
                    }
                  ]
                }
                """;

        mockMvc.perform(put("/api/v1/cerrado/grades")
                        .header("Authorization", "Bearer put-free-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("urn:problem-type:upgrade-required"));
    }

    @Test
    @DisplayName("PUT /api/v1/cerrado/grades should upsert grades, recalculate effectiveTargetPct, invalidate AI cache, and enforce multi-tenant isolation")
    void shouldUpsertGradesAndRecalculate() throws Exception {
        User proUser = createUser("grades-pro-sub", "pro-grades@kerno.test", SubscriptionTier.TRIAL, CommercialPlan.PRO_TRIAL);
        User otherUser = createUser("grades-other-sub", "other-grades@kerno.test", SubscriptionTier.TRIAL, CommercialPlan.PRO_TRIAL);
        mockJwt("pro-grades-token", proUser);
        mockJwt("other-grades-token", otherUser);

        saveBuyTrade(proUser.getGoogleSub(), "WEGE3", "Ações");
        saveBuyTrade(proUser.getGoogleSub(), "PETR4", "Ações");
        saveBuyTrade(otherUser.getGoogleSub(), "VALE3", "Ações");

        String prefsPayload = """
                {
                  "targetAcoesBr": 20.00,
                  "targetFiis": 30.00,
                  "targetRendaFixa": 30.00,
                  "targetInternacional": 20.00,
                  "targetCripto": 0.00
                }
                """;
        mockMvc.perform(put("/api/v1/cerrado/preferences")
                        .header("Authorization", "Bearer pro-grades-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(prefsPayload))
                .andExpect(status().isOk());

        aiDiagnosticCacheService.saveDiagnostic(
                proUser.getId(),
                "hash-grades",
                "gemini-2.5-flash",
                "v1",
                "{\"summary\":\"cached\"}"
        );

        String putPayload = """
                {
                  "items": [
                    {
                      "ticker": "WEGE3",
                      "macroClass": "ACOES_BR",
                      "subClass": "EQUITY_GROWTH",
                      "qualityGrade": 9
                    },
                    {
                      "ticker": "PETR4",
                      "macroClass": "ACOES_BR",
                      "subClass": "EQUITY_DEFENSIVE",
                      "qualityGrade": 3
                    }
                  ]
                }
                """;

        mockMvc.perform(put("/api/v1/cerrado/grades")
                        .header("Authorization", "Bearer pro-grades-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(putPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasPreferences").value(true))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.items[0].qualityGrade").value(3))
                .andExpect(jsonPath("$.items[0].quarantined").value(true))
                .andExpect(jsonPath("$.items[0].riskCeilingPct").value(0.00))
                .andExpect(jsonPath("$.items[0].effectiveTargetPct").value(0.00))
                .andExpect(jsonPath("$.items[1].ticker").value("WEGE3"))
                .andExpect(jsonPath("$.items[1].qualityGrade").value(9))
                .andExpect(jsonPath("$.items[1].riskCeilingPct").value(10.00))
                .andExpect(jsonPath("$.items[1].effectiveTargetPct").value(10.00))
                .andExpect(jsonPath("$.items[1].ceilingApplied").value(true));

        assertThat(countAiCacheRows(proUser.getId())).isZero();

        // Second PUT upsert should update without 409 conflict
        String upsertPayload = """
                {
                  "items": [
                    {
                      "ticker": "PETR4",
                      "macroClass": "ACOES_BR",
                      "subClass": "EQUITY_DEFENSIVE",
                      "qualityGrade": 7
                    }
                  ]
                }
                """;
        mockMvc.perform(put("/api/v1/cerrado/grades")
                        .header("Authorization", "Bearer pro-grades-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(upsertPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.items[0].qualityGrade").value(7))
                .andExpect(jsonPath("$.items[0].quarantined").value(false))
                .andExpect(jsonPath("$.items[0].riskCeilingPct").value(6.00));

        // Multi-tenant isolation: otherUser only sees VALE3
        mockMvc.perform(get("/api/v1/cerrado/grades")
                        .header("Authorization", "Bearer other-grades-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].ticker").value("VALE3"));
    }

    @Test
    @DisplayName("PUT /api/v1/cerrado/grades should return 422 ProblemDetail on invalid payload")
    void shouldReturn422OnInvalidPayload() throws Exception {
        User proUser = createUser("grades-422-sub", "422-grades@kerno.test", SubscriptionTier.TRIAL, CommercialPlan.PRO_TRIAL);
        mockJwt("422-grades-token", proUser);

        String invalidPayload = """
                {
                  "items": [
                    {
                      "ticker": "WEGE3",
                      "macroClass": "INVALID_ENUM",
                      "subClass": "EQUITY_GROWTH",
                      "qualityGrade": 8
                    }
                  ]
                }
                """;

        mockMvc.perform(put("/api/v1/cerrado/grades")
                        .header("Authorization", "Bearer 422-grades-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Cerrado Validation Error"));
    }

    private User createUser(String sub, String email, SubscriptionTier tier, CommercialPlan plan) {
        return userRepository.save(User.builder()
                .googleSub(sub)
                .email(email)
                .fullName("Cerrado Grades IT User")
                .tier(tier)
                .commercialPlan(plan)
                .build());
    }

    private void mockJwt(String token, User user) {
        Jwt jwt = Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .claim("sub", user.getGoogleSub())
                .claim("email", user.getEmail())
                .claim("name", user.getId().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        when(jwtDecoder.decode(token)).thenReturn(jwt);
    }

    private void saveBuyTrade(String googleSub, String ticker, String assetClass) {
        tradePort.save(Trade.builder()
                .id(UUID.randomUUID())
                .userId(googleSub)
                .ticker(ticker)
                .side("COMPRA")
                .tradeDate(LocalDate.now(ZoneOffset.UTC))
                .quantity(BigDecimal.TEN)
                .price(BigDecimal.TEN)
                .broker("Clear")
                .assetClass(assetClass)
                .createdAt(LocalDateTime.now(ZoneOffset.UTC))
                .build());
    }

    private int countAiCacheRows(Long userId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tb_ai_diagnostic_cache WHERE user_id = ?",
                Integer.class,
                userId
        );
        return count != null ? count : 0;
    }
}
