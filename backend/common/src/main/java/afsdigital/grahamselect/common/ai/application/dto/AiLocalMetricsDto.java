package afsdigital.grahamselect.common.ai.application.dto;

import java.math.BigDecimal;

/**
 * Deterministic local metrics computed by the backend (BigDecimal, HALF_EVEN) and rendered
 * exclusively as local UI badges. These BRL values are NEVER sent to the external LLM.
 *
 * @param totalNetWorthBrl     total market value of active positions in BRL
 * @param assetCount           number of active positions with positive market value
 * @param weightedAverageGrade market-value-weighted average quality grade (1-10), or null without grades
 * @param quarantineValueBrl   market value in BRL of quarantined positions (grade &lt; 5 or corporate event)
 * @param zeroSales            true when the contribution plan rebalances exclusively through new contributions
 */
public record AiLocalMetricsDto(
        BigDecimal totalNetWorthBrl,
        int assetCount,
        BigDecimal weightedAverageGrade,
        BigDecimal quarantineValueBrl,
        boolean zeroSales
) {
    public static AiLocalMetricsDto empty() {
        return new AiLocalMetricsDto(BigDecimal.ZERO.setScale(2), 0, null, BigDecimal.ZERO.setScale(2), true);
    }
}
