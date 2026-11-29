package afsdigital.grahamselect.common.gps.application.dto;

import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsResult;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Saida do caso de uso do GPS: resultado do motor e agregacao por Macro Classe.
 */
public record ContributionGpsOutput(
        ContributionGpsResult result,
        List<MacroClassAggregate> macroClasses,
        String cvmDisclaimer
) {

    public static final String GPS_CVM_DISCLAIMER =
            "Simulação matemática automatizada, de caráter exclusivamente informativo e educacional. "
                    + "Não constitui recomendação, oferta ou análise personalizada de investimento "
                    + "(Resoluções CVM nº 19/2021 e nº 20/2021). A decisão de investir é exclusivamente sua.";

    @Builder
    public record MacroClassAggregate(
            MacroClass macroClass,
            BigDecimal targetPct,
            BigDecimal currentValue,
            BigDecimal allocatedAmount,
            BigDecimal preContributionPct,
            BigDecimal postContributionPct
    ) {
    }
}
