import '../../../cerrado_diagram/domain/entities/cerrado_macro_class.dart';

/// Texto padrão do rodapé regulatório quando a API não envia `cvmDisclaimer`.
const String kGpsDefaultCvmDisclaimer =
    'Simulação matemática meramente informativa, baseada nas metas e notas '
    'definidas por você. Não constitui recomendação de investimento, '
    'oferta ou solicitação de compra ou venda de ativos.';

/// Rótulo amigável para a chave de Macro Classe do backend (`ACOES_BR`, ...).
String gpsMacroClassLabel(String key) {
  switch (key) {
    case 'ACOES_BR':
      return CerradoMacroClass.acoesBr.label;
    case 'FIIS':
      return CerradoMacroClass.fiis.label;
    case 'RENDA_FIXA':
      return CerradoMacroClass.rendaFixa.label;
    case 'INTERNACIONAL':
      return CerradoMacroClass.internacional.label;
    case 'CRIPTO':
      return CerradoMacroClass.cripto.label;
    default:
      return key;
  }
}

class GpsLine {
  const GpsLine({
    required this.ticker,
    required this.macroClass,
    required this.qualityGrade,
    required this.quantity,
    required this.allocatedAmount,
    this.preContributionPct,
    this.effectiveTargetPct,
    this.postContributionPct,
    this.riskCeilingPct,
    this.lpa,
    this.vpa,
    this.intrinsicValue,
    this.grahamMarginPct,
    this.grahamStatus,
    this.grahamBonusApplied = false,
    this.grahamMultiplier,
  });

  final String ticker;
  final String macroClass;
  final int qualityGrade;
  final int quantity;
  final double allocatedAmount;
  final double? preContributionPct;
  final double? effectiveTargetPct;
  final double? postContributionPct;
  final double? riskCeilingPct;
  final double? lpa;
  final double? vpa;
  final double? intrinsicValue;
  final double? grahamMarginPct;
  final String? grahamStatus;
  final bool grahamBonusApplied;
  final double? grahamMultiplier;

  String get macroClassLabel => gpsMacroClassLabel(macroClass);

  /// Preço unitário derivado de `allocatedAmount / quantity` (quantity > 0).
  double? get unitPrice {
    if (quantity <= 0 || !allocatedAmount.isFinite) return null;
    final price = allocatedAmount / quantity;
    return price.isFinite ? price : null;
  }

  bool get isContinuousContribution => quantity == 0 && allocatedAmount > 0;

  /// LPA ou VPA não positivos tornam a fórmula de Graham inaplicável.
  bool get grahamFormulaInapplicable =>
      (lpa != null && lpa! <= 0) || (vpa != null && vpa! <= 0);
}

class GpsMacroClassSummary {
  const GpsMacroClassSummary({
    required this.macroClass,
    this.targetPct,
    this.currentValue,
    required this.allocatedAmount,
    this.preContributionPct,
    this.postContributionPct,
  });

  final String macroClass;
  final double? targetPct;
  final double? currentValue;
  final double allocatedAmount;
  final double? preContributionPct;
  final double? postContributionPct;

  String get label => gpsMacroClassLabel(macroClass);
}

class GpsSimulation {
  const GpsSimulation({
    required this.contributionAmount,
    this.currentPortfolioValue,
    this.projectedPortfolioValue,
    required this.totalAllocatedAmount,
    required this.unallocatedRiskProtectedBalance,
    required this.unallocatedEmptyClassBalance,
    required this.residualChangeBalance,
    required this.lines,
    required this.macroClassSummary,
    required this.upgradeRequired,
    required this.cvmDisclaimer,
  });

  final double contributionAmount;
  final double? currentPortfolioValue;
  final double? projectedPortfolioValue;
  final double totalAllocatedAmount;
  final double unallocatedRiskProtectedBalance;
  final double unallocatedEmptyClassBalance;
  final double residualChangeBalance;
  final List<GpsLine> lines;
  final List<GpsMacroClassSummary> macroClassSummary;
  final bool upgradeRequired;
  final String cvmDisclaimer;

  bool get hasRiskProtectedBalance => unallocatedRiskProtectedBalance > 0;
  bool get hasEmptyClassBalance => unallocatedEmptyClassBalance > 0;
  bool get hasResidualChange => residualChangeBalance > 0;
  bool get isEmptyAllocation => !upgradeRequired && lines.isEmpty;

  String get effectiveDisclaimer =>
      cvmDisclaimer.trim().isEmpty ? kGpsDefaultCvmDisclaimer : cvmDisclaimer;
}

/// Falhas de domínio da simulação do GPS.
sealed class GpsSimulationException implements Exception {
  const GpsSimulationException(this.message);
  final String message;

  @override
  String toString() => message;
}

/// HTTP 404: investidor ainda não configurou o Diagrama do Cerrado.
class GpsNoPreferencesException extends GpsSimulationException {
  const GpsNoPreferencesException([
    super.message =
        'Configure seu Diagrama do Cerrado para simular o aporte.',
  ]);
}

/// HTTP 400/422: valor rejeitado pela API.
class GpsValidationException extends GpsSimulationException {
  const GpsValidationException(super.message);
}

/// Falha de rede, 5xx ou resposta inesperada.
class GpsRequestException extends GpsSimulationException {
  const GpsRequestException([
    super.message = 'Não foi possível simular o aporte. Tente novamente.',
  ]);
}
