package afsdigital.grahamselect.api.market.web;

import afsdigital.grahamselect.common.portfolio.application.usecase.PortfolioTagFilterSupport;
import afsdigital.grahamselect.valuation.application.usecase.ListUserMarketQuarantinesUseCase;
import afsdigital.grahamselect.valuation.application.usecase.OverrideMarketQuarantineUseCase;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Slf4j
@RestController
@RequestMapping("/api/v1/market/tickers")
@RequiredArgsConstructor
public class MarketQuarantineController {

    private final OverrideMarketQuarantineUseCase overrideMarketQuarantineUseCase;
    private final ListUserMarketQuarantinesUseCase listUserMarketQuarantinesUseCase;

    @PostMapping("/{ticker}/override-quarantine")
    public ResponseEntity<MarketQuarantineResponse> overrideQuarantine(
            @PathVariable("ticker") String ticker,
            Authentication authentication
    ) {
        log.info("REST POST /api/v1/market/tickers/{}/override-quarantine - auth={}", ticker, authentication != null ? authentication.getName() : null);

        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            log.warn("Unauthorized attempt to override quarantine for ticker {}", ticker);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        MarketTickerQuarantine result = overrideMarketQuarantineUseCase.execute(ticker, userIdOpt.get());
        return ResponseEntity.ok(MarketQuarantineResponse.fromDomain(result));
    }

    @GetMapping("/quarantines")
    public ResponseEntity<List<MarketQuarantineResponse>> listMyQuarantines(Authentication authentication) {
        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            log.warn("Unauthorized attempt to list market quarantines");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        log.info("REST GET /api/v1/market/tickers/quarantines - userId={}", userIdOpt.get());
        List<MarketQuarantineResponse> body = listUserMarketQuarantinesUseCase.execute(userIdOpt.get()).stream()
                .map(MarketQuarantineResponse::fromDomain)
                .toList();
        return ResponseEntity.ok(body);
    }

    @GetMapping("/{ticker}/quarantine")
    public ResponseEntity<MarketQuarantineResponse> getQuarantine(
            @PathVariable("ticker") String ticker,
            Authentication authentication
    ) {
        log.info("REST GET /api/v1/market/tickers/{}/quarantine - auth={}", ticker, authentication != null ? authentication.getName() : null);

        String normalizedTicker = PortfolioTagFilterSupport.stripFractionalSuffix(ticker).trim().toUpperCase(Locale.ROOT);
        MarketTickerQuarantine result = overrideMarketQuarantineUseCase.getQuarantineStatus(normalizedTicker);

        if (result == null || result.getStatus() == MarketQuarantineStatus.NORMAL) {
            return ResponseEntity.ok(MarketQuarantineResponse.normal(normalizedTicker));
        }

        return ResponseEntity.ok(MarketQuarantineResponse.fromDomain(result));
    }

    private Optional<Long> extractAuthenticatedUserId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Long.parseLong(authentication.getName()));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MarketQuarantineResponse(
            String ticker,
            String status,
            BigDecimal frozenPrice,
            BigDecimal anomalousPrice,
            BigDecimal variationPercent,
            boolean quarantined
    ) {
        public static MarketQuarantineResponse normal(String ticker) {
            return new MarketQuarantineResponse(
                    ticker,
                    MarketQuarantineStatus.NORMAL.name(),
                    null,
                    null,
                    null,
                    false
            );
        }

        public static MarketQuarantineResponse fromDomain(MarketTickerQuarantine domain) {
            return new MarketQuarantineResponse(
                    domain.getTicker(),
                    domain.getStatus() != null ? domain.getStatus().name() : MarketQuarantineStatus.NORMAL.name(),
                    domain.getFrozenPrice() != null ? domain.getFrozenPrice().setScale(2, RoundingMode.HALF_EVEN) : null,
                    domain.getAnomalousPrice() != null ? domain.getAnomalousPrice().setScale(2, RoundingMode.HALF_EVEN) : null,
                    domain.getVariationPercent() != null ? domain.getVariationPercent().setScale(2, RoundingMode.HALF_EVEN) : null,
                    domain.isQuarantined()
            );
        }
    }
}
