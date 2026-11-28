/// Exceção lançada quando a API retorna HTTP 403 (`urn:problem-type:upgrade-required`).
class CerradoUpgradeRequiredException implements Exception {
  const CerradoUpgradeRequiredException([
    this.message = 'Recurso exclusivo para assinantes Pro.',
  ]);

  final String message;

  @override
  String toString() => message;
}

/// Nota de qualidade e alocação efetiva de um ativo no Diagrama do Cerrado.
class CerradoAssetGradeItem {
  const CerradoAssetGradeItem({
    required this.ticker,
    required this.macroClass,
    required this.subClass,
    required this.qualityGrade,
    required this.riskCeilingPct,
    required this.ceilingExempt,
    required this.ceilingApplied,
    required this.quarantined,
    required this.quarantineCorporateEvent,
    required this.grossTargetPct,
    required this.effectiveTargetPct,
    this.updatedAt,
  });

  final String ticker;
  final String macroClass;
  final String subClass;
  final int qualityGrade;
  final double? riskCeilingPct;
  final bool ceilingExempt;
  final bool ceilingApplied;
  final bool quarantined;
  final bool quarantineCorporateEvent;
  final double? grossTargetPct;
  final double? effectiveTargetPct;
  final DateTime? updatedAt;

  String get macroClassLabel => switch (macroClass.toUpperCase()) {
    'ACOES_BR' => 'Ações BR',
    'FIIS' => 'FIIs',
    'RENDA_FIXA' => 'Renda Fixa / Tesouro',
    'INTERNACIONAL' => 'Internacional',
    'CRIPTO' => 'Criptoativos',
    _ => macroClass,
  };

  CerradoAssetGradeItem copyWith({
    int? qualityGrade,
    double? riskCeilingPct,
    bool clearRiskCeilingPct = false,
    bool? quarantined,
  }) {
    return CerradoAssetGradeItem(
      ticker: ticker,
      macroClass: macroClass,
      subClass: subClass,
      qualityGrade: qualityGrade ?? this.qualityGrade,
      riskCeilingPct:
          clearRiskCeilingPct ? null : (riskCeilingPct ?? this.riskCeilingPct),
      ceilingExempt: ceilingExempt,
      ceilingApplied: ceilingApplied,
      quarantined: quarantined ?? this.quarantined,
      quarantineCorporateEvent: quarantineCorporateEvent,
      grossTargetPct: grossTargetPct,
      effectiveTargetPct: effectiveTargetPct,
      updatedAt: updatedAt,
    );
  }
}

/// Snapshot consolidado das notas de qualidade dos ativos em custódia ativa.
class CerradoGradesSnapshot {
  const CerradoGradesSnapshot({
    required this.hasPreferences,
    required this.defaultNeutralGrade,
    required this.items,
  });

  final bool hasPreferences;
  final int defaultNeutralGrade;
  final List<CerradoAssetGradeItem> items;
}
