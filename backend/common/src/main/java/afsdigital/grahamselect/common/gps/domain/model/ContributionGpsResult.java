package afsdigital.grahamselect.common.gps.domain.model;

import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resultado consolidado, imutável e determinístico da simulação matemática do GPS de Aporte.
 */
@Builder
public record ContributionGpsResult(
        BigDecimal contributionAmount,
        BigDecimal currentPortfolioValue,
        BigDecimal projectedPortfolioValue,
        BigDecimal totalAllocatedAmount,
        BigDecimal unallocatedRiskProtectedBalance,
        BigDecimal emptyClassUnallocatedBalance,
        BigDecimal residualChangeBalance,
        List<ContributionGpsLine> lines
) {
    public ContributionGpsResult {
        lines = lines == null ? List.of() : List.copyOf(lines);
    }

    public BigDecimal totalAllocated() {
        return totalAllocatedAmount;
    }

    public BigDecimal currentPortfolio() {
        return currentPortfolioValue;
    }

    public BigDecimal projectedPortfolio() {
        return projectedPortfolioValue;
    }

    public BigDecimal unallocatedTotal() {
        return unallocatedRiskProtectedBalance
                .add(emptyClassUnallocatedBalance)
                .add(residualChangeBalance);
    }
}
