package afsdigital.grahamselect.valuation.application.usecase;

import afsdigital.grahamselect.common.cerrado.application.repository.CerradoAssetGradePort;
import afsdigital.grahamselect.common.domain.entities.Company;
import afsdigital.grahamselect.common.domain.entities.FinancialDataEvent;
import afsdigital.grahamselect.common.domain.entities.StockPrice;
import afsdigital.grahamselect.common.domain.repository.CompanyRepository;
import afsdigital.grahamselect.common.domain.repository.StockPricePort;
import afsdigital.grahamselect.valuation.application.dto.MarketDataResult;
import afsdigital.grahamselect.valuation.application.repository.CustodyTickerPort;
import afsdigital.grahamselect.valuation.application.repository.MarketDataEventPublisherPort;
import afsdigital.grahamselect.valuation.application.repository.MarketDataPort;
import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;
import afsdigital.grahamselect.valuation.domain.service.MarketDataCircuitBreakerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SyncMarketDataUseCaseTest {

    @Mock
    private MarketDataPort marketDataPort;

    @Mock
    private CustodyTickerPort custodyTickerPort;

    @Mock
    private MarketDataEventPublisherPort marketDataEventPublisherPort;

    @Mock
    private StockPricePort stockPricePort;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private MarketTickerQuarantinePort marketTickerQuarantinePort;

    @Mock
    private CerradoAssetGradePort cerradoAssetGradePort;

    private MarketDataCircuitBreakerService circuitBreakerService;
    private SyncMarketDataUseCase syncMarketDataUseCase;

    @BeforeEach
    void setUp() {
        circuitBreakerService = new MarketDataCircuitBreakerService();
        syncMarketDataUseCase = new SyncMarketDataUseCase(
                marketDataPort,
                custodyTickerPort,
                marketDataEventPublisherPort,
                stockPricePort,
                companyRepository,
                marketTickerQuarantinePort,
                circuitBreakerService,
                cerradoAssetGradePort
        );
    }

    @Test
    public void shouldSyncAllTickersSuccessfully() {
        // Arrange
        List<String> tickers = List.of("PETR4", "VALE3");
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(tickers);

        List<MarketDataResult> results = List.of(
                new MarketDataResult("PETR4", BigDecimal.valueOf(35.50), 8.5, 5.2, 1.2, 6.8, 29.5),
                new MarketDataResult("VALE3", BigDecimal.valueOf(70.20), 6.2, 4.8, 1.5, 14.6, 46.8)
        );
        when(marketDataPort.fetchMarketData(tickers)).thenReturn(results);

        // Act
        syncMarketDataUseCase.execute();

        // Assert
        ArgumentCaptor<FinancialDataEvent> captor = ArgumentCaptor.forClass(FinancialDataEvent.class);
        verify(marketDataEventPublisherPort, times(2)).publish(captor.capture());

        List<FinancialDataEvent> publishedEvents = captor.getAllValues();
        assertEquals(2, publishedEvents.size());

        FinancialDataEvent event1 = publishedEvents.stream()
                .filter(e -> e.getTicker().equals("PETR4"))
                .findFirst().orElse(null);
        assertEquals(35.50, event1.getPrice());
        assertEquals(8.5, event1.getDividendYield());
        assertEquals(5.2, event1.getPriceEarnings());
        assertEquals(1.2, event1.getPriceToBook());

        FinancialDataEvent event2 = publishedEvents.stream()
                .filter(e -> e.getTicker().equals("VALE3"))
                .findFirst().orElse(null);
        assertEquals(70.20, event2.getPrice());
        assertEquals(6.2, event2.getDividendYield());
        assertEquals(4.8, event2.getPriceEarnings());
        assertEquals(1.5, event2.getPriceToBook());
    }

    @Test
    public void shouldContinueProcessingWhenOneTickerFails() {
        // Arrange
        List<String> tickers = List.of("PETR4", "VALE3");
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(tickers);

        List<MarketDataResult> results = List.of(
                new MarketDataResult("PETR4", BigDecimal.valueOf(35.50), 8.5, 5.2, 1.2, 6.8, 29.5)
        );
        when(marketDataPort.fetchMarketData(tickers)).thenReturn(results);

        // Act
        syncMarketDataUseCase.execute();

        // Assert
        ArgumentCaptor<FinancialDataEvent> captor = ArgumentCaptor.forClass(FinancialDataEvent.class);
        verify(marketDataEventPublisherPort, times(1)).publish(captor.capture());

        List<FinancialDataEvent> publishedEvents = captor.getAllValues();
        assertEquals(1, publishedEvents.size());
        assertEquals("PETR4", publishedEvents.get(0).getTicker());
    }

    @Test
    public void shouldSkipTickerWhenPriceIsNull() {
        // Arrange
        List<String> tickers = List.of("PETR4");
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(tickers);

        List<MarketDataResult> results = List.of(
                new MarketDataResult("PETR4", null, 8.5, 5.2, 1.2, 6.8, 29.5)
        );
        when(marketDataPort.fetchMarketData(tickers)).thenReturn(results);

        // Act
        syncMarketDataUseCase.execute();

        // Assert
        verify(marketDataEventPublisherPort, never()).publish(any());
    }

    @Test
    public void shouldHandleEmptyTickersListGracefully() {
        // Arrange
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(List.of());

        // Act
        syncMarketDataUseCase.execute();

        // Assert
        verify(marketDataPort, never()).fetchMarketData(any());
        verify(marketDataEventPublisherPort, never()).publish(any());
    }

    @Test
    @DisplayName("Should trigger circuit breaker, put ticker in quarantine, update Cerrado, and suppress Kafka publication when variation > 40%")
    void shouldTriggerCircuitBreakerAndQuarantineWhenVariationOver40Percent() {
        // Arrange: PETR4 previous price 40.00, new quote 20.00 (50% drop)
        List<String> tickers = List.of("PETR4");
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(tickers);
        when(marketTickerQuarantinePort.isQuarantined("PETR4")).thenReturn(false);

        List<MarketDataResult> results = List.of(
                new MarketDataResult("PETR4", new BigDecimal("20.00"), 8.5, 5.2, 1.2, 6.8, 29.5)
        );
        when(marketDataPort.fetchMarketData(tickers)).thenReturn(results);

        Company company = Company.builder()
                .id("comp-petr")
                .ticker("PETR4")
                .assetClass("ACOES_BR")
                .build();
        when(companyRepository.findByTicker("PETR4")).thenReturn(company);

        StockPrice stockPrice = StockPrice.builder()
                .companyId("comp-petr")
                .price(new BigDecimal("40.00"))
                .date(LocalDate.now().minusDays(1))
                .build();
        when(stockPricePort.findLatestByCompanyId("comp-petr")).thenReturn(Optional.of(stockPrice));
        when(marketTickerQuarantinePort.findByTicker("PETR4")).thenReturn(Optional.empty());

        // Act
        syncMarketDataUseCase.execute();

        // Assert: Event NOT published to Kafka
        verify(marketDataEventPublisherPort, never()).publish(any());

        // Quarantine persisted
        ArgumentCaptor<MarketTickerQuarantine> quarantineCaptor = ArgumentCaptor.forClass(MarketTickerQuarantine.class);
        verify(marketTickerQuarantinePort).save(quarantineCaptor.capture());
        MarketTickerQuarantine saved = quarantineCaptor.getValue();
        assertThat(saved.getTicker()).isEqualTo("PETR4");
        assertThat(saved.getStatus()).isEqualTo(MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO);
        assertThat(saved.getFrozenPrice()).isEqualByComparingTo("40.00");
        assertThat(saved.getAnomalousPrice()).isEqualByComparingTo("20.00");
        assertThat(saved.getVariationPercent()).isEqualByComparingTo("50.00");

        // Cerrado updated
        verify(cerradoAssetGradePort).updateCorporateQuarantineByTicker("PETR4", true);
    }

    @Test
    @DisplayName("Should accept a quote confirmed by manual override even if the stored price is still the frozen one")
    void shouldNotRequarantineWhenQuoteMatchesOverriddenPrice() {
        List<String> tickers = List.of("PETR4");
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(tickers);
        when(marketTickerQuarantinePort.isQuarantined("PETR4")).thenReturn(false);
        when(marketDataPort.fetchMarketData(tickers)).thenReturn(List.of(
                new MarketDataResult("PETR4", new BigDecimal("20.00"), 8.5, 5.2, 1.2, 6.8, 29.5)));
        when(companyRepository.findByTicker("PETR4")).thenReturn(
                Company.builder().id("comp-petr").ticker("PETR4").assetClass("ACOES_BR").build());
        // Cotação persistida ainda é a congelada (o evento do override ainda não foi consumido)
        when(stockPricePort.findLatestByCompanyId("comp-petr")).thenReturn(Optional.of(
                StockPrice.builder().companyId("comp-petr").price(new BigDecimal("40.00"))
                        .date(LocalDate.now().minusDays(1)).build()));
        when(marketTickerQuarantinePort.findByTicker("PETR4")).thenReturn(Optional.of(
                MarketTickerQuarantine.builder().id(1L).ticker("PETR4")
                        .status(MarketQuarantineStatus.OVERRIDDEN)
                        .frozenPrice(new BigDecimal("40.00")).anomalousPrice(new BigDecimal("20.0000")).build()));

        syncMarketDataUseCase.execute();

        verify(marketTickerQuarantinePort, never()).save(any());
        verify(cerradoAssetGradePort, never()).updateCorporateQuarantineByTicker(any(), eq(true));
        verify(marketDataEventPublisherPort, times(1)).publish(any());
    }

    @Test
    @DisplayName("Should still quarantine after an override when the new quote differs from the overridden price by more than 40%")
    void shouldRequarantineWhenNewAnomalyDiffersFromOverriddenPrice() {
        List<String> tickers = List.of("PETR4");
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(tickers);
        when(marketTickerQuarantinePort.isQuarantined("PETR4")).thenReturn(false);
        when(marketDataPort.fetchMarketData(tickers)).thenReturn(List.of(
                new MarketDataResult("PETR4", new BigDecimal("50.00"), 8.5, 5.2, 1.2, 6.8, 29.5)));
        when(companyRepository.findByTicker("PETR4")).thenReturn(
                Company.builder().id("comp-petr").ticker("PETR4").assetClass("ACOES_BR").build());
        when(stockPricePort.findLatestByCompanyId("comp-petr")).thenReturn(Optional.of(
                StockPrice.builder().companyId("comp-petr").price(new BigDecimal("20.00"))
                        .date(LocalDate.now().minusDays(1)).build()));
        when(marketTickerQuarantinePort.findByTicker("PETR4")).thenReturn(Optional.of(
                MarketTickerQuarantine.builder().id(1L).ticker("PETR4")
                        .status(MarketQuarantineStatus.OVERRIDDEN)
                        .frozenPrice(new BigDecimal("40.00")).anomalousPrice(new BigDecimal("20.00")).build()));

        syncMarketDataUseCase.execute();

        verify(marketTickerQuarantinePort).save(any());
        verify(marketDataEventPublisherPort, never()).publish(any());
    }

    @Test
    @DisplayName("Should retain frozen price and skip publishing when ticker is already in active quarantine")
    void shouldRetainFrozenPriceWhenTickerAlreadyInQuarantine() {
        List<String> tickers = List.of("PETR4");
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(tickers);
        when(marketTickerQuarantinePort.isQuarantined("PETR4")).thenReturn(true);

        // Act
        syncMarketDataUseCase.execute();

        // Assert: Neither external fetch nor publish happens for quarantined ticker
        verify(marketDataEventPublisherPort, never()).publish(any());
        verify(marketTickerQuarantinePort, never()).save(any());
    }

    @Test
    @DisplayName("Should publish quote normally for crypto assets even with > 40% variation")
    void shouldPublishNormallyForCryptoTickersWithLargeVariation() {
        List<String> tickers = List.of("BTC");
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(tickers);
        when(marketTickerQuarantinePort.isQuarantined("BTC")).thenReturn(false);

        List<MarketDataResult> results = List.of(
                new MarketDataResult("BTC", new BigDecimal("150000.00"), 0.0, 0.0, 0.0, 0.0, 0.0)
        );
        when(marketDataPort.fetchMarketData(tickers)).thenReturn(results);

        Company cryptoCompany = Company.builder()
                .id("comp-btc")
                .ticker("BTC")
                .assetClass("CRIPTO")
                .build();
        when(companyRepository.findByTicker("BTC")).thenReturn(cryptoCompany);

        StockPrice prevBtc = StockPrice.builder()
                .companyId("comp-btc")
                .price(new BigDecimal("100000.00")) // 50% change
                .date(LocalDate.now().minusDays(1))
                .build();
        when(stockPricePort.findLatestByCompanyId("comp-btc")).thenReturn(Optional.of(prevBtc));

        // Act
        syncMarketDataUseCase.execute();

        // Assert: Published to Kafka normally, no quarantine
        verify(marketDataEventPublisherPort, times(1)).publish(any(FinancialDataEvent.class));
        verify(marketTickerQuarantinePort, never()).save(any());
    }

    @Test
    @DisplayName("Should discard quotes with negative or zero price with log WARN and not crash")
    void shouldDiscardNegativeOrZeroPrice() {
        List<String> tickers = List.of("VALE3");
        when(custodyTickerPort.findDistinctActiveTickers()).thenReturn(tickers);
        when(marketTickerQuarantinePort.isQuarantined("VALE3")).thenReturn(false);

        List<MarketDataResult> results = List.of(
                new MarketDataResult("VALE3", new BigDecimal("-10.00"), 0.0, 0.0, 0.0, 0.0, 0.0)
        );
        when(marketDataPort.fetchMarketData(tickers)).thenReturn(results);

        // Act
        syncMarketDataUseCase.execute();

        // Assert
        verify(marketDataEventPublisherPort, never()).publish(any());
        verify(marketTickerQuarantinePort, never()).save(any());
    }
}
