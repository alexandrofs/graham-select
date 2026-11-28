package afsdigital.grahamselect.common.graham.domain.service;

import afsdigital.grahamselect.common.graham.domain.model.GrahamEvaluation;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Serviço de domínio puro, stateless e determinístico para cálculo do Valor Intrínseco (VI)
 * e Margem de Segurança (%) de Benjamin Graham.
 *
 * Fórmula:
 * VI = sqrt(22.5 × LPA × VPA)
 * Margem de Segurança (%) = (VI - Preço) / VI × 100
 *
 * Margem positiva ⇔ Preço < VI.
 */
public class GrahamValuationEngine {

    public static final String STATUS_NA_LPA_VPA = "N/A (LPA/VPA <= 0)";
    private static final BigDecimal GRAHAM_FACTOR = new BigDecimal("22.5");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.00");
    private static final int INTERMEDIATE_SCALE = 4;
    private static final int OUTPUT_SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;
    private static final MathContext MATH_CONTEXT = new MathContext(16, ROUNDING);

    /**
     * Avalia o ativo calculando o Valor Intrínseco de Graham e a Margem de Segurança.
     *
     * @param lpa   Lucro por Ação (LPA)
     * @param vpa   Valor Patrimonial por Ação (VPA)
     * @param price Cotação atual de mercado
     * @return avaliação consolidada com VI, margem e status
     */
    public GrahamEvaluation evaluate(BigDecimal lpa, BigDecimal vpa, BigDecimal price) {
        if (lpa == null || lpa.compareTo(BigDecimal.ZERO) <= 0 || vpa == null || vpa.compareTo(BigDecimal.ZERO) <= 0) {
            return GrahamEvaluation.builder()
                    .intrinsicValue(null)
                    .marginOfSafetyPct(null)
                    .hasPositiveMargin(false)
                    .status(STATUS_NA_LPA_VPA)
                    .build();
        }

        BigDecimal product = GRAHAM_FACTOR.multiply(lpa).multiply(vpa);
        BigDecimal viRaw = product.sqrt(MATH_CONTEXT);
        BigDecimal viOutput = viRaw.setScale(OUTPUT_SCALE, ROUNDING);

        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            return GrahamEvaluation.builder()
                    .intrinsicValue(viOutput)
                    .marginOfSafetyPct(null)
                    .hasPositiveMargin(false)
                    .status(null)
                    .build();
        }

        BigDecimal viIntermediate = viRaw.setScale(INTERMEDIATE_SCALE, ROUNDING);
        if (viIntermediate.compareTo(BigDecimal.ZERO) == 0) {
            return GrahamEvaluation.builder()
                    .intrinsicValue(viOutput)
                    .marginOfSafetyPct(null)
                    .hasPositiveMargin(false)
                    .status(null)
                    .build();
        }

        BigDecimal marginFraction = viIntermediate.subtract(price).divide(viIntermediate, INTERMEDIATE_SCALE, ROUNDING);
        BigDecimal marginPct = marginFraction.multiply(ONE_HUNDRED).setScale(OUTPUT_SCALE, ROUNDING);

        boolean hasPositiveMargin = marginPct.compareTo(BigDecimal.ZERO) > 0 && price.compareTo(viOutput) < 0;

        return GrahamEvaluation.builder()
                .intrinsicValue(viOutput)
                .marginOfSafetyPct(marginPct)
                .hasPositiveMargin(hasPositiveMargin)
                .status(null)
                .build();
    }

    public GrahamEvaluation evaluate(BigDecimal lpa, BigDecimal vpa) {
        return evaluate(lpa, vpa, null);
    }
}
