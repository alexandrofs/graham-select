/// Origem do diagnóstico do Kerno AI.
enum KernoAiSource { llm, deterministicFallback }

/// Avaliação de satisfação do usuário (`SM-5`).
enum KernoAiFeedbackRating {
  useful('USEFUL'),
  notUseful('NOT_USEFUL');

  const KernoAiFeedbackRating(this.apiValue);

  final String apiValue;

  static KernoAiFeedbackRating? fromApi(Object? raw) {
    final normalized = raw?.toString().trim().toUpperCase();
    for (final rating in KernoAiFeedbackRating.values) {
      if (rating.apiValue == normalized) {
        return rating;
      }
    }
    return null;
  }
}

/// Os 4 blocos narrativos do diagnóstico (apenas %, notas e tickers).
/// Na camada Free pós-trial somente [resumoExecutivo] é preenchido.
class KernoAiBlocks {
  const KernoAiBlocks({
    required this.resumoExecutivo,
    this.pontosFortes,
    this.alertasDeRiscoEConcentracao,
    this.racionalDoPlanoDeAporte,
  });

  final String resumoExecutivo;
  final String? pontosFortes;
  final String? alertasDeRiscoEConcentracao;
  final String? racionalDoPlanoDeAporte;
}

/// Métricas locais determinísticas em `R$` (nunca enviadas ao LLM), exibidas
/// apenas como badges e sempre sujeitas ao Modo Privacidade.
class KernoAiLocalMetrics {
  const KernoAiLocalMetrics({
    required this.totalNetWorthBrl,
    required this.assetCount,
    required this.weightedAverageGrade,
    required this.quarantineValueBrl,
    required this.zeroSales,
  });

  static const KernoAiLocalMetrics empty = KernoAiLocalMetrics(
    totalNetWorthBrl: 0,
    assetCount: 0,
    weightedAverageGrade: null,
    quarantineValueBrl: 0,
    zeroSales: true,
  );

  final double totalNetWorthBrl;
  final int assetCount;
  final double? weightedAverageGrade;
  final double quarantineValueBrl;
  final bool zeroSales;
}

/// Consumo da cota FinOps diária/mensal do Kerno AI.
class KernoAiUsage {
  const KernoAiUsage({
    required this.dailyCallsUsed,
    required this.dailyLimit,
    required this.monthlyCallsUsed,
    required this.monthlyLimit,
  });

  final int dailyCallsUsed;
  final int dailyLimit;
  final int monthlyCallsUsed;
  final int monthlyLimit;

  bool get isDailyExhausted => dailyLimit > 0 && dailyCallsUsed >= dailyLimit;
  bool get isMonthlyExhausted => monthlyLimit > 0 && monthlyCallsUsed >= monthlyLimit;
  bool get isQuotaExhausted => isDailyExhausted || isMonthlyExhausted;
}

/// Diagnóstico híbrido do Kerno AI (narrativa percentual + métricas locais).
class KernoAiDiagnostic {
  const KernoAiDiagnostic({
    required this.diagnosticId,
    required this.source,
    required this.isCached,
    required this.isFreeTier,
    required this.blocks,
    required this.localMetrics,
    required this.usage,
    required this.feedbackRating,
    required this.generatedAt,
  });

  final int? diagnosticId;
  final KernoAiSource source;
  final bool isCached;
  final bool isFreeTier;
  final KernoAiBlocks blocks;
  final KernoAiLocalMetrics localMetrics;
  final KernoAiUsage? usage;
  final KernoAiFeedbackRating? feedbackRating;
  final DateTime? generatedAt;

  bool get isFallback => source == KernoAiSource.deterministicFallback;

  /// Feedback só é possível para diagnósticos persistidos (com `diagnosticId`).
  bool get canReceiveFeedback => diagnosticId != null && !isFreeTier;

  KernoAiDiagnostic copyWith({KernoAiFeedbackRating? feedbackRating}) {
    return KernoAiDiagnostic(
      diagnosticId: diagnosticId,
      source: source,
      isCached: isCached,
      isFreeTier: isFreeTier,
      blocks: blocks,
      localMetrics: localMetrics,
      usage: usage,
      feedbackRating: feedbackRating ?? this.feedbackRating,
      generatedAt: generatedAt,
    );
  }
}

/// Cota diária esgotada (HTTP 429), carregando o último diagnóstico em cache.
class KernoAiQuotaExceededException implements Exception {
  const KernoAiQuotaExceededException({
    required this.message,
    this.latestDiagnostic,
  });

  final String message;
  final KernoAiDiagnostic? latestDiagnostic;

  @override
  String toString() => message;
}
