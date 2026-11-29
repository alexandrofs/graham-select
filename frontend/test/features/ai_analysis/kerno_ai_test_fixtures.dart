import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/features/ai_analysis/domain/entities/kerno_ai_diagnostic.dart';
import 'package:frontend/src/features/ai_analysis/domain/repositories/kerno_ai_repository.dart';

class FakeKernoAiSecureStorage extends Fake implements FlutterSecureStorage {
  final Map<String, String?> data = <String, String?>{};
  bool throwOnRead = false;

  @override
  Future<String?> read({
    required String key,
    AppleOptions? iOptions,
    AndroidOptions? aOptions,
    LinuxOptions? lOptions,
    WebOptions? webOptions,
    AppleOptions? mOptions,
    WindowsOptions? wOptions,
  }) async {
    if (throwOnRead) {
      throw Exception('read error');
    }
    return data[key];
  }

  @override
  Future<void> write({
    required String key,
    required String? value,
    AppleOptions? iOptions,
    AndroidOptions? aOptions,
    LinuxOptions? lOptions,
    WebOptions? webOptions,
    AppleOptions? mOptions,
    WindowsOptions? wOptions,
  }) async {
    data[key] = value;
  }
}

class StubKernoAiRepository implements KernoAiRepository {
  Future<KernoAiDiagnostic?> Function()? onGetCached;
  Future<KernoAiDiagnostic> Function()? onGenerate;
  Future<void> Function(int diagnosticId, KernoAiFeedbackRating rating)?
      onFeedback;
  int generateCalls = 0;
  final List<KernoAiFeedbackRating> feedbackCalls = <KernoAiFeedbackRating>[];

  @override
  Future<KernoAiDiagnostic?> getCachedDiagnostic() =>
      onGetCached?.call() ?? Future<KernoAiDiagnostic?>.value(null);

  @override
  Future<KernoAiDiagnostic> generateDiagnostic() {
    generateCalls++;
    return onGenerate!();
  }

  @override
  Future<void> submitFeedback({
    required int diagnosticId,
    required KernoAiFeedbackRating rating,
  }) {
    feedbackCalls.add(rating);
    return onFeedback?.call(diagnosticId, rating) ?? Future<void>.value();
  }
}

const KernoAiLocalMetrics kernoAiMetricsFixture = KernoAiLocalMetrics(
  totalNetWorthBrl: 420000,
  assetCount: 18,
  weightedAverageGrade: 8.1,
  quarantineValueBrl: 46200,
  zeroSales: true,
);

KernoAiDiagnostic llmDiagnosticFixture({
  int? diagnosticId = 10,
  bool isCached = true,
  KernoAiFeedbackRating? feedbackRating,
  int dailyUsed = 1,
}) {
  return KernoAiDiagnostic(
    diagnosticId: diagnosticId,
    source: KernoAiSource.llm,
    isCached: isCached,
    isFreeTier: false,
    blocks: const KernoAiBlocks(
      resumoExecutivo:
          'Aderência global de 91,6% às metas; Ações BR com desvio de -4,2%.',
      pontosFortes: 'BBAS3 e WEGE3 com nota 9 e margem de Graham de 28,0%.',
      alertasDeRiscoEConcentracao:
          'COGN3 e RENDA_FIXA_MANUAL_1 em quarentena somando 11,0%.',
      racionalDoPlanoDeAporte:
          'Próximos aportes priorizam ativos de nota 8–9 fora do setor elétrico.',
    ),
    localMetrics: kernoAiMetricsFixture,
    usage: KernoAiUsage(
      dailyCallsUsed: dailyUsed,
      dailyLimit: 5,
      monthlyCallsUsed: dailyUsed,
      monthlyLimit: 30,
    ),
    feedbackRating: feedbackRating,
    generatedAt: DateTime.utc(2026, 11, 21, 16, 42),
  );
}

KernoAiDiagnostic fallbackDiagnosticFixture() {
  return KernoAiDiagnostic(
    diagnosticId: null,
    source: KernoAiSource.deterministicFallback,
    isCached: false,
    isFreeTier: false,
    blocks: const KernoAiBlocks(
      resumoExecutivo: 'Análise quantitativa local: HHI 0,1200 (boa diversificação).',
      pontosFortes: 'Destaques qualitativos no snapshot: BBAS3 (peso 10,0%).',
      alertasDeRiscoEConcentracao: 'Nenhum alerta crítico de concentração.',
      racionalDoPlanoDeAporte: 'A macroclasse ACOES_BR apresenta o maior déficit.',
    ),
    localMetrics: kernoAiMetricsFixture,
    usage: const KernoAiUsage(
      dailyCallsUsed: 1,
      dailyLimit: 5,
      monthlyCallsUsed: 1,
      monthlyLimit: 30,
    ),
    feedbackRating: null,
    generatedAt: DateTime.utc(2026, 11, 21, 16, 42),
  );
}

KernoAiDiagnostic freeTierDiagnosticFixture() {
  return KernoAiDiagnostic(
    diagnosticId: null,
    source: KernoAiSource.deterministicFallback,
    isCached: false,
    isFreeTier: true,
    blocks: const KernoAiBlocks(
      resumoExecutivo: 'Desvio principal: Ações BR em 35,8% vs. meta 40,0%.',
    ),
    localMetrics: kernoAiMetricsFixture,
    usage: null,
    feedbackRating: null,
    generatedAt: DateTime.utc(2026, 11, 21, 16, 42),
  );
}
