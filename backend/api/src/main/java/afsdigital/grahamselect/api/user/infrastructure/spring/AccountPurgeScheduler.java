package afsdigital.grahamselect.api.user.infrastructure.spring;

import afsdigital.grahamselect.common.user.application.repository.AccountDeletionRequestRepository;
import afsdigital.grahamselect.common.user.application.repository.PurgedSubjectPort;
import afsdigital.grahamselect.common.user.application.repository.UserDataPurgePort;
import afsdigital.grahamselect.common.user.application.usecase.ExecuteAccountPurgeUseCase;
import afsdigital.grahamselect.common.user.domain.entities.AccountDeletionRequest;
import afsdigital.grahamselect.common.user.domain.entities.DeletionStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Slf4j
@Component
public class AccountPurgeScheduler {

    static final long TOMBSTONE_TTL_DAYS = 30;

    private final AccountDeletionRequestRepository repository;
    private final ExecuteAccountPurgeUseCase purgeUseCase;
    private final PurgedSubjectPort purgedSubjectPort;
    private final UserDataPurgePort userDataPurgePort;
    private final TransactionTemplate transactionTemplate;

    public AccountPurgeScheduler(AccountDeletionRequestRepository repository, ExecuteAccountPurgeUseCase purgeUseCase, PurgedSubjectPort purgedSubjectPort, UserDataPurgePort userDataPurgePort, @org.springframework.beans.factory.annotation.Qualifier("transactionManager") org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.purgeUseCase = purgeUseCase;
        this.purgedSubjectPort = purgedSubjectPort;
        this.userDataPurgePort = userDataPurgePort;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedRate = 3600000) // 1h
    public void processPendingPurges() {
        log.info("Checking for pending account deletion requests...");
        List<AccountDeletionRequest> pendingRequests = repository.findByStatus(DeletionStatus.PENDING);

        if (pendingRequests.isEmpty()) {
            log.info("No pending deletion requests found.");
            return;
        }

        log.info("Found {} pending deletion requests. Starting purge process...", pendingRequests.size());

        for (AccountDeletionRequest request : pendingRequests) {
            Long requestId = request.getId();
            Long userId = request.getUserId();
            try {
                transactionTemplate.executeWithoutResult(status ->
                        purgeUseCase.execute(request)
                );
            } catch (Exception e) {
                log.error("Failed to process purge request ID: {} for user ID: {}", requestId, userId, e);
                markAsFailed(request, e);
            }
        }
    }

    /** Remove tombstones LGPD com mais de {@value #TOMBSTONE_TTL_DAYS} dias. */
    @Scheduled(fixedRate = 86400000) // 24h
    public void cleanExpiredTombstones() {
        try {
            int removed = purgedSubjectPort.deleteOlderThan(LocalDateTime.now(ZoneOffset.UTC).minusDays(TOMBSTONE_TTL_DAYS));
            log.info("Tombstones LGPD expirados removidos: {}", removed);
        } catch (Exception e) {
            log.error("Falha ao limpar tombstones LGPD expirados", e);
        }
    }

    /** Backfill LGPD: expurga CPFs desvinculados (soft-unlink legado) que ainda mantêm dados. Idempotente. */
    @Scheduled(fixedRate = 86400000, initialDelay = 300000) // 24h; 5 min após o boot para não competir no startup
    public void purgeInactiveFamilyProfiles() {
        log.info("Iniciando backfill LGPD de CPFs inativos...");
        try {
            userDataPurgePort.purgeInactiveProfiles();
        } catch (Exception e) {
            log.error("Falha no backfill LGPD de CPFs inativos", e);
        }
    }

    private void markAsFailed(AccountDeletionRequest request, Exception e) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                request.setStatus(DeletionStatus.FAILED);
                request.setFailureReason(e.getMessage());
                repository.save(request);
            });
        } catch (Exception ex) {
            log.error("Failed to mark request ID: {} as FAILED", request.getId(), ex);
        }
    }
}
