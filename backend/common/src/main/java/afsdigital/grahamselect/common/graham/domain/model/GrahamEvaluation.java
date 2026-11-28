package afsdigital.grahamselect.common.graham.domain.model;

import lombok.Builder;

import java.math.BigDecimal;

/**
 * Resultado imutável da avaliação de Valor Intrínseco e Margem de Segurança de Benjamin Graham.
 */
@Builder
public record GrahamEvaluation(
        BigDecimal intrinsicValue,
        BigDecimal marginOfSafetyPct,
        boolean hasPositiveMargin,
        String status
) {
    public BigDecimal grahamMarginPct() {
        return marginOfSafetyPct;
    }

    public boolean positiveMargin() {
        return hasPositiveMargin;
    }
}
