import '../../domain/entities/gps_simulation.dart';

/// Parse tolerante da resposta de `POST /api/v1/gps/simulate`
/// (BigDecimal chega como `num` ou `String`).
abstract final class GpsSimulationModel {
  static double? _num(Object? raw) {
    double? value;
    if (raw is num) {
      value = raw.toDouble();
    } else if (raw is String) {
      value = double.tryParse(raw.trim());
    }
    return (value != null && value.isFinite) ? value : null;
  }

  static int _int(Object? raw) => _num(raw)?.toInt() ?? 0;

  static bool _bool(Object? raw) =>
      raw is bool ? raw : raw?.toString().toLowerCase() == 'true';

  static String? _str(Object? raw) {
    final text = raw?.toString().trim();
    return (text == null || text.isEmpty) ? null : text;
  }

  static GpsLine lineFromJson(Map<String, dynamic> json) => GpsLine(
    ticker: _str(json['ticker']) ?? '—',
    macroClass: _str(json['macroClass']) ?? '',
    qualityGrade: _int(json['qualityGrade']),
    quantity: _int(json['quantity']),
    allocatedAmount: _num(json['allocatedAmount']) ?? 0,
    preContributionPct: _num(json['preContributionPct']),
    effectiveTargetPct: _num(json['effectiveTargetPct']),
    postContributionPct: _num(json['postContributionPct']),
    riskCeilingPct: _num(json['riskCeilingPct']),
    lpa: _num(json['lpa']),
    vpa: _num(json['vpa']),
    intrinsicValue: _num(json['intrinsicValue']),
    grahamMarginPct: _num(json['grahamMarginPct']),
    grahamStatus: _str(json['grahamStatus']),
    grahamBonusApplied: _bool(json['grahamBonusApplied']),
    grahamMultiplier: _num(json['grahamMultiplier']),
  );

  static GpsMacroClassSummary macroFromJson(Map<String, dynamic> json) =>
      GpsMacroClassSummary(
        macroClass: _str(json['macroClass']) ?? '',
        targetPct: _num(json['targetPct']),
        currentValue: _num(json['currentValue']),
        allocatedAmount: _num(json['allocatedAmount']) ?? 0,
        preContributionPct: _num(json['preContributionPct']),
        postContributionPct: _num(json['postContributionPct']),
      );

  static List<Map<String, dynamic>> _maps(Object? raw) {
    if (raw is! List) return const <Map<String, dynamic>>[];
    return raw
        .whereType<Map>()
        .map((e) => Map<String, dynamic>.from(e))
        .toList(growable: false);
  }

  static GpsSimulation fromJson(Map<String, dynamic> json) => GpsSimulation(
    contributionAmount: _num(json['contributionAmount']) ?? 0,
    currentPortfolioValue: _num(json['currentPortfolioValue']),
    projectedPortfolioValue: _num(json['projectedPortfolioValue']),
    totalAllocatedAmount: _num(json['totalAllocatedAmount']) ?? 0,
    unallocatedRiskProtectedBalance:
        _num(json['unallocatedRiskProtectedBalance']) ?? 0,
    unallocatedEmptyClassBalance:
        _num(json['unallocatedEmptyClassBalance']) ?? 0,
    residualChangeBalance: _num(json['residualChangeBalance']) ?? 0,
    lines: _maps(json['lines']).map(lineFromJson).toList(growable: false),
    macroClassSummary: _maps(
      json['macroClassSummary'],
    ).map(macroFromJson).toList(growable: false),
    upgradeRequired: _bool(json['upgradeRequired']),
    cvmDisclaimer: _str(json['cvmDisclaimer']) ?? '',
  );
}
