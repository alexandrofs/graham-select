package afsdigital.grahamselect.api.user.infrastructure.spring;

import afsdigital.grahamselect.api.ai.application.AiDiagnosticService;
import afsdigital.grahamselect.api.portfolio.infrastructure.sse.SseNotificationAdapter;
import afsdigital.grahamselect.api.user.domain.events.UserDataPurgedEvent;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import afsdigital.grahamselect.common.user.domain.events.UserDataPurgedMessage;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class UserPurgeSessionCleanupTest {

    private final AiDiagnosticService ai = mock(AiDiagnosticService.class);
    private final SseNotificationAdapter sse = mock(SseNotificationAdapter.class);
    private final KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
    private final UserPurgeSessionCleanup cleanup = new UserPurgeSessionCleanup(ai, sse, kafka, (java.util.concurrent.Executor) Runnable::run);

    @Test
    void shouldCancelAiRequestsAndCloseEmittersForBothIdentifiers() {
        when(kafka.send(any(String.class), any(String.class), any())).thenReturn(new CompletableFuture<>());

        cleanup.onUserDataPurged(new UserDataPurgedEvent(7L, Set.of("7", "google-sub-7")));

        verify(ai).cancelPendingRequestsForUser(7L);
        verify(sse).closeEmittersForUser("7");
        verify(sse).closeEmittersForUser("google-sub-7");
    }

    @Test
    void shouldBroadcastPurgeToOtherPods() {
        when(kafka.send(any(String.class), any(String.class), any())).thenReturn(new CompletableFuture<>());
        Set<String> identifiers = Set.of("7", "google-sub-7");

        cleanup.onUserDataPurged(new UserDataPurgedEvent(7L, identifiers));

        verify(kafka).send(eq(TopicConstants.USER_DATA_PURGED_TOPIC), eq("7"),
                eq(new UserDataPurgedMessage(7L, identifiers)));
    }

    @Test
    void shouldKeepLocalCleanupWhenKafkaPublishFails() {
        when(kafka.send(any(String.class), any(String.class), any())).thenThrow(new IllegalStateException("broker down"));

        cleanup.onUserDataPurged(new UserDataPurgedEvent(7L, Set.of("7")));

        verify(ai).cancelPendingRequestsForUser(7L);
        verify(sse).closeEmittersForUser("7");
    }

    @Test
    void shouldKeepBroadcastingWhenLocalCleanupFails() {
        when(kafka.send(any(String.class), any(String.class), any())).thenReturn(new CompletableFuture<>());
        org.mockito.Mockito.doThrow(new IllegalStateException("boom")).when(ai).cancelPendingRequestsForUser(7L);

        cleanup.onUserDataPurged(new UserDataPurgedEvent(7L, Set.of("7")));

        verify(kafka).send(eq(TopicConstants.USER_DATA_PURGED_TOPIC), eq("7"), any());
    }

    @Test
    void shouldListenOnlyAfterCommit() throws Exception {
        TransactionalEventListener listener = UserPurgeSessionCleanup.class
                .getMethod("onUserDataPurged", UserDataPurgedEvent.class)
                .getAnnotation(TransactionalEventListener.class);

        assertThat(listener).isNotNull();
        assertThat(listener.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
    }
}
