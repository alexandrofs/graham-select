package afsdigital.grahamselect.common.cerrado.application.service;

import afsdigital.grahamselect.common.cerrado.domain.model.CerradoSubClass;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Snapshot consolidado das notas de qualidade dos ativos em custodia ativa
 * e suas metas efetivas calculadas pelo Diagrama do Cerrado.
 */
public record CerradoGradesSnapshot(
        boolean hasPreferences,
        int defaultNeutralGrade,
        List<CerradoGradeItem> items
) {

    public CerradoGradesSnapshot {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public record CerradoGradeItem(
            String ticker,
            MacroClass macroClass,
            CerradoSubClass subClass,
            int qualityGrade,
            BigDecimal riskCeilingPct,
            boolean ceilingExempt,
            boolean ceilingApplied,
            boolean quarantined,
            boolean quarantineCorporateEvent,
            BigDecimal grossTargetPct,
            BigDecimal effectiveTargetPct,
            LocalDateTime updatedAt
    ) {
    }
}
