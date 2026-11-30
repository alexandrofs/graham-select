package afsdigital.grahamselect.valuation.infrastructure.kafka;

import afsdigital.grahamselect.common.ai.application.port.AiPortfolioAnalyzerPort;
import afsdigital.grahamselect.common.ai.application.service.DeterministicPortfolioFallbackGenerator;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticCompletedEvent;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticRequestedEvent;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticResult;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * Kerno AI worker: consumes LGPD-sanitized snapshots from {@code ai-diagnostic-requested},
 * executes {@link AiPortfolioAnalyzerPort} (Vertex AI Gemini ZDR with post-generation validation
 * and deterministic fallback) and replies on {@code ai-diagnostic-completed}.
 * Requests older than the 15s synchronous budget are skipped without calling the LLM (FinOps).
 */
@Slf4j
@Component
public class AiDiagnosticRequestedConsumer {

    static final Duration STALE_REQUEST_THRESHOLD = Duration.ofSeconds(15);

    private final AiPortfolioAnalyzerPort aiPortfolioAnalyzerPort;
    private final DeterministicPortfolioFallbackGenerator fallbackGenerator;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Autowired
    public AiDiagnosticRequestedConsumer(
            AiPortfolioAnalyzerPort aiPortfolioAnalyzerPort,
            DeterministicPortfolioFallbackGenerator fallbackGenerator,
            KafkaTemplate<String, Object> kafkaTemplate,
            ObjectMapper objectMapper
    ) {
        this(aiPortfolioAnalyzerPort, fallbackGenerator, kafkaTemplate, objectMapper, Clock.systemUTC());
    }

    AiDiagnosticRequestedConsumer(
            AiPortfolioAnalyzerPort aiPortfolioAnalyzerPort,
            DeterministicPortfolioFallbackGenerator fallbackGenerator,
            KafkaTemplate<String, Object> kafkaTemplate,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.aiPortfolioAnalyzerPort = aiPortfolioAnalyzerPort;
        this.fallbackGenerator = fallbackGenerator;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @KafkaListener(topics = TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC, groupId = "${spring.kafka.consumer.group-id}")
    public void consume(ConsumerRecord<String, Object> record) {
        AiDiagnosticRequestedEvent event = toEvent(record != null ? record.value() : null);
        if (event == null) {
            return;
        }
        if (event.requestId() == null || event.requestId().isBlank() || event.userId() == null
                || event.sanitizedSnapshot() == null) {
            log.error("Discarding invalid {} event: missing requestId/userId/snapshot",
                    TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC);
            return;
        }

        log.info("Consumed {} requestId={} userId={} positions={}",
                TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC,
                event.requestId(),
                event.userId(),
                event.sanitizedSnapshot().positions().size());

        if (isStale(event)) {
            log.warn("Skipping stale Kerno AI request requestId={} userId={} timestamp={} (no LLM call)",
                    event.requestId(), event.userId(), event.timestamp());
            return;
        }

        AiDiagnosticResult result;
        try {
            result = aiPortfolioAnalyzerPort.analyze(event.sanitizedSnapshot());
        } catch (Exception ex) {
            log.error("Kerno AI analyzer failed requestId={} userId={}; replying with deterministic fallback",
                    event.requestId(), event.userId(), ex);
            result = fallbackGenerator.generate(event.sanitizedSnapshot(), "ANALYZER_ERROR");
        }
        if (result == null) {
            log.warn("Kerno AI analyzer returned null requestId={} userId={}; replying with deterministic fallback",
                    event.requestId(), event.userId());
            result = fallbackGenerator.generate(event.sanitizedSnapshot(), "ANALYZER_NULL_RESULT");
        }

        AiDiagnosticCompletedEvent completed = new AiDiagnosticCompletedEvent(event.requestId(), event.userId(), result);
        AiDiagnosticResult publishedResult = result;
        try {
            kafkaTemplate.send(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC, String.valueOf(event.userId()), completed)
                    .whenComplete((sendResult, sendError) -> {
                        if (sendError != null) {
                            log.error("Failed to publish {} requestId={} userId={}",
                                    TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC, event.requestId(), event.userId(),
                                    sendError);
                        } else {
                            log.info("Published {} requestId={} userId={} source={}",
                                    TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC, event.requestId(), event.userId(),
                                    publishedResult.source());
                        }
                    });
        } catch (Exception ex) {
            log.error("Failed to publish {} requestId={} userId={}",
                    TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC, event.requestId(), event.userId(), ex);
        }
    }

    private boolean isStale(AiDiagnosticRequestedEvent event) {
        if (event.timestamp() == null) {
            return false;
        }
        OffsetDateTime deadline = event.timestamp().plus(STALE_REQUEST_THRESHOLD);
        return OffsetDateTime.now(clock).isAfter(deadline);
    }

    AiDiagnosticRequestedEvent toEvent(Object value) {
        if (value == null) {
            log.warn("Received null payload on {}", TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC);
            return null;
        }
        try {
            if (value instanceof AiDiagnosticRequestedEvent event) {
                return event;
            }
            if (value instanceof String json) {
                return objectMapper.readValue(json, AiDiagnosticRequestedEvent.class);
            }
            if (value instanceof byte[] bytes) {
                return objectMapper.readValue(bytes, AiDiagnosticRequestedEvent.class);
            }
            return objectMapper.convertValue(value, AiDiagnosticRequestedEvent.class);
        } catch (Exception ex) {
            log.error("Failed to deserialize {} payload type={}",
                    TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC, value.getClass().getName(), ex);
            return null;
        }
    }
}
