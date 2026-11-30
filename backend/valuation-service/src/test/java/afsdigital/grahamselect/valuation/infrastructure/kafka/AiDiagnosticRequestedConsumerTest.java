package afsdigital.grahamselect.valuation.infrastructure.kafka;

import afsdigital.grahamselect.common.ai.application.port.AiPortfolioAnalyzerPort;
import afsdigital.grahamselect.common.ai.application.service.DeterministicPortfolioFallbackGenerator;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticCompletedEvent;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticRequestedEvent;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticBlocks;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticResult;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticSource;
import afsdigital.grahamselect.common.ai.domain.model.MacroClassAllocationSnapshot;
import afsdigital.grahamselect.common.ai.domain.model.SanitizedAssetPosition;
import afsdigital.grahamselect.common.ai.domain.model.SanitizedPortfolioSnapshot;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoSubClass;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiDiagnosticRequestedConsumerTest {

    private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");

    private AiPortfolioAnalyzerPort analyzer;
    private KafkaTemplate<String, Object> kafkaTemplate;
    private ObjectMapper objectMapper;
    private AiDiagnosticRequestedConsumer consumer;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        analyzer = mock(AiPortfolioAnalyzerPort.class);
        kafkaTemplate = mock(KafkaTemplate.class);
        when(kafkaTemplate.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        objectMapper = JsonMapper.builder()
                .findAndAddModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
        consumer = new AiDiagnosticRequestedConsumer(
                analyzer,
                new DeterministicPortfolioFallbackGenerator(),
                kafkaTemplate,
                objectMapper,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void shouldAnalyzeSanitizedSnapshotAndPublishCompletedEvent() {
        AiDiagnosticRequestedEvent event = requestEvent(NOW.atOffset(ZoneOffset.UTC).minusSeconds(1));
        when(analyzer.analyze(event.sanitizedSnapshot()))
                .thenReturn(AiDiagnosticResult.fromLlm(new AiDiagnosticBlocks("a", "b", "c", "d"), "gemini-2.5-flash"));

        consumer.consume(record(event));

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(eq(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC), eq("10"), payload.capture());
        AiDiagnosticCompletedEvent completed = (AiDiagnosticCompletedEvent) payload.getValue();
        assertThat(completed.requestId()).isEqualTo("req-1");
        assertThat(completed.userId()).isEqualTo(10L);
        assertThat(completed.result().source()).isEqualTo(AiDiagnosticSource.LLM);
    }

    @Test
    void shouldReplyWithDeterministicFallbackWhenAnalyzerThrows() {
        AiDiagnosticRequestedEvent event = requestEvent(NOW.atOffset(ZoneOffset.UTC));
        when(analyzer.analyze(any())).thenThrow(new IllegalStateException("boom"));

        consumer.consume(record(event));

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(eq(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC), eq("10"), payload.capture());
        AiDiagnosticCompletedEvent completed = (AiDiagnosticCompletedEvent) payload.getValue();
        assertThat(completed.result().source()).isEqualTo(AiDiagnosticSource.DETERMINISTIC_FALLBACK);
        assertThat(completed.result().fallbackReason()).isEqualTo("ANALYZER_ERROR");
    }

    @Test
    void shouldReplyWithDeterministicFallbackWhenAnalyzerReturnsNull() {
        AiDiagnosticRequestedEvent event = requestEvent(NOW.atOffset(ZoneOffset.UTC));
        when(analyzer.analyze(any())).thenReturn(null);

        consumer.consume(record(event));

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(eq(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC), eq("10"), payload.capture());
        AiDiagnosticCompletedEvent completed = (AiDiagnosticCompletedEvent) payload.getValue();
        assertThat(completed.result().source()).isEqualTo(AiDiagnosticSource.DETERMINISTIC_FALLBACK);
        assertThat(completed.result().fallbackReason()).isEqualTo("ANALYZER_NULL_RESULT");
    }

    @Test
    void shouldNotThrowWhenAsyncPublishFails() {
        AiDiagnosticRequestedEvent event = requestEvent(NOW.atOffset(ZoneOffset.UTC));
        when(analyzer.analyze(any()))
                .thenReturn(AiDiagnosticResult.fromLlm(new AiDiagnosticBlocks("a", "b", "c", "d"), "gemini-2.5-flash"));
        when(kafkaTemplate.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        consumer.consume(record(event));

        verify(kafkaTemplate).send(eq(TopicConstants.AI_DIAGNOSTIC_COMPLETED_TOPIC), eq("10"), any());
    }

    @Test
    void shouldSkipStaleRequestsWithoutCallingLlm() {
        AiDiagnosticRequestedEvent stale = requestEvent(NOW.atOffset(ZoneOffset.UTC).minusSeconds(30));

        consumer.consume(record(stale));

        verify(analyzer, never()).analyze(any());
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any());
    }

    @Test
    void shouldParseJsonStringPayload() throws Exception {
        AiDiagnosticRequestedEvent event = requestEvent(NOW.atOffset(ZoneOffset.UTC));
        when(analyzer.analyze(any()))
                .thenReturn(AiDiagnosticResult.fromLlm(new AiDiagnosticBlocks("a", "b", "c", "d"), "gemini-2.5-flash"));
        String json = objectMapper.writeValueAsString(event);

        consumer.consume(new ConsumerRecord<>(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC, 0, 0L, "10", json));

        ArgumentCaptor<SanitizedPortfolioSnapshot> snapshot = ArgumentCaptor.forClass(SanitizedPortfolioSnapshot.class);
        verify(analyzer).analyze(snapshot.capture());
        assertThat(snapshot.getValue().positions()).hasSize(1);
        assertThat(snapshot.getValue().positions().get(0).canonicalTicker()).isEqualTo("BBAS3");
    }

    @Test
    void shouldDiscardInvalidOrNullEvents() {
        consumer.consume(new ConsumerRecord<>(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC, 0, 0L, "10", null));
        consumer.consume(record(new AiDiagnosticRequestedEvent(null, 10L, snapshot(), NOW.atOffset(ZoneOffset.UTC))));
        consumer.consume(record(new AiDiagnosticRequestedEvent("req-2", null, snapshot(), NOW.atOffset(ZoneOffset.UTC))));

        verify(analyzer, never()).analyze(any());
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any());
    }

    private static ConsumerRecord<String, Object> record(AiDiagnosticRequestedEvent event) {
        return new ConsumerRecord<>(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC, 0, 0L, "10", event);
    }

    private static AiDiagnosticRequestedEvent requestEvent(OffsetDateTime timestamp) {
        return new AiDiagnosticRequestedEvent("req-1", 10L, snapshot(), timestamp);
    }

    private static SanitizedPortfolioSnapshot snapshot() {
        return new SanitizedPortfolioSnapshot(
                List.of(new SanitizedAssetPosition(
                        "BBAS3", MacroClass.ACOES_BR, CerradoSubClass.OUTROS_MANUAL,
                        new BigDecimal("100.00"), 9, false, null, null, null, null
                )),
                List.of(new MacroClassAllocationSnapshot(
                        MacroClass.ACOES_BR, new BigDecimal("100.00"), new BigDecimal("40.00"), new BigDecimal("60.00")
                )),
                new BigDecimal("1.0000")
        );
    }
}
