package afsdigital.grahamselect.valuation.application.repository;

import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MarketTickerQuarantinePort {

    Optional<MarketTickerQuarantine> findByTicker(String ticker);

    MarketTickerQuarantine save(MarketTickerQuarantine quarantine);

    /** Quarentenas em estado `QUARENTENA_EVENTO_CORPORATIVO` entre os tickers informados, em uma única consulta. */
    List<MarketTickerQuarantine> findActiveByTickers(Collection<String> tickers);

    default boolean isQuarantined(String ticker) {
        if (ticker == null || ticker.isBlank()) {
            return false;
        }
        return findByTicker(ticker)
                .map(MarketTickerQuarantine::isQuarantined)
                .orElse(false);
    }
}
