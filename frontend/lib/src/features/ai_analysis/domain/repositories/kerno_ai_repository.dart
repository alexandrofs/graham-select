import '../entities/kerno_ai_diagnostic.dart';

/// Contrato de repositório do Kerno AI.
abstract class KernoAiRepository {
  /// Retorna o diagnóstico em cache válido (< 24h) ou `null` em cache miss (HTTP 204).
  Future<KernoAiDiagnostic?> getCachedDiagnostic();

  /// Solicita um novo diagnóstico. Lança [KernoAiQuotaExceededException] em HTTP 429.
  Future<KernoAiDiagnostic> generateDiagnostic();

  /// Registra a avaliação 👍/👎 (`SM-5`) do diagnóstico.
  Future<void> submitFeedback({
    required int diagnosticId,
    required KernoAiFeedbackRating rating,
  });
}
