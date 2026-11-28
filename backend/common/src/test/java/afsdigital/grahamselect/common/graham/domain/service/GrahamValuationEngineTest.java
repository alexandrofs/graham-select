package afsdigital.grahamselect.common.graham.domain.service;

import afsdigital.grahamselect.common.graham.domain.model.GrahamEvaluation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class GrahamValuationEngineTest {

    private final GrahamValuationEngine engine = new GrahamValuationEngine();

    @Test
    @DisplayName("Cenário de Margem Positiva: LPA=6, VPA=40, Preço=45 resulta em VI=73.48 e Margem=38.76%")
    void shouldCalculatePositiveMarginOfSafety() {
        // 22.5 * 6 * 40 = 5400 -> sqrt(5400) = 73.48469... -> VI = 73.48
        // Margem = (73.4847 - 45) / 73.4847 * 100 = 38.76%
        BigDecimal lpa = new BigDecimal("6.00");
        BigDecimal vpa = new BigDecimal("40.00");
        BigDecimal price = new BigDecimal("45.00");

        GrahamEvaluation eval = engine.evaluate(lpa, vpa, price);

        assertThat(eval.intrinsicValue()).isEqualByComparingTo("73.48");
        assertThat(eval.marginOfSafetyPct()).isEqualByComparingTo("38.76");
        assertThat(eval.grahamMarginPct()).isEqualByComparingTo("38.76");
        assertThat(eval.hasPositiveMargin()).isTrue();
        assertThat(eval.positiveMargin()).isTrue();
        assertThat(eval.status()).isNull();
    }

    @Test
    @DisplayName("Cenário de Margem Negativa: LPA=1.5, VPA=4, Preço=50 resulta em VI=11.62 e Margem Negativa")
    void shouldCalculateNegativeMarginWhenPriceExceedsIntrinsicValue() {
        // 22.5 * 1.5 * 4 = 135 -> sqrt(135) = 11.61895... -> VI = 11.62
        BigDecimal lpa = new BigDecimal("1.50");
        BigDecimal vpa = new BigDecimal("4.00");
        BigDecimal price = new BigDecimal("50.00");

        GrahamEvaluation eval = engine.evaluate(lpa, vpa, price);

        assertThat(eval.intrinsicValue()).isEqualByComparingTo("11.62");
        assertThat(eval.marginOfSafetyPct()).isLessThan(BigDecimal.ZERO);
        assertThat(eval.hasPositiveMargin()).isFalse();
        assertThat(eval.status()).isNull();
    }

    @Test
    @DisplayName("Preço igual ao VI resulta em Margem 0.00% e hasPositiveMargin=false")
    void shouldNotHavePositiveMarginWhenPriceEqualsIntrinsicValue() {
        // LPA=2, VPA=5 -> 22.5 * 2 * 5 = 225 -> VI = 15.00
        BigDecimal lpa = new BigDecimal("2.00");
        BigDecimal vpa = new BigDecimal("5.00");
        BigDecimal price = new BigDecimal("15.00");

        GrahamEvaluation eval = engine.evaluate(lpa, vpa, price);

        assertThat(eval.intrinsicValue()).isEqualByComparingTo("15.00");
        assertThat(eval.marginOfSafetyPct()).isEqualByComparingTo("0.00");
        assertThat(eval.hasPositiveMargin()).isFalse();
        assertThat(eval.status()).isNull();
    }

    @Test
    @DisplayName("Preço ausente ou nulo calcula VI mas deixa margem nula e hasPositiveMargin=false")
    void shouldCalculateIntrinsicValueWithoutPrice() {
        BigDecimal lpa = new BigDecimal("6.00");
        BigDecimal vpa = new BigDecimal("40.00");

        GrahamEvaluation evalNullPrice = engine.evaluate(lpa, vpa, null);
        assertThat(evalNullPrice.intrinsicValue()).isEqualByComparingTo("73.48");
        assertThat(evalNullPrice.marginOfSafetyPct()).isNull();
        assertThat(evalNullPrice.hasPositiveMargin()).isFalse();
        assertThat(evalNullPrice.status()).isNull();

        GrahamEvaluation evalOverload = engine.evaluate(lpa, vpa);
        assertThat(evalOverload).isEqualTo(evalNullPrice);
    }

    @Test
    @DisplayName("Preço zero ou negativo calcula VI mas não calcula margem")
    void shouldHandleZeroOrNegativePrice() {
        BigDecimal lpa = new BigDecimal("6.00");
        BigDecimal vpa = new BigDecimal("40.00");

        GrahamEvaluation evalZero = engine.evaluate(lpa, vpa, BigDecimal.ZERO);
        assertThat(evalZero.intrinsicValue()).isEqualByComparingTo("73.48");
        assertThat(evalZero.marginOfSafetyPct()).isNull();
        assertThat(evalZero.hasPositiveMargin()).isFalse();

        GrahamEvaluation evalNeg = engine.evaluate(lpa, vpa, new BigDecimal("-10.00"));
        assertThat(evalNeg.intrinsicValue()).isEqualByComparingTo("73.48");
        assertThat(evalNeg.marginOfSafetyPct()).isNull();
        assertThat(evalNeg.hasPositiveMargin()).isFalse();
    }

    @ParameterizedTest(name = "LPA={0}, VPA={1} deve retornar status N/A (LPA/VPA <= 0)")
    @CsvSource({
            "'0.00', '40.00'",
            "'-1.50', '40.00'",
            "'6.00', '0.00'",
            "'6.00', '-5.00'",
            "'0.00', '0.00'",
            "'-2.00', '-10.00'"
    })
    @DisplayName("LPA ou VPA menor ou igual a zero resulta em status N/A e sem bônus")
    void shouldReturnNaStatusWhenLpaOrVpaIsNonPositive(String lpaStr, String vpaStr) {
        BigDecimal lpa = new BigDecimal(lpaStr);
        BigDecimal vpa = new BigDecimal(vpaStr);
        BigDecimal price = new BigDecimal("30.00");

        GrahamEvaluation eval = engine.evaluate(lpa, vpa, price);

        assertThat(eval.intrinsicValue()).isNull();
        assertThat(eval.marginOfSafetyPct()).isNull();
        assertThat(eval.hasPositiveMargin()).isFalse();
        assertThat(eval.status()).isEqualTo(GrahamValuationEngine.STATUS_NA_LPA_VPA);
    }

    @Test
    @DisplayName("LPA ou VPA nulos retornam status N/A")
    void shouldReturnNaStatusWhenLpaOrVpaIsNull() {
        BigDecimal price = new BigDecimal("30.00");

        GrahamEvaluation eval1 = engine.evaluate(null, new BigDecimal("40.00"), price);
        assertThat(eval1.status()).isEqualTo("N/A (LPA/VPA <= 0)");
        assertThat(eval1.intrinsicValue()).isNull();
        assertThat(eval1.marginOfSafetyPct()).isNull();
        assertThat(eval1.hasPositiveMargin()).isFalse();

        GrahamEvaluation eval2 = engine.evaluate(new BigDecimal("6.00"), null, price);
        assertThat(eval2.status()).isEqualTo("N/A (LPA/VPA <= 0)");
        assertThat(eval2.intrinsicValue()).isNull();
        assertThat(eval2.marginOfSafetyPct()).isNull();
        assertThat(eval2.hasPositiveMargin()).isFalse();

        GrahamEvaluation eval3 = engine.evaluate(null, null, price);
        assertThat(eval3.status()).isEqualTo("N/A (LPA/VPA <= 0)");
        assertThat(eval3.intrinsicValue()).isNull();
    }

    @Test
    @DisplayName("Arredondamento HALF_EVEN rigoroso com escala 2 de saída e 4 intermediária")
    void shouldApplyStrictHalfEvenRounding() {
        // Exemplo: 22.5 * 3.3333 * 7.7777 = 583.32750005
        // sqrt(583.32750005) = 24.1521738162...
        // escala 2: 24.15
        BigDecimal lpa = new BigDecimal("3.3333");
        BigDecimal vpa = new BigDecimal("7.7777");
        BigDecimal price = new BigDecimal("20.00");

        GrahamEvaluation eval = engine.evaluate(lpa, vpa, price);

        assertThat(eval.intrinsicValue()).isEqualByComparingTo("24.15");
        // vi4 = 24.1522. (24.1522 - 20) / 24.1522 * 100 = 4.1522 / 24.1522 * 100 = 17.1918...% -> 17.19%
        assertThat(eval.marginOfSafetyPct()).isEqualByComparingTo("17.19");
        assertThat(eval.hasPositiveMargin()).isTrue();
    }

    @Test
    @DisplayName("LPA/VPA micro-positivos que produzem viIntermediate == 0.0000 não lançam ArithmeticException e retornam margem nula")
    void shouldHandleMicroPositiveLpaVpaWithoutArithmeticException() {
        // LPA e VPA positivos infinitesimais: product = 22.5 * 1e-8 * 1e-8 = 2.25e-15 -> sqrt = ~4.74e-8
        // viIntermediate em escala 4 HALF_EVEN = 0.0000
        BigDecimal lpa = new BigDecimal("0.00000001");
        BigDecimal vpa = new BigDecimal("0.00000001");
        BigDecimal price = new BigDecimal("10.00");

        GrahamEvaluation eval = engine.evaluate(lpa, vpa, price);

        assertThat(eval.intrinsicValue()).isEqualByComparingTo("0.00");
        assertThat(eval.marginOfSafetyPct()).isNull();
        assertThat(eval.hasPositiveMargin()).isFalse();
        assertThat(eval.status()).isNull();
    }

    @Test
    @DisplayName("Garantir coerência de hasPositiveMargin: estritamente falso quando price >= viOutput mesmo que marginPct intermediário divirja")
    void shouldEnsureStrictConsistencyBetweenViOutputAndHasPositiveMargin() {
        // Caso onde price == viOutput
        BigDecimal lpa = new BigDecimal("2.00");
        BigDecimal vpa = new BigDecimal("5.00"); // 22.5 * 2 * 5 = 225 -> VI = 15.00
        BigDecimal price = new BigDecimal("15.00");

        GrahamEvaluation eval = engine.evaluate(lpa, vpa, price);

        assertThat(eval.intrinsicValue()).isEqualByComparingTo("15.00");
        assertThat(eval.hasPositiveMargin()).isFalse();
    }
}
