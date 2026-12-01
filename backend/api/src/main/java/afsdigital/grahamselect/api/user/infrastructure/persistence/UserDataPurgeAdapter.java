package afsdigital.grahamselect.api.user.infrastructure.persistence;

import afsdigital.grahamselect.common.user.application.repository.UserDataPurgePort;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import afsdigital.grahamselect.api.user.domain.events.UserDataPurgedEvent;
import afsdigital.grahamselect.common.user.application.repository.PurgedSubjectPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Component
public class UserDataPurgeAdapter implements UserDataPurgePort {

    private final JdbcTemplate jdbcTemplate;
    private final UserRepository userRepository;
    private final PurgedSubjectPort purgedSubjectPort;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    public UserDataPurgeAdapter(JdbcTemplate jdbcTemplate,
                                UserRepository userRepository,
                                PurgedSubjectPort purgedSubjectPort,
                                ApplicationEventPublisher eventPublisher,
                                @Qualifier("transactionManager") PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.userRepository = userRepository;
        this.purgedSubjectPort = purgedSubjectPort;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    @Transactional
    public void purgeAllUserData(Long userId) {
        if (userId == null) {
            log.warn("Tentativa de expurgo LGPD com userId nulo ignorada.");
            return;
        }

        log.info("Iniciando expurgo definitivo de dados pessoais (LGPD / FR5) para userId={}", userId);

        Set<String> userIdentifiers = new LinkedHashSet<>();
        userIdentifiers.add(String.valueOf(userId));

        Optional<User> userOpt = userRepository.findById(userId);
        userOpt.ifPresent(u -> {
            if (u.getGoogleSub() != null && !u.getGoogleSub().isBlank()) {
                userIdentifiers.add(u.getGoogleSub());
            }
        });

        for (String idStr : userIdentifiers) {
            // 1. Web Push (notificações - Epic 11)
            deleteQuietly("web_push_notification_logs", "user_id", idStr);
            deleteQuietly("web_push_subscriptions", "user_id", idStr);
            deleteQuietly("web_push_preferences", "user_id", idStr);

            // 2. WhatsApp (notificações - Epic 11)
            deleteQuietly("whatsapp_notification_logs", "user_id", idStr);
            deleteQuietly("whatsapp_notification_preferences", "user_id", idStr);

            // 3. Open Finance (Epic 9)
            deleteQuietly("open_finance_sync_logs", "user_id", idStr);
            deleteQuietly("open_finance_connections", "user_id", idStr);

            // 4. Tags de Portfólio (Epic 8)
            deleteQuietly("asset_tags", "user_id", idStr);
            deleteQuietly("portfolio_tags", "user_id", idStr);

            // 5. Histórico de Trades e Auditorias (Epic 2, 3, 7)
            deleteQuietly("manual_trade_audits", "user_id", idStr);
            deleteQuietly("trades", "user_id", idStr);

            // 6. Perfis Familiares (master_user_id)
            deleteQuietly("family_profiles", "master_user_id", idStr);

            // 7. Metas e Recomendações (Epic 4, 5)
            deleteQuietly("financial_goals", "user_id", idStr);
            deleteQuietly("graham_recommendations", "user_id", idStr);
            deleteQuietly("allocation_goals", "user_id", idStr);

            // 8. Ingestão, DLQ e Status B3 (Epic 1, 6)
            deleteQuietly("ingestion_audits", "user_id", idStr);
            deleteQuietly("dlq_messages", "user_id", idStr);
            deleteQuietly("b3_import_status", "user_id", idStr);
        }

        // 9. Diagrama do Cerrado (Epic 3 - user_id BIGINT FK para users.id)
        deleteQuietly("tb_cerrado_asset_grade", "user_id", userId);
        deleteQuietly("tb_cerrado_preferences", "user_id", userId);

        // 10. Kerno AI (Epic 5 - user_id BIGINT FK para users.id)
        deleteQuietly("tb_ai_diagnostic_cache", "user_id", userId);
        deleteQuietly("tb_ai_usage_counter", "user_id", userId);

        // 11. Quarentena de Mercado (Epic 4 - anulacao de overridden_by_user_id para LGPD)
        nullifyQuietly("tb_market_ticker_quarantine", "overridden_by_user_id", userId);

        // 12. Tombstone (IDs técnicos) para descartar mensagens Kafka/IA em voo; tabela isenta de expurgo
        purgedSubjectPort.recordUserPurged(userIdentifiers);
        eventPublisher.publishEvent(new UserDataPurgedEvent(userId, Set.copyOf(userIdentifiers)));

        log.info("Expurgo definitivo de dados pessoais concluído com sucesso para userId={}", userId);
    }

    @Override
    @Transactional
    public void purgeProfileData(String masterUserId, UUID profileId) {
        if (masterUserId == null || masterUserId.isBlank() || profileId == null) {
            log.warn("Tentativa de expurgo LGPD por CPF com identificadores nulos ignorada.");
            return;
        }
        String profile = profileId.toString();
        log.info("Iniciando expurgo definitivo de CPF da Holding Familiar: profileId={}", profile);

        // Tabelas com profile_id: trades, b3_import_status, open_finance_connections (sync_logs via connection_id).
        // ingestion_audits e dlq_messages só têm user_id (limitação registrada).
        deleteQuietly("trades", "profile_id", profile);
        deleteQuietly("b3_import_status", "profile_id", profile);
        deleteSyncLogsOfProfileConnections(profile);
        deleteQuietly("open_finance_connections", "profile_id", profile);
        int removed = deleteProfileLink(profile, masterUserId);
        if (removed == 0) {
            log.warn("Expurgo por CPF não encontrou vínculo para profileId={}", profile);
        }

        purgedSubjectPort.recordProfilePurged(profile);
        log.info("Expurgo definitivo de CPF concluído para profileId={}", profile);
    }

    @Override
    public int purgeInactiveProfiles() {
        List<Map<String, Object>> candidates = jdbcTemplate.queryForList(
                "SELECT id, master_user_id FROM family_profiles WHERE is_active = false");
        int purged = 0;
        int failed = 0;
        for (Map<String, Object> candidate : candidates) {
            if (candidate.get("id") == null || candidate.get("master_user_id") == null) {
                log.warn("Backfill LGPD ignorou vínculo inativo sem id ou master_user_id");
                failed++;
                continue;
            }
            String profileId = String.valueOf(candidate.get("id"));
            String masterUserId = String.valueOf(candidate.get("master_user_id"));
            try {
                Boolean done = transactionTemplate.execute(status -> purgeProfileIfStillInactive(masterUserId, profileId));
                if (Boolean.TRUE.equals(done)) {
                    purged++;
                }
            } catch (Exception e) {
                failed++;
                log.error("Falha no backfill LGPD do CPF inativo profileId={}", profileId, e);
            }
        }
        log.info("Backfill LGPD de CPFs inativos concluído: candidatos={} expurgados={} falhas={}",
                candidates.size(), purged, failed);
        return purged;
    }

    /** Trava a linha e confirma {@code is_active=false} antes de apagar, para não remover perfil reativado. */
    private boolean purgeProfileIfStillInactive(String masterUserId, String profileId) {
        List<String> locked = jdbcTemplate.queryForList(
                "SELECT id FROM family_profiles WHERE id = ? AND is_active = false FOR UPDATE",
                String.class, profileId);
        if (locked.isEmpty()) {
            log.info("Backfill LGPD ignorou perfil reativado ou já removido profileId={}", profileId);
            return false;
        }
        purgeProfileData(masterUserId, UUID.fromString(profileId));
        return true;
    }

    private void deleteSyncLogsOfProfileConnections(String profileId) {
        try {
            int rows = jdbcTemplate.update(
                    "DELETE FROM open_finance_sync_logs WHERE connection_id IN "
                            + "(SELECT id FROM open_finance_connections WHERE profile_id = ?)", profileId);
            if (rows > 0) {
                log.info("LGPD Purge: removidos {} registros de open_finance_sync_logs do profileId={}", rows, profileId);
            }
        } catch (Exception e) {
            log.error("Erro ao expurgar open_finance_sync_logs do profileId={}: {}", profileId, e.getMessage(), e);
            throw e;
        }
    }

    private int deleteProfileLink(String profileId, String masterUserId) {
        try {
            int rows = jdbcTemplate.update(
                    "DELETE FROM family_profiles WHERE id = ? AND master_user_id = ?", profileId, masterUserId);
            if (rows > 0) {
                log.info("LGPD Purge: removido vínculo family_profiles id={}", profileId);
            }
            return rows;
        } catch (Exception e) {
            log.error("Erro ao expurgar vínculo family_profiles id={}: {}", profileId, e.getMessage(), e);
            throw e;
        }
    }

    private void deleteQuietly(String table, String column, String value) {
        deleteQuietlyInternal(table, column, value);
    }

    private void deleteQuietly(String table, String column, Long value) {
        deleteQuietlyInternal(table, column, value);
    }

    private void deleteQuietlyInternal(String table, String column, Object value) {
        try {
            int rows = jdbcTemplate.update("DELETE FROM " + table + " WHERE " + column + " = ?", value);
            if (rows > 0) {
                log.info("LGPD Purge: removidos {} registros de {}.{}={}", rows, table, column, value);
            }
        } catch (Exception e) {
            log.error("Erro ao expurgar dados na tabela {} para {}={}: {}", table, column, value, e.getMessage(), e);
            throw e;
        }
    }

    private void nullifyQuietly(String table, String column, Long value) {
        try {
            int rows = jdbcTemplate.update("UPDATE " + table + " SET " + column + " = NULL WHERE " + column + " = ?", value);
            if (rows > 0) {
                log.info("LGPD Purge: desvinculados {} registros de {}.{}={}", rows, table, column, value);
            }
        } catch (Exception e) {
            log.error("Erro ao anular referencia de dados pessoais na tabela {} para {}={}: {}", table, column, value, e.getMessage(), e);
            throw e;
        }
    }
}
