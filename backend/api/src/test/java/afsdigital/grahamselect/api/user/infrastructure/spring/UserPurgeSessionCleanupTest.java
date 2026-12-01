package afsdigital.grahamselect.api.user.infrastructure.spring;

import afsdigital.grahamselect.api.ai.application.AiDiagnosticService;
import afsdigital.grahamselect.api.portfolio.infrastructure.sse.SseNotificationAdapter;
import afsdigital.grahamselect.api.user.domain.events.UserDataPurgedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class UserPurgeSessionCleanupTest {

    @Test
    void shouldCancelAiRequestsAndCloseEmittersForBothIdentifiers() {
        AiDiagnosticService ai = mock(AiDiagnosticService.class);
        SseNotificationAdapter sse = mock(SseNotificationAdapter.class);
        UserPurgeSessionCleanup cleanup = new UserPurgeSessionCleanup(ai, sse);

        cleanup.onUserDataPurged(new UserDataPurgedEvent(7L, Set.of("7", "google-sub-7")));

        verify(ai).cancelPendingRequestsForUser(7L);
        verify(sse).closeEmittersForUser("7");
        verify(sse).closeEmittersForUser("google-sub-7");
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
