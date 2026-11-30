package afsdigital.grahamselect.valuation.application.usecase;

import afsdigital.grahamselect.common.ai.application.service.AiDiagnosticCacheService;
import afsdigital.grahamselect.common.cerrado.application.repository.CerradoAssetGradePort;
import afsdigital.grahamselect.common.domain.entities.FinancialDataEvent;
import afsdigital.grahamselect.common.domain.repository.CompanyRepository;
import afsdigital.grahamselect.common.portfolio.application.usecase.PortfolioTagFilterSupport;
import afsdigital.grahamselect.valuation.application.repository.MarketDataEventPublisherPort;
import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import afsdigital.grahamselect.valuation.application.repository.UserCustodyTickerPort;
import afsdigital.grahamselect.valuation.application.usecase.exceptions.MarketQuarantineAccessDeniedException;
import afsdigital.grahamselect.valuation.application.usecase.exceptions.MarketQuarantineNotFoundException;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Locale;

@Slf4j
@RequiredArgsConstructor
public class OverrideMarketQuarantineUseCase {

    private final CompanyRepository companyRepository;
    private final MarketTickerQuarantinePort marketTickerQuarantinePort;
    private final CerradoAssetGradePort cerradoAssetGradePort;
    private final MarketDataEventPublisherPort marketDataEventPublisherPort;
    private final AiDiagnosticCacheService aiDiagnosticCacheService;
    private final UserCustodyTickerPort userCustodyTickerPort;

    public MarketTickerQuarantine execute(String rawTicker, Long userId) {
        String ticker = sanitizeTicker(rawTicker);
        log.info("Executing override-quarantine for ticker={}, userId={}", ticker, userId);

        if (!companyRepository.existsByTicker(ticker)) {
            throw new MarketQuarantineNotFoundException("Ticker nao encontrado no cadastro mestre de ativos: " + ticker);
        }

        if (userId == null || !userCustodyTickerPort.findActiveTickersByUserId(userId).contains(ticker)) {
            log.warn("Override-quarantine denied: userId={} has no active position in ticker={}", userId, ticker);
            throw new MarketQuarantineAccessDeniedException("Usuario sem posicao ativa no ticker " + ticker);
        }

        MarketTickerQuarantine quarantine = marketTickerQuarantinePort.findByTicker(ticker)
                .orElseThrow(() -> new MarketQuarantineNotFoundException("Ticker " + ticker + " nao possui registro de quarentena."));

        if (quarantine.getStatus() != MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO
                && quarantine.getStatus() != MarketQuarantineStatus.OVERRIDDEN) {
            throw new MarketQuarantineNotFoundException("Ticker " + ticker + " nao esta em quarentena de evento corporativo.");
        }

        if (quarantine.getStatus() == MarketQuarantineStatus.OVERRIDDEN) {
            log.info("Ticker {} is already in OVERRIDDEN state. Idempotent return.", ticker);
            return quarantine;
        }

        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        MarketTickerQuarantine updated = quarantine.toBuilder()
                .status(MarketQuarantineStatus.OVERRIDDEN)
                .overriddenAt(nowUtc)
                .overriddenByUserId(userId)
                .updatedAt(nowUtc)
                .build();

        quarantine = marketTickerQuarantinePort.save(updated);

        if (cerradoAssetGradePort != null) {
            cerradoAssetGradePort.updateCorporateQuarantineByTicker(ticker, false);
        }

        if (marketDataEventPublisherPort != null && quarantine.getAnomalousPrice() != null) {
            FinancialDataEvent event = FinancialDataEvent.builder()
                    .ticker(ticker)
                    .price(quarantine.getAnomalousPrice().doubleValue())
                    .resultDate(LocalDate.now(ZoneId.of("America/Sao_Paulo")))
                    .build();
            marketDataEventPublisherPort.publish(event);
        }

        if (aiDiagnosticCacheService != null && userId != null) {
            aiDiagnosticCacheService.invalidateByUserId(userId);
        }

        log.info("Market quarantine overridden successfully for ticker={}, updated status=OVERRIDDEN", ticker);
        return quarantine;
    }

    public MarketTickerQuarantine getQuarantineStatus(String rawTicker) {
        String ticker = sanitizeTicker(rawTicker);
        log.info("Consulting market quarantine status for ticker={}", ticker);

        if (!companyRepository.existsByTicker(ticker)) {
            throw new MarketQuarantineNotFoundException("Ticker nao encontrado no cadastro mestre de ativos: " + ticker);
        }

        return marketTickerQuarantinePort.findByTicker(ticker).orElse(null);
    }

    private static String sanitizeTicker(String rawTicker) {
        if (rawTicker == null || rawTicker.isBlank()) {
            throw new MarketQuarantineNotFoundException("Ticker nao pode ser vazio ou nulo.");
        }
        return PortfolioTagFilterSupport.stripFractionalSuffix(rawTicker).trim().toUpperCase(Locale.ROOT);
    }
}
