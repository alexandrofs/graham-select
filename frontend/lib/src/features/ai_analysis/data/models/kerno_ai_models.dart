import '../../domain/entities/kerno_ai_diagnostic.dart';

/// Parsing defensivo do contrato `AiDiagnosticResponseDto` do backend.
/// Valores numéricos não finitos (`NaN`/`Infinity`) ou negativos em `R$` são
/// convertidos em estado seguro antes de chegar à UI.
abstract final class KernoAiDiagnosticModel {
  static KernoAiDiagnostic fromJson(Map<String, dynamic> json) {
    final blocksJson = _asMap(json['blocks']);
    final metricsJson = _asMap(json['localMetrics']);
    final usageJson = _asMap(json['usage']);

    final blocks = KernoAiBlocks(
      resumoExecutivo: _nonBlank(blocksJson?['resumoExecutivo']) ?? '',
      pontosFortes: _nonBlank(blocksJson?['pontosFortes']),
      alertasDeRiscoEConcentracao:
          _nonBlank(blocksJson?['alertasDeRiscoEConcentracao']),
      racionalDoPlanoDeAporte:
          _nonBlank(blocksJson?['racionalDoPlanoDeAporte']),
    );

    final metrics = metricsJson == null
        ? KernoAiLocalMetrics.empty
        : KernoAiLocalMetrics(
            totalNetWorthBrl: _nonNegative(metricsJson['totalNetWorthBrl']),
            assetCount: _toInt(metricsJson['assetCount']) ?? 0,
            weightedAverageGrade:
                _gradeOrNull(metricsJson['weightedAverageGrade']),
            quarantineValueBrl:
                _nonNegative(metricsJson['quarantineValueBrl']),
            zeroSales: metricsJson['zeroSales'] != false,
          );

    final usage = usageJson == null
        ? null
        : KernoAiUsage(
            dailyCallsUsed: _toInt(usageJson['dailyCallsUsed']) ?? 0,
            dailyLimit: _toInt(usageJson['dailyLimit']) ?? 0,
            monthlyCallsUsed: _toInt(usageJson['monthlyCallsUsed']) ?? 0,
            monthlyLimit: _toInt(usageJson['monthlyLimit']) ?? 0,
          );

    return KernoAiDiagnostic(
      diagnosticId: _toInt(json['diagnosticId']),
      source: json['source']?.toString() == 'LLM'
          ? KernoAiSource.llm
          : KernoAiSource.deterministicFallback,
      isCached: json['isCached'] == true,
      isFreeTier: json['isFreeTier'] == true,
      blocks: blocks,
      localMetrics: metrics,
      usage: usage,
      feedbackRating: KernoAiFeedbackRating.fromApi(json['feedbackRating']),
      generatedAt: DateTime.tryParse(json['generatedAt']?.toString() ?? ''),
    );
  }

  static Map<String, dynamic> feedbackPayload({
    required int diagnosticId,
    required KernoAiFeedbackRating rating,
  }) {
    return <String, dynamic>{
      'diagnosticId': diagnosticId,
      'rating': rating.apiValue,
    };
  }

  static Map<String, dynamic>? _asMap(Object? raw) {
    if (raw is Map) {
      return Map<String, dynamic>.from(raw);
    }
    return null;
  }

  static String? _nonBlank(Object? raw) {
    final value = raw?.toString().trim();
    if (value == null || value.isEmpty) {
      return null;
    }
    return value;
  }

  static double? _toDouble(Object? raw) {
    double? parsed;
    if (raw is num) {
      parsed = raw.toDouble();
    } else if (raw is String) {
      parsed = double.tryParse(raw.trim());
    }
    if (parsed == null || !parsed.isFinite) {
      return null;
    }
    return parsed;
  }

  static int? _toInt(Object? raw) {
    final parsed = _toDouble(raw);
    if (parsed == null) {
      return null;
    }
    return parsed.truncate();
  }

  static double _nonNegative(Object? raw) {
    final parsed = _toDouble(raw);
    if (parsed == null || parsed < 0) {
      return 0;
    }
    return parsed;
  }

  static double? _gradeOrNull(Object? raw) {
    final parsed = _toDouble(raw);
    if (parsed == null) {
      return null;
    }
    return parsed.clamp(0, 10).toDouble();
  }
}
