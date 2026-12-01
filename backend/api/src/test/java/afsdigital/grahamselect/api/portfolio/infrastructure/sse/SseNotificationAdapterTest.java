package afsdigital.grahamselect.api.portfolio.infrastructure.sse;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SseNotificationAdapterTest {

    @Test
    void shouldCompleteAndDropEmittersOfPurgedUser() {
        SseNotificationAdapter adapter = new SseNotificationAdapter();
        SseEmitter emitter = adapter.createEmitter("Purged-Sub");
        adapter.createEmitter("other-sub");
        Map<String, ?> registry = (Map<String, ?>) ReflectionTestUtils.getField(adapter, "userEmitters");
        assertThat(registry).containsKeys("purged-sub", "other-sub");

        adapter.closeEmittersForUser("purged-sub");

        assertThat(registry).doesNotContainKey("purged-sub").containsKey("other-sub");
        assertThat(emitter).isNotNull();
        // envio posterior é no-op
        adapter.sendPortfolioUpdate("purged-sub");
    }

    @Test
    void shouldIgnoreBlankOrUnknownUserOnClose() {
        SseNotificationAdapter adapter = new SseNotificationAdapter();

        adapter.closeEmittersForUser(null);
        adapter.closeEmittersForUser("  ");
        adapter.closeEmittersForUser("unknown");
    }
}
