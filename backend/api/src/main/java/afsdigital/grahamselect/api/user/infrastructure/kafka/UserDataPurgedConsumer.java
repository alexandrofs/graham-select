package afsdigital.grahamselect.api.user.infrastructure.kafka;

import afsdigital.grahamselect.api.user.infrastructure.spring.UserPurgeSessionCleanup;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import afsdigital.grahamselect.common.user.domain.events.UserDataPurgedMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Listener broadcast de {@code user-data-purged}: cada pod {@code api} entra em um consumer group próprio
 * ({@code ${spring.kafka.consumer.group-id}-${random.uuid}}) e encerra localmente as sessões do usuário expurgado.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserDataPurgedConsumer {

    private final UserPurgeSessionCleanup sessionCleanup;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = TopicConstants.USER_DATA_PURGED_TOPIC,
            groupId = "${spring.kafka.consumer.group-id}-${random.uuid}",
            properties = {"auto.offset.reset=latest"}
    )
    public void consume(ConsumerRecord<String, Object> record) {
        UserDataPurgedMessage message = toMessage(record != null ? record.value() : null);
        if (message == null || message.userId() == null
                || message.userIdentifiers() == null || message.userIdentifiers().isEmpty()) {
            log.warn("Descartado payload inválido em {}", TopicConstants.USER_DATA_PURGED_TOPIC);
            return;
        }
        log.info("Consumed {} userId={}", TopicConstants.USER_DATA_PURGED_TOPIC, message.userId());
        sessionCleanup.cleanupLocalSessions(message.userId(), message.userIdentifiers());
    }

    UserDataPurgedMessage toMessage(Object value) {
        if (value == null) {
            return null;
        }
        try {
            if (value instanceof UserDataPurgedMessage message) {
                return message;
            }
            if (value instanceof String json) {
                return objectMapper.readValue(json, UserDataPurgedMessage.class);
            }
            if (value instanceof byte[] bytes) {
                return objectMapper.readValue(bytes, UserDataPurgedMessage.class);
            }
            return objectMapper.convertValue(value, UserDataPurgedMessage.class);
        } catch (Exception ex) {
            log.error("Falha ao desserializar payload de {} type={}",
                    TopicConstants.USER_DATA_PURGED_TOPIC, value.getClass().getName(), ex);
            return null;
        }
    }
}
