package afsdigital.grahamselect.api.user.infrastructure.kafka;

import afsdigital.grahamselect.api.user.infrastructure.spring.UserPurgeSessionCleanup;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import afsdigital.grahamselect.common.user.domain.events.UserDataPurgedMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import org.springframework.kafka.annotation.KafkaListener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class UserDataPurgedConsumerTest {

    private final UserPurgeSessionCleanup cleanup = mock(UserPurgeSessionCleanup.class);
    private final UserDataPurgedConsumer consumer = new UserDataPurgedConsumer(cleanup, new ObjectMapper());

    private ConsumerRecord<String, Object> record(Object value) {
        return new ConsumerRecord<>(TopicConstants.USER_DATA_PURGED_TOPIC, 0, 0L, "7", value);
    }

    @Test
    void shouldCleanupLocalSessionsForTypedMessage() {
        consumer.consume(record(new UserDataPurgedMessage(7L, Set.of("7", "sub-7"))));

        verify(cleanup).cleanupLocalSessions(7L, Set.of("7", "sub-7"));
    }

    @Test
    void shouldCleanupLocalSessionsForJsonPayload() {
        consumer.consume(record("{\"userId\":7,\"userIdentifiers\":[\"7\",\"sub-7\"]}"));

        verify(cleanup).cleanupLocalSessions(7L, Set.of("7", "sub-7"));
    }

    @Test
    void shouldCleanupLocalSessionsForMapPayload() {
        consumer.consume(record(Map.of("userId", 7, "userIdentifiers", java.util.List.of("7"))));

        verify(cleanup).cleanupLocalSessions(7L, Set.of("7"));
    }

    @Test
    void shouldDiscardNullRecordOrValue() {
        consumer.consume(null);
        consumer.consume(record(null));

        verify(cleanup, never()).cleanupLocalSessions(any(), any());
    }

    @Test
    void shouldDiscardMessageWithoutUserOrIdentifiers() {
        consumer.consume(record(new UserDataPurgedMessage(null, Set.of("7"))));
        consumer.consume(record(new UserDataPurgedMessage(7L, Set.of())));
        consumer.consume(record(new UserDataPurgedMessage(7L, null)));

        verify(cleanup, never()).cleanupLocalSessions(any(), any());
    }

    @Test
    void shouldDiscardMalformedPayloadWithoutThrowing() {
        consumer.consume(record("{not-json"));

        verify(cleanup, never()).cleanupLocalSessions(any(), any());
    }

    @Test
    void shouldUseBroadcastConsumerGroupPerPod() throws Exception {
        KafkaListener listener = UserDataPurgedConsumer.class
                .getMethod("consume", ConsumerRecord.class)
                .getAnnotation(KafkaListener.class);

        assertThat(listener.topics()).containsExactly(TopicConstants.USER_DATA_PURGED_TOPIC);
        assertThat(listener.groupId()).isEqualTo("${spring.kafka.consumer.group-id}-${random.uuid}");
        assertThat(listener.properties()).contains("auto.offset.reset=latest");
    }
}
