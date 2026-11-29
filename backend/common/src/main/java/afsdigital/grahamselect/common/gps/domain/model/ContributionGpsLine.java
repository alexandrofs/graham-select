package afsdigital.grahamselect.common.gps.domain.model;

import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import lombok.Builder;

import java.math.BigDecimal;

/**
 * Linha de recomendação de aporte para um ativo individual no GPS.
 */
@Builder
public record ContributionGpsLine(
        String ticker,
        MacroClass macroClass,
        int qualityGrade,
        int qty,
        BigDecimal allocatedAmount,
        BigDecimal preContributionPct,
        BigDecimal postContributionPct,
        BigDecimal deficit,
        boolean grahamBonusApplied,
        BigDecimal grahamMultiplier,
        BigDecimal intrinsicValue,
        BigDecimal grahamMarginPct,
        String grahamStatus,
        BigDecimal priorityScore,
        BigDecimal effectiveTargetPct,
        BigDecimal riskCeilingPct,
        BigDecimal lpa,
        BigDecimal vpa
) {
    public int quantity() {
        return qty;
    }

    public int grade() {
        return qualityGrade;
    }

    public BigDecimal allocatedValue() {
        return allocatedAmount;
    }

    public BigDecimal preAllocationPct() {
        return preContributionPct;
    }

    public BigDecimal postAllocationPct() {
        return postContributionPct;
    }
}
