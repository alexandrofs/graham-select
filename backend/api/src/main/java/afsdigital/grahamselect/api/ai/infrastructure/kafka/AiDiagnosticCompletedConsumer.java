package afsdigital.grahamselect.api.ai.infrastructure.kafka;

import afsdigital.grahamselect.api.ai.application.AiDiagnosticService;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticCompletedEvent;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import afsdigital.grahamselect.common.user.application.repository.PurgedSubjectPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Broadcast listener for {@code ai-diagnostic-completed}. Every {@code api} pod joins its own
 * consumer group ({@code ${spring.kafka.consumer.group-id}-${random.uuid}}) so the pod that holds
 * the pending {@code CompletableFuture} for a {@code requestId} always receives the reply.
 * Replies for requests owned by other pods are silently ignored.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiDiagnosticCompletedConsumer {

    private final AiDiagnosticService aiDiagnosticService;
    private final ObjectMapper objectMapper;
    private final PurgedSubjectPort purgedSubjectPort;

    @KafkaListener(
            topics = TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC,
            groupId = "${spring.kafka.consumer.group-id}-${random.uuid}",
            properties = {"auto.offset.reset=latest"}
    )
    public void consume(ConsumerRecord<String, Object> record) {
        AiDiagnosticCompletedEvent event = toEvent(record != null ? record.value() : null);
        if (event == null) {
            return;
        }
        log.info("Consumed {} requestId={} userId={} source={}",
                TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC,
                event.requestId(),
                event.userId(),
                event.result() != null ? event.result().source() : null);
        if (event.userId() != null && purgedSubjectPort.isUserPurged(String.valueOf(event.userId()))) {
            log.info("Kerno AI reply discarded: user purged (LGPD) requestId={}", event.requestId());
            return;
        }
        boolean completed = aiDiagnosticService.completePendingRequest(event);
        if (!completed) {
            log.debug("No local pending Kerno AI request for requestId={} (owned by another pod or expired)",
                    event.requestId());
        }
    }

    AiDiagnosticCompletedEvent toEvent(Object value) {
        if (value == null) {
            log.warn("Received null payload on {}", TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC);
            return null;
        }
        try {
            if (value instanceof AiDiagnosticCompletedEvent event) {
                return event;
            }
            if (value instanceof String json) {
                return objectMapper.readValue(json, AiDiagnosticCompletedEvent.class);
            }
            if (value instanceof byte[] bytes) {
                return objectMapper.readValue(bytes, AiDiagnosticCompletedEvent.class);
            }
            return objectMapper.convertValue(value, AiDiagnosticCompletedEvent.class);
        } catch (Exception ex) {
            log.error("Failed to deserialize {} payload type={}",
                    TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC, value.getClass().getName(), ex);
            return null;
        }
    }
}
