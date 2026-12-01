package afsdigital.grahamselect.api.user.infrastructure.spring;

import afsdigital.grahamselect.api.ai.application.AiDiagnosticService;
import afsdigital.grahamselect.api.portfolio.infrastructure.sse.SseNotificationAdapter;
import afsdigital.grahamselect.api.user.domain.events.UserDataPurgedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Após o commit do expurgo de conta, cancela requisições de IA em voo e fecha emitters SSE do usuário.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserPurgeSessionCleanup {

    private final AiDiagnosticService aiDiagnosticService;
    private final SseNotificationAdapter sseNotificationAdapter;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserDataPurged(UserDataPurgedEvent event) {
        log.info("Encerrando sessões em memória do usuário expurgado userId={}", event.userId());
        try {
            aiDiagnosticService.cancelPendingRequestsForUser(event.userId());
            event.userIdentifiers().forEach(sseNotificationAdapter::closeEmittersForUser);
        } catch (Exception e) {
            log.error("Falha ao encerrar sessões em memória do usuário expurgado userId={}", event.userId(), e);
        }
    }
}
