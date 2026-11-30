package afsdigital.grahamselect.valuation.application.usecase;

import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import afsdigital.grahamselect.valuation.application.repository.UserCustodyTickerPort;
import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Set;

/** Lista, em uma única consulta, as quarentenas ativas dos tickers que o usuário possui em custódia. */
@Slf4j
@RequiredArgsConstructor
public class ListUserMarketQuarantinesUseCase {

    private final UserCustodyTickerPort userCustodyTickerPort;
    private final MarketTickerQuarantinePort marketTickerQuarantinePort;

    public List<MarketTickerQuarantine> execute(Long userId) {
        Set<String> tickers = userCustodyTickerPort.findActiveTickersByUserId(userId);
        if (tickers.isEmpty()) {
            log.info("Quarantine listing: userId={} has no active custody tickers", userId);
            return List.of();
        }
        List<MarketTickerQuarantine> active = marketTickerQuarantinePort.findActiveByTickers(tickers);
        log.info("Quarantine listing: userId={}, custodyTickers={}, activeQuarantines={}",
                userId, tickers.size(), active.size());
        return active;
    }
}
