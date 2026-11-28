package afsdigital.grahamselect.api.upload.infrastructure.messaging;

import afsdigital.grahamselect.common.portfolio.application.usecase.SaveTradeUseCase;
import afsdigital.grahamselect.common.portfolio.application.usecase.SendPortfolioUpdateNotificationUseCase;
import afsdigital.grahamselect.common.portfolio.domain.entities.Trade;
import afsdigital.grahamselect.common.upload.application.repository.B3ImportStatusPort;
import afsdigital.grahamselect.common.upload.domain.events.TradeExtractedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KafkaTradeExtractedConsumerTest {

    @Mock
    private SaveTradeUseCase saveTradeUseCase;

    @Mock
    private B3ImportStatusPort importStatusPort;

    @Mock
    private SendPortfolioUpdateNotificationUseCase sendPortfolioUpdateNotificationUseCase;

    private ObjectMapper objectMapper;
    private KafkaTradeExtractedConsumer consumer;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        consumer = new KafkaTradeExtractedConsumer(
                objectMapper,
                saveTradeUseCase,
                importStatusPort,
                sendPortfolioUpdateNotificationUseCase
        );
    }

    @Test
    void shouldDefaultBrokerToB3WhenNullOrBlank() throws Exception {
        TradeExtractedEvent event = TradeExtractedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .version("v1")
                .timestamp(OffsetDateTime.now(ZoneOffset.UTC))
                .userId("user-1")
                .correlationId("corr-1")
                .ticker("VALE3")
                .tradeDate(LocalDate.of(2026, 6, 10))
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("60.00"))
                .broker(null)
                .side("   ")
                .build();

        when(saveTradeUseCase.execute(any(Trade.class))).thenAnswer(inv -> inv.getArgument(0));

        consumer.consume(objectMapper.writeValueAsString(event));

        ArgumentCaptor<Trade> captor = ArgumentCaptor.forClass(Trade.class);
        verify(saveTradeUseCase).execute(captor.capture());
        assertThat(captor.getValue().getBroker()).isEqualTo("B3");
        assertThat(captor.getValue().getSide()).isEqualTo("COMPRA");
    }

    @Test
    void shouldTrimBrokerAndSideWhenPresent() throws Exception {
        TradeExtractedEvent event = TradeExtractedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .version("v1")
                .timestamp(OffsetDateTime.now(ZoneOffset.UTC))
                .userId("user-1")
                .correlationId("corr-1")
                .ticker("PETR4")
                .tradeDate(LocalDate.of(2026, 6, 10))
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("35.00"))
                .broker("  XP Investimentos  ")
                .side(" VENDA ")
                .build();

        when(saveTradeUseCase.execute(any(Trade.class))).thenAnswer(inv -> inv.getArgument(0));

        consumer.consume(objectMapper.writeValueAsString(event));

        ArgumentCaptor<Trade> captor = ArgumentCaptor.forClass(Trade.class);
        verify(saveTradeUseCase).execute(captor.capture());
        assertThat(captor.getValue().getBroker()).isEqualTo("XP Investimentos");
        assertThat(captor.getValue().getSide()).isEqualTo("VENDA");
    }
}
