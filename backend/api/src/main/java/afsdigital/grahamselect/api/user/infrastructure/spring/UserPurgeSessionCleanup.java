package afsdigital.grahamselect.api.user.infrastructure.spring;

import afsdigital.grahamselect.api.ai.application.AiDiagnosticService;
import afsdigital.grahamselect.api.portfolio.infrastructure.sse.SseNotificationAdapter;
import afsdigital.grahamselect.api.user.domain.events.UserDataPurgedEvent;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import afsdigital.grahamselect.common.user.domain.events.UserDataPurgedMessage;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Após o commit do expurgo de conta, encerra no pod local as requisições de IA em voo e os emitters SSE
 * do usuário e publica {@code user-data-purged} para que os demais pods façam o mesmo.
 */
@Slf4j
@Component
public class UserPurgeSessionCleanup {

    private final AiDiagnosticService aiDiagnosticService;
    private final SseNotificationAdapter sseNotificationAdapter;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final Executor publishExecutor;
    private final ExecutorService ownedExecutor;

    @Autowired
    public UserPurgeSessionCleanup(AiDiagnosticService aiDiagnosticService,
                                   SseNotificationAdapter sseNotificationAdapter,
                                   KafkaTemplate<String, Object> kafkaTemplate) {
        this(aiDiagnosticService, sseNotificationAdapter, kafkaTemplate, Executors.newVirtualThreadPerTaskExecutor());
    }

    private UserPurgeSessionCleanup(AiDiagnosticService aiDiagnosticService,
                                    SseNotificationAdapter sseNotificationAdapter,
                                    KafkaTemplate<String, Object> kafkaTemplate,
                                    ExecutorService executor) {
        this.aiDiagnosticService = aiDiagnosticService;
        this.sseNotificationAdapter = sseNotificationAdapter;
        this.kafkaTemplate = kafkaTemplate;
        this.publishExecutor = executor;
        this.ownedExecutor = executor;
    }

    UserPurgeSessionCleanup(AiDiagnosticService aiDiagnosticService,
                            SseNotificationAdapter sseNotificationAdapter,
                            KafkaTemplate<String, Object> kafkaTemplate,
                            Executor executor) {
        this.aiDiagnosticService = aiDiagnosticService;
        this.sseNotificationAdapter = sseNotificationAdapter;
        this.kafkaTemplate = kafkaTemplate;
        this.publishExecutor = executor;
        this.ownedExecutor = null;
    }

    @PreDestroy
    void shutdown() {
        if (ownedExecutor == null) {
            return;
        }
        ownedExecutor.shutdown();
        try {
            if (!ownedExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("Publicações pendentes de {} não terminaram antes do shutdown", TopicConstants.USER_DATA_PURGED_TOPIC);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserDataPurged(UserDataPurgedEvent event) {
        cleanupLocalSessions(event.userId(), event.userIdentifiers());
        broadcast(event);
    }

    /** Idempotente: também é chamado pelo consumer broadcast, inclusive no pod que publicou. */
    public void cleanupLocalSessions(Long userId, Set<String> userIdentifiers) {
        log.info("Encerrando sessões em memória do usuário expurgado userId={}", userId);
        try {
            aiDiagnosticService.cancelPendingRequestsForUser(userId);
            userIdentifiers.forEach(sseNotificationAdapter::closeEmittersForUser);
        } catch (Exception e) {
            log.error("Falha ao encerrar sessões em memória do usuário expurgado userId={}", userId, e);
        }
    }

    /** Fora da thread do expurgo: com o broker indisponível, {@code send} bloquearia até {@code max.block.ms}. */
    private void broadcast(UserDataPurgedEvent event) {
        try {
            publishExecutor.execute(() -> publish(event));
        } catch (Exception e) {
            log.error("Falha ao agendar publicação de {} userId={}", TopicConstants.USER_DATA_PURGED_TOPIC, event.userId(), e);
        }
    }

    private void publish(UserDataPurgedEvent event) {
        try {
            kafkaTemplate.send(TopicConstants.USER_DATA_PURGED_TOPIC, String.valueOf(event.userId()),
                            new UserDataPurgedMessage(event.userId(), event.userIdentifiers()))
                    .whenComplete((result, error) -> {
                        if (error != null) {
                            log.error("Falha ao publicar {} userId={}",
                                    TopicConstants.USER_DATA_PURGED_TOPIC, event.userId(), error);
                        }
                    });
        } catch (Exception e) {
            log.error("Falha ao publicar {} userId={}", TopicConstants.USER_DATA_PURGED_TOPIC, event.userId(), e);
        }
    }
}
