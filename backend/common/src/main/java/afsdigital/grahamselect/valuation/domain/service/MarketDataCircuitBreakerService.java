package afsdigital.grahamselect.valuation.domain.service;

import afsdigital.grahamselect.common.portfolio.application.usecase.GetCustodyPositionsUseCase;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * Pure domain service implementing Circuit Breaker logic for market quotes.
 * Detects unadjusted daily variations exceeding 40% (except for crypto assets),
 * protecting portfolio valuation and GPS contribution allocation from corporate event anomalies.
 */
public class MarketDataCircuitBreakerService {

    public static final BigDecimal THRESHOLD = new BigDecimal("0.4000");
    public static final BigDecimal ONE_HUNDRED = new BigDecimal("100.00");
    private static final int INTERMEDIATE_SCALE = 8;
    private static final int OUTPUT_SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    public boolean isInvalidPrice(BigDecimal price) {
        return price == null || price.compareTo(BigDecimal.ZERO) <= 0;
    }

    public boolean isCrypto(String ticker, String assetClass) {
        if (ticker != null && GetCustodyPositionsUseCase.isCryptoTicker(ticker)) {
            return true;
        }
        if (assetClass != null) {
            String norm = assetClass.trim().toUpperCase(Locale.ROOT);
            return "CRIPTO".equals(norm) || "CRIPTOATIVOS".equals(norm);
        }
        return false;
    }

    public CircuitBreakerEvaluation evaluate(String ticker, String assetClass, BigDecimal prevPrice, BigDecimal newPrice) {
        if (isInvalidPrice(newPrice)) {
            return CircuitBreakerEvaluation.forInvalidPrice();
        }

        if (isCrypto(ticker, assetClass)) {
            return CircuitBreakerEvaluation.forCryptoExempt();
        }

        if (prevPrice == null || prevPrice.compareTo(BigDecimal.ZERO) <= 0) {
            return CircuitBreakerEvaluation.forBaselineAccepted();
        }

        BigDecimal diff = newPrice.subtract(prevPrice).abs();
        BigDecimal variationRatio = diff.divide(prevPrice, INTERMEDIATE_SCALE, ROUNDING);
        BigDecimal variationPercent = variationRatio.multiply(ONE_HUNDRED).setScale(OUTPUT_SCALE, ROUNDING);

        if (variationRatio.compareTo(THRESHOLD) > 0) {
            return CircuitBreakerEvaluation.forTriggered(variationRatio, variationPercent);
        }

        return CircuitBreakerEvaluation.forNormal(variationRatio, variationPercent);
    }

    public record CircuitBreakerEvaluation(
            boolean triggered,
            boolean invalidPrice,
            boolean cryptoExempt,
            boolean baselineAccepted,
            BigDecimal variationRatio,
            BigDecimal variationPercent
    ) {
        public static CircuitBreakerEvaluation forInvalidPrice() {
            return new CircuitBreakerEvaluation(false, true, false, false, null, null);
        }

        public static CircuitBreakerEvaluation forCryptoExempt() {
            return new CircuitBreakerEvaluation(false, false, true, false, null, null);
        }

        public static CircuitBreakerEvaluation forBaselineAccepted() {
            return new CircuitBreakerEvaluation(false, false, false, true, null, null);
        }

        public static CircuitBreakerEvaluation forTriggered(BigDecimal ratio, BigDecimal percent) {
            return new CircuitBreakerEvaluation(true, false, false, false, ratio, percent);
        }

        public static CircuitBreakerEvaluation forNormal(BigDecimal ratio, BigDecimal percent) {
            return new CircuitBreakerEvaluation(false, false, false, false, ratio, percent);
        }
    }
}
