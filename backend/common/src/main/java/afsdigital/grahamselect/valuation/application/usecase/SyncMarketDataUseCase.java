package afsdigital.grahamselect.valuation.application.usecase;

import afsdigital.grahamselect.common.cerrado.application.repository.CerradoAssetGradePort;
import afsdigital.grahamselect.common.domain.entities.Company;
import afsdigital.grahamselect.common.domain.entities.FinancialDataEvent;
import afsdigital.grahamselect.common.domain.entities.StockPrice;
import afsdigital.grahamselect.common.domain.repository.CompanyRepository;
import afsdigital.grahamselect.common.domain.repository.StockPricePort;
import afsdigital.grahamselect.common.portfolio.application.usecase.PortfolioTagFilterSupport;
import afsdigital.grahamselect.valuation.application.dto.MarketDataResult;
import afsdigital.grahamselect.valuation.application.repository.CustodyTickerPort;
import afsdigital.grahamselect.valuation.application.repository.MarketDataEventPublisherPort;
import afsdigital.grahamselect.valuation.application.repository.MarketDataPort;
import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;
import afsdigital.grahamselect.valuation.domain.service.MarketDataCircuitBreakerService;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Slf4j
public class SyncMarketDataUseCase {

    private final MarketDataPort marketDataPort;
    private final CustodyTickerPort custodyTickerPort;
    private final MarketDataEventPublisherPort marketDataEventPublisherPort;
    private final StockPricePort stockPricePort;
    private final CompanyRepository companyRepository;
    private final MarketTickerQuarantinePort marketTickerQuarantinePort;
    private final MarketDataCircuitBreakerService circuitBreakerService;
    private final CerradoAssetGradePort cerradoAssetGradePort;

    public SyncMarketDataUseCase(
            MarketDataPort marketDataPort,
            CustodyTickerPort custodyTickerPort,
            MarketDataEventPublisherPort marketDataEventPublisherPort
    ) {
        this(
                marketDataPort,
                custodyTickerPort,
                marketDataEventPublisherPort,
                null,
                null,
                null,
                new MarketDataCircuitBreakerService(),
                null
        );
    }

    public SyncMarketDataUseCase(
            MarketDataPort marketDataPort,
            CustodyTickerPort custodyTickerPort,
            MarketDataEventPublisherPort marketDataEventPublisherPort,
            StockPricePort stockPricePort,
            CompanyRepository companyRepository,
            MarketTickerQuarantinePort marketTickerQuarantinePort,
            MarketDataCircuitBreakerService circuitBreakerService,
            CerradoAssetGradePort cerradoAssetGradePort
    ) {
        this.marketDataPort = marketDataPort;
        this.custodyTickerPort = custodyTickerPort;
        this.marketDataEventPublisherPort = marketDataEventPublisherPort;
        this.stockPricePort = stockPricePort;
        this.companyRepository = companyRepository;
        this.marketTickerQuarantinePort = marketTickerQuarantinePort;
        this.circuitBreakerService = circuitBreakerService != null ? circuitBreakerService : new MarketDataCircuitBreakerService();
        this.cerradoAssetGradePort = cerradoAssetGradePort;
    }

