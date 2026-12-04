package afsdigital.grahamselect.api.user;

import afsdigital.grahamselect.api.upload.infrastructure.messaging.KafkaTradeExtractedConsumer;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.BaseRepositoryIT;
import afsdigital.grahamselect.api.user.infrastructure.persistence.jpa.repository.AccountDeletionRequestJpaRepository;
import afsdigital.grahamselect.common.upload.domain.events.TradeExtractedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import afsdigital.grahamselect.common.user.domain.entities.AccountDeletionRequest;
import afsdigital.grahamselect.common.user.domain.entities.DeletionStatus;
import afsdigital.grahamselect.common.user.domain.entities.SubscriptionTier;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import afsdigital.grahamselect.common.user.application.repository.AccountDeletionRequestRepository;
import afsdigital.grahamselect.api.user.infrastructure.spring.AccountPurgeScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class AccountDeletionIT extends BaseRepositoryIT {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountDeletionRequestRepository deletionRequestRepository;

    @Autowired
    private AccountDeletionRequestJpaRepository deletionRequestJpaRepository;

    @Autowired
    private AccountPurgeScheduler purgeScheduler;

    @Autowired
    private afsdigital.grahamselect.common.user.application.repository.UserDataPurgePort userDataPurgePort;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private KafkaTradeExtractedConsumer tradeExtractedConsumer;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM purged_subjects");
        jdbcTemplate.update("DELETE FROM open_finance_sync_logs");
        jdbcTemplate.update("DELETE FROM open_finance_connections");
        jdbcTemplate.update("DELETE FROM ingestion_audits");
        jdbcTemplate.update("DELETE FROM dlq_messages");
        jdbcTemplate.update("DELETE FROM b3_import_status");
        jdbcTemplate.update("DELETE FROM trades");
        jdbcTemplate.update("DELETE FROM tb_ai_diagnostic_cache");
        jdbcTemplate.update("DELETE FROM tb_ai_usage_counter");
        jdbcTemplate.update("DELETE FROM family_profiles");
        jdbcTemplate.update("DELETE FROM tb_cerrado_asset_grade");
        jdbcTemplate.update("DELETE FROM tb_cerrado_preferences");
        jdbcTemplate.update("DELETE FROM tb_market_ticker_quarantine");
        jdbcTemplate.update("DELETE FROM web_push_notification_logs");
        jdbcTemplate.update("DELETE FROM web_push_subscriptions");
        jdbcTemplate.update("DELETE FROM web_push_preferences");
        jdbcTemplate.update("DELETE FROM whatsapp_notification_logs");
        jdbcTemplate.update("DELETE FROM whatsapp_notification_preferences");
        jdbcTemplate.update("DELETE FROM financial_goals");
        deletionRequestJpaRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Full flow: request deletion, cancel it")
    void shouldRequestAndCancelDeletion() throws Exception {
        User user = createAndMockUser("user-1", "user1@example.com");

        String token = "mock-token";
        mockJwt(token, user);

        // 1. Request deletion
        mockMvc.perform(delete("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        Optional<AccountDeletionRequest> requestOpt = deletionRequestRepository.findPendingByUserId(user.getId());
        assertThat(requestOpt).isPresent();

        // 2. Cancel deletion
        mockMvc.perform(post("/api/v1/users/me/cancel-deletion")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        requestOpt = deletionRequestRepository.findById(requestOpt.get().getId());
        assertThat(requestOpt).isPresent();
        assertThat(requestOpt.get().getStatus()).isEqualTo(DeletionStatus.CANCELLED);
    }

    @Test
    @DisplayName("Full flow: request deletion, run purge job")
    void shouldPerformHardDeleteDuringPurge() throws Exception {
        User user = createAndMockUser("purge-user", "purge@example.com");
        String token = "purge-token";
        mockJwt(token, user);

        String sub = user.getGoogleSub();
        jdbcTemplate.update(
                "INSERT INTO whatsapp_notification_preferences (id, user_id, phone_number, opted_in, notify_dividends, notify_rebalance_triggers, notify_goal_milestones, rebalance_drift_threshold_pct, created_at, updated_at) " +
                        "VALUES (?, ?, ?, true, true, true, true, 5.00, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                java.util.UUID.randomUUID().toString(), sub, "+5511999999999"
        );
        jdbcTemplate.update(
                "INSERT INTO whatsapp_notification_logs (id, user_id, event_type, dedup_key, message_preview, provider, status, sent_at) " +
                        "VALUES (?, ?, 'DIVIDEND', 'dedup-wa-test', 'msg', 'mock', 'DELIVERED', CURRENT_TIMESTAMP)",
                java.util.UUID.randomUUID().toString(), sub
        );
        jdbcTemplate.update(
                "INSERT INTO web_push_preferences (id, user_id, opted_in, min_margin_of_safety_pct, only_custody_tickers, created_at, updated_at) " +
                        "VALUES (?, ?, true, 20.00, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                java.util.UUID.randomUUID().toString(), sub
        );
        jdbcTemplate.update(
                "INSERT INTO web_push_subscriptions (id, user_id, endpoint, endpoint_hash, p256dh_key, auth_key, active, created_at, updated_at) " +
                        "VALUES (?, ?, 'https://push.example.com/test', 'hash-test-1', 'key', 'auth', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                java.util.UUID.randomUUID().toString(), sub
        );
        jdbcTemplate.update(
                "INSERT INTO web_push_notification_logs (id, user_id, event_type, dedup_key, title, message_preview, provider, status, sent_at) " +
                        "VALUES (?, ?, 'GRAHAM_BUY_ZONE', 'dedup-wp-test', 'title', 'msg', 'mock', 'DELIVERED', CURRENT_TIMESTAMP)",
                java.util.UUID.randomUUID().toString(), sub
        );
        jdbcTemplate.update(
                "INSERT INTO financial_goals (id, user_id, goal_type, target_value, monthly_contribution, estimated_years, created_at, updated_at) " +
                        "VALUES (?, ?, 'PATRIMONIO_TOTAL', 10000.00, 500.00, 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                java.util.UUID.randomUUID().toString(), sub
        );
        jdbcTemplate.update(
                "INSERT INTO tb_cerrado_preferences (user_id, target_acoes_br, target_fiis, target_renda_fixa, target_internacional, target_cripto, graham_multiplier, graham_filter_enabled, updated_at) " +
                        "VALUES (?, 35.00, 25.00, 25.00, 14.00, 1.00, 1.30, true, CURRENT_TIMESTAMP)",
                user.getId()
        );
        jdbcTemplate.update(
                "INSERT INTO tb_cerrado_asset_grade (user_id, ticker, macro_class, sub_class, quality_grade, quarantine_corporate_event, updated_at) " +
                        "VALUES (?, 'WEGE3', 'ACOES_BR', 'EQUITY_GROWTH', 9, false, CURRENT_TIMESTAMP)",
                user.getId()
        );
        jdbcTemplate.update(
                "INSERT INTO tb_ai_diagnostic_cache (user_id, portfolio_state_hash, model_version, prompt_version, json_payload, created_at, expires_at) " +
                        "VALUES (?, 'abc123hash', 'gemini-2.5-flash', 'v1', '{\"resumoExecutivo\":\"ok\"}', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                user.getId()
        );
        jdbcTemplate.update(
                "INSERT INTO tb_ai_usage_counter (user_id, usage_date, daily_call_count, updated_at) " +
                        "VALUES (?, CURRENT_DATE, 2, CURRENT_TIMESTAMP)",
                user.getId()
        );
        String dependentProfileId = java.util.UUID.randomUUID().toString();
        jdbcTemplate.update(
                "INSERT INTO family_profiles (id, master_user_id, cpf_digits, name, relationship, is_active, is_minor, legal_guardian_consent, legal_guardian_consent_at, created_at, updated_at) " +
                        "VALUES (?, ?, '12345678909', 'Dependente Teste', 'FILHO', true, true, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                dependentProfileId, user.getId().toString()
        );
        jdbcTemplate.update(
                "INSERT INTO trades (id, user_id, profile_id, ticker, trade_date, quantity, price, broker, side, created_at) " +
                        "VALUES (?, ?, ?, 'PETR4', CURRENT_DATE, 10.0000, 35.0000, 'XP', 'COMPRA', CURRENT_TIMESTAMP)",
                java.util.UUID.randomUUID().toString(), sub, dependentProfileId
        );
        jdbcTemplate.update(
                "INSERT INTO b3_import_status (correlation_id, user_id, profile_id, file_name, status, processed_rows, successful_rows, failed_rows, duplicated_rows, created_at, updated_at) " +
                        "VALUES (?, ?, ?, 'b3-dep.xlsx', 'COMPLETED', 1, 1, 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                java.util.UUID.randomUUID().toString(), sub, dependentProfileId
        );
        jdbcTemplate.update(
                "INSERT INTO tb_market_ticker_quarantine (ticker, status, frozen_price, anomalous_price, variation_percent, created_at, updated_at, overridden_at, overridden_by_user_id) " +
                        "VALUES ('PETR4', 'OVERRIDDEN', 40.0000, 20.0000, 50.0000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)",
                user.getId()
        );

        jdbcTemplate.update(
                "INSERT INTO ingestion_audits (user_id, correlation_id, file_name, upload_date, status, total_lines, processed_lines, error_lines, created_at) " +
                        "VALUES (?, 'corr-audit', 'b3.xlsx', CURRENT_TIMESTAMP, 'COMPLETED', 1, 1, 0, CURRENT_TIMESTAMP)",
                sub
        );
        jdbcTemplate.update(
                "INSERT INTO dlq_messages (event_id, correlation_id, user_id, file_name, error_message, original_topic, status, created_at, updated_at) " +
                        "VALUES (?, 'corr-dlq', ?, 'b3.xlsx', 'erro', 'trade-extracted', 'PENDING', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                UUID.randomUUID().toString(), sub
        );
        seedOpenFinanceConnection(sub, dependentProfileId);

        Integer waPrefsBefore = jdbcTemplate.queryForObject("SELECT count(*) FROM whatsapp_notification_preferences WHERE user_id = ?", Integer.class, sub);
        assertThat(waPrefsBefore).isEqualTo(1);

        // 1. Request deletion
        String responseContent = mockMvc.perform(delete("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        long requestId = Long.parseLong(com.jayway.jsonpath.JsonPath.read(responseContent, "$.data.requestId").toString());

        // 2. Run purge scheduler
        purgeScheduler.processPendingPurges();

        // 3. Verify user is gone
        assertThat(userRepository.findById(user.getId())).isEmpty();

        // 4. Verify request is COMPLETED
        Optional<AccountDeletionRequest> requestOpt = deletionRequestRepository.findById(requestId);
        assertThat(requestOpt).isPresent();
        assertThat(requestOpt.get().getStatus()).isEqualTo(DeletionStatus.COMPLETED);
        assertThat(requestOpt.get().getUserId()).isNull(); // Should be null due to ON DELETE SET NULL

        // 5. Verify LGPD purge removed all notifications and personal data
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM whatsapp_notification_preferences WHERE user_id = ?", Integer.class, sub)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM whatsapp_notification_logs WHERE user_id = ?", Integer.class, sub)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM web_push_preferences WHERE user_id = ?", Integer.class, sub)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM web_push_subscriptions WHERE user_id = ?", Integer.class, sub)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM web_push_notification_logs WHERE user_id = ?", Integer.class, sub)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM financial_goals WHERE user_id = ?", Integer.class, sub)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tb_cerrado_preferences WHERE user_id = ?", Integer.class, user.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tb_cerrado_asset_grade WHERE user_id = ?", Integer.class, user.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tb_ai_diagnostic_cache WHERE user_id = ?", Integer.class, user.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tb_ai_usage_counter WHERE user_id = ?", Integer.class, user.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM family_profiles WHERE master_user_id = ?", Integer.class, user.getId().toString())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM trades WHERE user_id = ?", Integer.class, sub)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM b3_import_status WHERE user_id = ?", Integer.class, sub)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tb_market_ticker_quarantine WHERE overridden_by_user_id = ?", Integer.class, user.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tb_market_ticker_quarantine WHERE ticker = 'PETR4' AND overridden_by_user_id IS NULL", Integer.class)).isEqualTo(1);
        assertThat(count("ingestion_audits", "user_id", sub)).isZero();
        assertThat(count("dlq_messages", "user_id", sub)).isZero();
        assertThat(count("open_finance_connections", "user_id", sub)).isZero();
        assertThat(count("open_finance_sync_logs", "user_id", sub)).isZero();

        // 6. Varredura genérica: nenhuma tabela com coluna de usuário mantém registros do users.id / google_sub
        assertNoOrphansInAnyTable(user.getId(), sub);

        // 7. Tombstone (IDs técnicos) registrado para descartar jobs em voo
        assertThat(count("purged_subjects", "subject_id", sub)).isEqualTo(1);
        assertThat(count("purged_subjects", "subject_id", user.getId().toString())).isEqualTo(1);
    }

    @Test
    @DisplayName("CPF secundário: DELETE hard-delete só do profile_id, preservando titular e demais membros")
    void shouldHardDeleteOnlyTargetProfileKeepingOwnerAndOtherMembers() throws Exception {
        User owner = createPremiumUser("granular-owner");
        mockJwt("granular-token", owner);
        String sub = owner.getGoogleSub();
        String profileA = UUID.randomUUID().toString();
        String profileB = UUID.randomUUID().toString();
        insertFamilyProfile(profileA, sub, "52998224725");
        insertFamilyProfile(profileB, sub, "12345678909");
        insertTrade(sub, profileA, "PETR4");
        insertTrade(sub, profileB, "VALE3");
        insertTrade(sub, null, "ITUB4");
        insertB3Status(sub, profileA);
        insertB3Status(sub, profileB);
        seedOpenFinanceConnection(sub, profileA);
        seedOpenFinanceConnection(sub, profileB);

        mockMvc.perform(delete("/api/v1/family-profiles/" + profileA)
                        .header("Authorization", "Bearer granular-token"))
                .andExpect(status().isNoContent());

        assertThat(count("trades", "profile_id", profileA)).isZero();
        assertThat(count("b3_import_status", "profile_id", profileA)).isZero();
        assertThat(count("open_finance_connections", "profile_id", profileA)).isZero();
        assertThat(count("family_profiles", "id", profileA)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM open_finance_sync_logs WHERE connection_id NOT IN (SELECT id FROM open_finance_connections)",
                Integer.class)).isZero();

        // titular e demais membros intactos
        assertThat(count("family_profiles", "id", profileB)).isEqualTo(1);
        assertThat(count("trades", "profile_id", profileB)).isEqualTo(1);
        assertThat(count("b3_import_status", "profile_id", profileB)).isEqualTo(1);
        assertThat(count("open_finance_connections", "profile_id", profileB)).isEqualTo(1);
        assertThat(count("open_finance_sync_logs", "user_id", sub)).isEqualTo(1);
        assertThat(count("trades", "user_id", sub)).isEqualTo(2);
        assertThat(userRepository.findById(owner.getId())).isPresent();
        assertThat(count("purged_subjects", "subject_id", profileA)).isEqualTo(1);
    }

    @Test
    @DisplayName("CPF de outro titular: 404 e nada removido")
    void shouldReturn404AndKeepDataWhenProfileBelongsToAnotherOwner() throws Exception {
        User owner = createPremiumUser("real-owner");
        User intruder = createPremiumUser("intruder");
        mockJwt("intruder-token", intruder);
        String profile = UUID.randomUUID().toString();
        insertFamilyProfile(profile, owner.getGoogleSub(), "52998224725");
        insertTrade(owner.getGoogleSub(), profile, "PETR4");

        mockMvc.perform(delete("/api/v1/family-profiles/" + profile)
                        .header("Authorization", "Bearer intruder-token"))
                .andExpect(status().isNotFound());

        assertThat(count("family_profiles", "id", profile)).isEqualTo(1);
        assertThat(count("trades", "profile_id", profile)).isEqualTo(1);
        assertThat(count("purged_subjects", "subject_id", profile)).isZero();
    }

    @Test
    @DisplayName("Job em voo: trade Kafka que chega após expurgo de CPF ou de conta é descartado")
    void shouldDiscardInFlightTradeEventsAfterPurge() throws Exception {
        User user = createPremiumUser("inflight-user");
        mockJwt("inflight-token", user);
        String sub = user.getGoogleSub();
        String profile = UUID.randomUUID().toString();
        insertFamilyProfile(profile, sub, "52998224725");
        insertTrade(sub, profile, "PETR4");

        mockMvc.perform(delete("/api/v1/family-profiles/" + profile)
                        .header("Authorization", "Bearer inflight-token"))
                .andExpect(status().isNoContent());

        tradeExtractedConsumer.consume(objectMapper.writeValueAsString(tradeEvent(sub, profile, "VALE3")));
        assertThat(count("trades", "profile_id", profile)).isZero();

        mockMvc.perform(delete("/api/v1/users/me").header("Authorization", "Bearer inflight-token"))
                .andExpect(status().isAccepted());
        purgeScheduler.processPendingPurges();
        assertThat(userRepository.findById(user.getId())).isEmpty();

        tradeExtractedConsumer.consume(objectMapper.writeValueAsString(tradeEvent(sub, null, "WEGE3")));
        assertThat(count("trades", "user_id", sub)).isZero();
    }

    @Test
    @DisplayName("Concorrência: workers disparando durante e após o expurgo não deixam órfãos")
    void shouldLeaveNoOrphansWhenWorkersRaceWithPurge() throws Exception {
        User user = createAndMockUser("race-user", "race@example.com");
        mockJwt("race-token", user);
        String sub = user.getGoogleSub();
        mockMvc.perform(delete("/api/v1/users/me").header("Authorization", "Bearer race-token"))
                .andExpect(status().isAccepted());

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            Future<?> purge = pool.submit(() -> purgeScheduler.processPendingPurges());
            purge.get(60, TimeUnit.SECONDS);
            List<Future<?>> workers = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                String ticker = "RACE" + i;
                workers.add(pool.submit(() -> {
                    tradeExtractedConsumer.consume(objectMapper.writeValueAsString(tradeEvent(sub, null, ticker)));
                    return null;
                }));
            }
            for (Future<?> worker : workers) {
                worker.get(60, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(userRepository.findById(user.getId())).isEmpty();
        assertNoOrphansInAnyTable(user.getId(), sub);
    }

    @Test
    @DisplayName("Tombstones expirados (>30 dias) são limpos pelo scheduler; recentes permanecem")
    void shouldCleanExpiredTombstonesOnly() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbcTemplate.update("INSERT INTO purged_subjects (subject_type, subject_id, purged_at) VALUES ('USER', 'old-subject', ?)", now.minusDays(31));
        jdbcTemplate.update("INSERT INTO purged_subjects (subject_type, subject_id, purged_at) VALUES ('USER', 'recent-subject', ?)", now.minusDays(5));

        purgeScheduler.cleanExpiredTombstones();

        assertThat(count("purged_subjects", "subject_id", "old-subject")).isZero();
        assertThat(count("purged_subjects", "subject_id", "recent-subject")).isEqualTo(1);
    }

    @Test
    @DisplayName("Duplicate deletion request should return 409 Conflict")
    void shouldReturn409WhenDuplicateDeletionRequest() throws Exception {
        User user = createAndMockUser("dup-user", "dup@example.com");
        String token = "dup-token";
        mockJwt(token, user);

        // 1. First request - should succeed
        mockMvc.perform(delete("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted());

        // 2. Second request - should return 409
        mockMvc.perform(delete("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Cancel without pending request should return 404")
    void shouldReturn404WhenNoPendingDeletionRequest() throws Exception {
        User user = createAndMockUser("no-pending-user", "nopending@example.com");
        String token = "no-pending-token";
        mockJwt(token, user);

        // Cancel without prior request
        mockMvc.perform(post("/api/v1/users/me/cancel-deletion")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Deletion endpoints should not require @RequirePremium - FREE tier can delete")
    void shouldAllowFreeTierToDeleteAccount() throws Exception {
        User user = User.builder()
                .googleSub("free-user-sub")
                .email("free@example.com")
                .fullName("Free User")
                .tier(SubscriptionTier.FREE)
                .build();
        user = userRepository.save(user);

        String token = "free-token";
        mockJwt(token, user);

        mockMvc.perform(delete("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted());
    }

    private User createPremiumUser(String sub) {
        return userRepository.save(User.builder()
                .googleSub(sub)
                .email(sub + "@example.com")
                .fullName("Premium User")
                .tier(SubscriptionTier.PREMIUM)
                .build());
    }

    @Test
    @DisplayName("Backfill: CPFs inativos (soft-unlink legado) são expurgados; ativos e titular permanecem; reexecução é inócua")
    void shouldBackfillInactiveProfilesKeepingActiveOnes() {
        User owner = createPremiumUser("backfill-owner");
        String sub = owner.getGoogleSub();
        String inactiveA = UUID.randomUUID().toString();
        String inactiveB = UUID.randomUUID().toString();
        String active = UUID.randomUUID().toString();
        insertFamilyProfile(inactiveA, sub, "52998224725");
        insertFamilyProfile(inactiveB, sub, "11144477735");
        insertFamilyProfile(active, sub, "12345678909");
        jdbcTemplate.update("UPDATE family_profiles SET is_active = false WHERE id IN (?, ?)", inactiveA, inactiveB);
        for (String profile : List.of(inactiveA, inactiveB, active)) {
            insertTrade(sub, profile, "PETR4");
            insertB3Status(sub, profile);
            seedOpenFinanceConnection(sub, profile);
        }
        insertTrade(sub, null, "ITUB4");

        purgeScheduler.purgeInactiveFamilyProfiles();

        for (String profile : List.of(inactiveA, inactiveB)) {
            assertThat(count("family_profiles", "id", profile)).isZero();
            assertThat(count("trades", "profile_id", profile)).isZero();
            assertThat(count("b3_import_status", "profile_id", profile)).isZero();
            assertThat(count("open_finance_connections", "profile_id", profile)).isZero();
            assertThat(count("purged_subjects", "subject_id", profile)).isEqualTo(1);
        }
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM open_finance_sync_logs WHERE connection_id NOT IN (SELECT id FROM open_finance_connections)",
                Integer.class)).isZero();
        assertThat(count("family_profiles", "id", active)).isEqualTo(1);
        assertThat(count("trades", "profile_id", active)).isEqualTo(1);
        assertThat(count("b3_import_status", "profile_id", active)).isEqualTo(1);
        assertThat(count("open_finance_connections", "profile_id", active)).isEqualTo(1);
        assertThat(count("trades", "user_id", sub)).isEqualTo(2);
        assertThat(userRepository.findById(owner.getId())).isPresent();

        assertThat(userDataPurgePort.purgeInactiveProfiles()).isZero();

        assertThat(count("purged_subjects", "subject_id", inactiveA)).isEqualTo(1);
        assertThat(count("family_profiles", "master_user_id", sub)).isEqualTo(1);
        assertThat(count("trades", "user_id", sub)).isEqualTo(2);
    }

    @Test
    @DisplayName("Backfill: perfil reativado antes do purge não perde dados (guard is_active=false)")
    void shouldNotPurgeProfileReactivatedBeforeBackfill() {
        User owner = createPremiumUser("backfill-reactivated");
        String sub = owner.getGoogleSub();
        String profile = UUID.randomUUID().toString();
        insertFamilyProfile(profile, sub, "52998224725");
        jdbcTemplate.update("UPDATE family_profiles SET is_active = false WHERE id = ?", profile);
        insertTrade(sub, profile, "PETR4");
        jdbcTemplate.update("UPDATE family_profiles SET is_active = true WHERE id = ?", profile);

        int purged = userDataPurgePort.purgeInactiveProfiles();

        assertThat(purged).isZero();
        assertThat(count("family_profiles", "id", profile)).isEqualTo(1);
        assertThat(count("trades", "profile_id", profile)).isEqualTo(1);
        assertThat(count("purged_subjects", "subject_id", profile)).isZero();
    }

    private int count(String table, String column, String value) {
        Integer total = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, value);
        return total == null ? 0 : total;
    }

    private void insertFamilyProfile(String id, String masterUserId, String cpf) {
        jdbcTemplate.update(
                "INSERT INTO family_profiles (id, master_user_id, cpf_digits, name, relationship, is_active, is_minor, legal_guardian_consent, created_at, updated_at) " +
                        "VALUES (?, ?, ?, 'Membro', 'FILHO', true, false, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                id, masterUserId, cpf
        );
    }

    private void insertTrade(String userId, String profileId, String ticker) {
        jdbcTemplate.update(
                "INSERT INTO trades (id, user_id, profile_id, ticker, trade_date, quantity, price, broker, side, created_at) " +
                        "VALUES (?, ?, ?, ?, CURRENT_DATE, 10.0000, 35.0000, 'XP', 'COMPRA', CURRENT_TIMESTAMP)",
                UUID.randomUUID().toString(), userId, profileId, ticker
        );
    }

    private void insertB3Status(String userId, String profileId) {
        jdbcTemplate.update(
                "INSERT INTO b3_import_status (correlation_id, user_id, profile_id, file_name, status, processed_rows, successful_rows, failed_rows, duplicated_rows, created_at, updated_at) " +
                        "VALUES (?, ?, ?, 'b3.xlsx', 'COMPLETED', 1, 1, 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                UUID.randomUUID().toString(), userId, profileId
        );
    }

    private void seedOpenFinanceConnection(String userId, String profileId) {
        String connectionId = UUID.randomUUID().toString();
        jdbcTemplate.update(
                "INSERT INTO open_finance_connections (id, user_id, profile_id, institution_id, institution_name, status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, 'Banco Teste', 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                connectionId, userId, profileId, "inst-" + connectionId
        );
        jdbcTemplate.update(
                "INSERT INTO open_finance_sync_logs (id, connection_id, user_id, started_at, sync_type, positions_fetched, transactions_fetched, trades_created, trades_duplicated, status, created_at) " +
                        "VALUES (?, ?, ?, CURRENT_TIMESTAMP, 'FULL', 0, 0, 0, 0, 'SUCCESS', CURRENT_TIMESTAMP)",
                UUID.randomUUID().toString(), connectionId, userId
        );
    }

    private TradeExtractedEvent tradeEvent(String userId, String profileId, String ticker) {
        return TradeExtractedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .version("v1")
                .timestamp(OffsetDateTime.now(ZoneOffset.UTC))
                .userId(userId)
                .profileId(profileId)
                .correlationId("corr-" + UUID.randomUUID())
                .ticker(ticker)
                .tradeDate(LocalDate.of(2026, 6, 10))
                .side("COMPRA")
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("30.00"))
                .broker("XP")
                .build();
    }

    /**
     * Varre todas as tabelas com coluna de usuário (user_id, master_user_id, overridden_by_user_id)
     * e garante que nenhuma mantém registros do users.id ou google_sub expurgado.
     */
    private void assertNoOrphansInAnyTable(Long userId, String googleSub) {
        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                "SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS " +
                        "WHERE LOWER(COLUMN_NAME) IN ('user_id', 'master_user_id', 'overridden_by_user_id') " +
                        "AND UPPER(TABLE_SCHEMA) = 'PUBLIC'");
        assertThat(columns).isNotEmpty();
        for (Map<String, Object> column : columns) {
            String table = String.valueOf(column.get("TABLE_NAME"));
            String name = String.valueOf(column.get("COLUMN_NAME"));
            String type = String.valueOf(column.get("DATA_TYPE")).toUpperCase();
            if (type.contains("CHAR")) {
                for (String identifier : List.of(String.valueOf(userId), googleSub)) {
                    assertThat(jdbcTemplate.queryForObject(
                            "SELECT count(*) FROM " + table + " WHERE " + name + " = ?", Integer.class, identifier))
                            .as("órfãos em %s.%s para %s", table, name, identifier).isZero();
                }
            } else {
                assertThat(jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM " + table + " WHERE " + name + " = ?", Integer.class, userId))
                        .as("órfãos em %s.%s para userId", table, name).isZero();
            }
        }
    }

    private User createAndMockUser(String sub, String email) {
        User user = User.builder()
                .googleSub(sub)
                .email(email)
                .fullName("Test User")
                .tier(SubscriptionTier.FREE)
                .build();
        return userRepository.save(user);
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
}
