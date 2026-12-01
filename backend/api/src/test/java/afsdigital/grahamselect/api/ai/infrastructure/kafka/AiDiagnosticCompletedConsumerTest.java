package afsdigital.grahamselect.api.ai.infrastructure.kafka;

import afsdigital.grahamselect.api.ai.application.AiDiagnosticService;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticCompletedEvent;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticBlocks;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticResult;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticSource;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import afsdigital.grahamselect.common.user.application.repository.PurgedSubjectPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.annotation.KafkaListener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

class AiDiagnosticCompletedConsumerTest {

    private AiDiagnosticService service;
    private PurgedSubjectPort purgedSubjectPort;
    private ObjectMapper objectMapper;
    private AiDiagnosticCompletedConsumer consumer;

    @BeforeEach
    void setUp() {
        service = mock(AiDiagnosticService.class);
        purgedSubjectPort = mock(PurgedSubjectPort.class);
        objectMapper = JsonMapper.builder()
                .findAndAddModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
        consumer = new AiDiagnosticCompletedConsumer(service, objectMapper, purgedSubjectPort);
    }

    @Test
    void shouldParseJsonStringPayloadAndCompletePendingRequest() throws Exception {
        AiDiagnosticCompletedEvent event = new AiDiagnosticCompletedEvent(
                "req-1",
                10L,
                AiDiagnosticResult.fromLlm(new AiDiagnosticBlocks("a", "b", "c", "d"), "gemini-2.5-flash")
        );
        String json = objectMapper.writeValueAsString(event);

        consumer.consume(new ConsumerRecord<>(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC, 0, 0L, "10", json));

        ArgumentCaptor<AiDiagnosticCompletedEvent> captor = ArgumentCaptor.forClass(AiDiagnosticCompletedEvent.class);
        verify(service).completePendingRequest(captor.capture());
        assertThat(captor.getValue().requestId()).isEqualTo("req-1");
        assertThat(captor.getValue().result().source()).isEqualTo(AiDiagnosticSource.LLM);
        assertThat(captor.getValue().result().blocks().racionalDoPlanoDeAporte()).isEqualTo("d");
    }

    @Test
    void shouldIgnoreNullAndMalformedPayloads() {
        consumer.consume(new ConsumerRecord<>(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC, 0, 0L, "10", null));
        consumer.consume(new ConsumerRecord<>(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC, 0, 1L, "10", "{not-json"));

        verify(service, never()).completePendingRequest(any());
    }

    @Test
    void shouldUseBroadcastConsumerGroupPerPod() throws Exception {
        KafkaListener listener = AiDiagnosticCompletedConsumer.class
                .getMethod("consume", ConsumerRecord.class)
                .getAnnotation(KafkaListener.class);

        assertThat(listener.topics()).containsExactly(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC);
        assertThat(listener.groupId()).isEqualTo("${spring.kafka.consumer.group-id}-${random.uuid}");
    }

    @Test
    void shouldDiscardReplyForPurgedUser() throws Exception {
        AiDiagnosticCompletedEvent event = new AiDiagnosticCompletedEvent(
                "req-purged",
                10L,
                AiDiagnosticResult.fromLlm(new AiDiagnosticBlocks("a", "b", "c", "d"), "gemini-2.5-flash")
        );
        when(purgedSubjectPort.isUserPurged("10")).thenReturn(true);

        consumer.consume(new ConsumerRecord<>(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC, 0, 0L, "10",
                objectMapper.writeValueAsString(event)));

        verify(service, never()).completePendingRequest(any());
    }
}
