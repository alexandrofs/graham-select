package afsdigital.grahamselect.valuation.domain.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MarketDataCircuitBreakerServiceTest {

    private MarketDataCircuitBreakerService service;

    @BeforeEach
    void setUp() {
        service = new MarketDataCircuitBreakerService();
    }

    @Test
    @DisplayName("Should trigger circuit breaker when daily drop is > 40% (e.g. 50% drop from 40.00 to 20.00)")
    void shouldTriggerCircuitBreakerOn50PercentDrop() {
        var eval = service.evaluate("PETR4", "ACOES_BR", new BigDecimal("40.00"), new BigDecimal("20.00"));

        assertThat(eval.triggered()).isTrue();
        assertThat(eval.invalidPrice()).isFalse();
        assertThat(eval.cryptoExempt()).isFalse();
        assertThat(eval.variationRatio()).isEqualByComparingTo("0.5000");
        assertThat(eval.variationPercent()).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("Should trigger circuit breaker when daily surge is > 40% (e.g. 45% surge from 20.00 to 29.00)")
    void shouldTriggerCircuitBreakerOnSurgeOver40Percent() {
        var eval = service.evaluate("MGLU3", "ACOES_BR", new BigDecimal("20.00"), new BigDecimal("29.00"));

        assertThat(eval.triggered()).isTrue();
        assertThat(eval.variationRatio()).isEqualByComparingTo("0.4500");
        assertThat(eval.variationPercent()).isEqualByComparingTo("45.00");
    }

    @Test
    @DisplayName("Should not trigger circuit breaker on normal price change <= 40% (e.g. 5% from 70.00 to 73.50)")
    void shouldNotTriggerCircuitBreakerOnNormalPriceChange() {
        var eval = service.evaluate("VALE3", "ACOES_BR", new BigDecimal("70.00"), new BigDecimal("73.50"));

        assertThat(eval.triggered()).isFalse();
        assertThat(eval.invalidPrice()).isFalse();
        assertThat(eval.cryptoExempt()).isFalse();
        assertThat(eval.variationRatio()).isEqualByComparingTo("0.0500");
        assertThat(eval.variationPercent()).isEqualByComparingTo("5.00");
    }

    @Test
    @DisplayName("Should not trigger when variation is exactly 40.00% (boundary)")
    void shouldNotTriggerOnExact40PercentBoundary() {
        var eval = service.evaluate("BBDC4", "ACOES_BR", new BigDecimal("100.00"), new BigDecimal("140.00"));

        assertThat(eval.triggered()).isFalse();
        assertThat(eval.variationRatio()).isEqualByComparingTo("0.4000");
        assertThat(eval.variationPercent()).isEqualByComparingTo("40.00");
    }

    @Test
    @DisplayName("Should trigger when variation is 40.01% (strict inequality)")
    void shouldTriggerOn40Point01Percent() {
        var eval = service.evaluate("BBDC4", "ACOES_BR", new BigDecimal("100.00"), new BigDecimal("140.01"));

        assertThat(eval.triggered()).isTrue();
        assertThat(eval.variationRatio()).isEqualByComparingTo("0.4001");
        assertThat(eval.variationPercent()).isEqualByComparingTo("40.01");
    }

    @Test
    @DisplayName("Should exempt crypto tickers (e.g. BTC, HASH11) even with swings > 40%")
    void shouldExemptCryptoTickersFromCircuitBreaker() {
        var evalBtc = service.evaluate("BTC", "CRIPTO", new BigDecimal("100.00"), new BigDecimal("150.00"));
        assertThat(evalBtc.triggered()).isFalse();
        assertThat(evalBtc.cryptoExempt()).isTrue();

        var evalHash11 = service.evaluate("HASH11", null, new BigDecimal("100.00"), new BigDecimal("145.00"));
        assertThat(evalHash11.triggered()).isFalse();
        assertThat(evalHash11.cryptoExempt()).isTrue();

        var evalCryptoClass = service.evaluate("UNKNOWN_COIN", "CRIPTO", new BigDecimal("10.00"), new BigDecimal("20.00"));
        assertThat(evalCryptoClass.triggered()).isFalse();
        assertThat(evalCryptoClass.cryptoExempt()).isTrue();
    }

    @Test
    @DisplayName("Should accept new valid price as baseline when previous price is null or zero without math exception")
    void shouldAcceptBaselineWhenPreviousPriceMissingOrZero() {
        var evalNull = service.evaluate("NEW3", "ACOES_BR", null, new BigDecimal("25.00"));
        assertThat(evalNull.triggered()).isFalse();
        assertThat(evalNull.baselineAccepted()).isTrue();

        var evalZero = service.evaluate("NEW3", "ACOES_BR", BigDecimal.ZERO, new BigDecimal("25.00"));
        assertThat(evalZero.triggered()).isFalse();
        assertThat(evalZero.baselineAccepted()).isTrue();

        var evalNegative = service.evaluate("NEW3", "ACOES_BR", new BigDecimal("-10.00"), new BigDecimal("25.00"));
        assertThat(evalNegative.triggered()).isFalse();
        assertThat(evalNegative.baselineAccepted()).isTrue();
    }

    @Test
    @DisplayName("Should discard invalid external price (null, <= 0)")
    void shouldDiscardInvalidExternalPrices() {
        var evalNull = service.evaluate("PETR4", "ACOES_BR", new BigDecimal("40.00"), null);
        assertThat(evalNull.invalidPrice()).isTrue();

        var evalZero = service.evaluate("PETR4", "ACOES_BR", new BigDecimal("40.00"), BigDecimal.ZERO);
        assertThat(evalZero.invalidPrice()).isTrue();

        var evalNegative = service.evaluate("PETR4", "ACOES_BR", new BigDecimal("40.00"), new BigDecimal("-5.00"));
        assertThat(evalNegative.invalidPrice()).isTrue();
    }
}
