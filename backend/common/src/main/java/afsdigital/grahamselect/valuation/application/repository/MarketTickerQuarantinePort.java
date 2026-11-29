package afsdigital.grahamselect.valuation.application.repository;

import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;

import java.util.Optional;

public interface MarketTickerQuarantinePort {

    Optional<MarketTickerQuarantine> findByTicker(String ticker);

    MarketTickerQuarantine save(MarketTickerQuarantine quarantine);

    default boolean isQuarantined(String ticker) {
        if (ticker == null || ticker.isBlank()) {
            return false;
        }
        return findByTicker(ticker)
                .map(MarketTickerQuarantine::isQuarantined)
                .orElse(false);
    }
}