    public void execute() {
        List<String> tickers = custodyTickerPort.findDistinctActiveTickers();
        if (tickers == null || tickers.isEmpty()) {
            log.info("No active tickers found in custody. Skipping sync.");
            log.info("Market data sync completed. Processed: 0, Success: 0, Failed: 0");
            return;
        }

        int total = tickers.size();
        int success = 0;
        int failed = 0;

        List<MarketDataResult> results;
        try {
            results = marketDataPort.fetchMarketData(tickers);
        } catch (Exception e) {
            log.warn("Failed to fetch market data batch. Reason: {}", e.getMessage());
            results = List.of();
        }

        for (String ticker : tickers) {
            try {
                String normalizedTicker = PortfolioTagFilterSupport.stripFractionalSuffix(ticker).trim().toUpperCase(Locale.ROOT);

                if (marketTickerQuarantinePort != null && marketTickerQuarantinePort.isQuarantined(normalizedTicker)) {
                    log.info("Ticker {} is in active quarantine (QUARENTENA_EVENTO_CORPORATIVO). Retaining frozen price. Quote retained without publishing.", normalizedTicker);
                    continue;
                }

                MarketDataResult result = null;
                if (results != null) {
                    result = results.stream()
                            .filter(r -> r.ticker().equalsIgnoreCase(ticker))
                            .findFirst()
                            .orElse(null);
                }

                if (result == null || result.price() == null) {
                    log.warn("Failed to fetch market data for ticker {}. Reason: Not found in Brapi results or price is null", ticker);
                    failed++;
                    continue;
                }

                if (circuitBreakerService.isInvalidPrice(result.price())) {
                    log.warn("Invalid quote received for ticker {}: price is {}. Discarding quote.", ticker, result.price());
                    failed++;
                    continue;
                }

                BigDecimal prevPrice = null;
                String assetClass = null;
                if (companyRepository != null) {
                    Company company = companyRepository.findByTicker(normalizedTicker);
                    if (company != null) {
                        assetClass = company.getAssetClass();
                        if (stockPricePort != null) {
                            Optional<StockPrice> stockPriceOpt = stockPricePort.findLatestByCompanyId(company.getId());
                            if (stockPriceOpt.isPresent() && stockPriceOpt.get().getPrice() != null) {
                                prevPrice = stockPriceOpt.get().getPrice();
                            }
                        }
                    }
                }

                var evaluation = circuitBreakerService.evaluate(normalizedTicker, assetClass, prevPrice, result.price());
                MarketTickerQuarantine existingQuarantine = evaluation.triggered() && marketTickerQuarantinePort != null
                        ? marketTickerQuarantinePort.findByTicker(normalizedTicker).orElse(null)
                        : null;

                if (evaluation.triggered() && isConfirmedByOverride(existingQuarantine, result.price())) {
                    // A cotação persistida ainda pode ser a congelada enquanto o evento do override não foi consumido.
                    log.info("Quote for ticker {} matches the manually confirmed price. Skipping circuit breaker.", normalizedTicker);
                } else if (evaluation.triggered()) {
                    log.warn("Circuit breaker triggered for ticker {}: previous price {}, new price {}, variation {}% > 40%. Entering QUARENTENA_EVENTO_CORPORATIVO.",
                            normalizedTicker, prevPrice, result.price(), evaluation.variationPercent());

                    if (marketTickerQuarantinePort != null) {
                        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
                        MarketTickerQuarantine existing = existingQuarantine;
                        MarketTickerQuarantine quarantine = MarketTickerQuarantine.builder()
                                .id(existing != null ? existing.getId() : null)
                                .ticker(normalizedTicker)
                                .status(MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO)
                                .frozenPrice(prevPrice != null ? prevPrice : result.price())
                                .anomalousPrice(result.price())
                                .variationPercent(evaluation.variationPercent())
                                .createdAt(existing != null && existing.getCreatedAt() != null ? existing.getCreatedAt() : nowUtc)
                                .updatedAt(nowUtc)
                                .build();
                        marketTickerQuarantinePort.save(quarantine);
                    }

                    if (cerradoAssetGradePort != null) {
                        cerradoAssetGradePort.updateCorporateQuarantineByTicker(normalizedTicker, true);
                    }

                    continue;
                }

                FinancialDataEvent event = FinancialDataEvent.builder()
                        .ticker(result.ticker())
                        .price(result.price().doubleValue())
                        .dividendYield(result.dividendYield())
                        .priceEarnings(result.priceEarnings())
                        .priceToBook(result.priceToBook())
                        .earningsPerShare(result.earningsPerShare())
                        .bookValuePerShare(result.bookValuePerShare())
                        .resultDate(LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo")))
                        .build();

                marketDataEventPublisherPort.publish(event);
                success++;
            } catch (Exception e) {
                log.warn("Failed to fetch market data for ticker {}. Reason: {}", ticker, e.getMessage());
                failed++;
            }
        }

        log.info("Market data sync completed. Processed: {}, Success: {}, Failed: {}", total, success, failed);
    }

    private static boolean isConfirmedByOverride(MarketTickerQuarantine quarantine, BigDecimal quote) {
        return quarantine != null
                && quarantine.getStatus() == MarketQuarantineStatus.OVERRIDDEN
                && quarantine.getAnomalousPrice() != null
                && quarantine.getAnomalousPrice().compareTo(quote) == 0;
    }
}
