package afsdigital.grahamselect.common.cerrado.application.service;

import java.math.BigDecimal;

/**
 * Comando de atualizacao em lote de nota de qualidade e classificacao Cerrado de um ativo.
 */
public record CerradoAssetGradeUpdateCommand(
        String ticker,
        String macroClass,
        String subClass,
        Integer qualityGrade,
        BigDecimal customRiskCeiling,
        Boolean quarantineCorporateEvent
) {
}
