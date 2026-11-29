import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import '../../domain/entities/kerno_ai_diagnostic.dart';
import '../../domain/repositories/kerno_ai_repository.dart';

enum KernoAiStatus { initial, loading, empty, generating, loaded, error }

/// Estado reativo da Aba Kerno AI (`/kerno-ai`): cache 24h, geração sob demanda,
/// aviso de primeiro uso LGPD (Art. 9º) persistido em [FlutterSecureStorage],
/// feedback `SM-5` e degradação graciosa (fallback, Free, cota esgotada).
class KernoAiProvider extends ChangeNotifier {
  KernoAiProvider({
    required this.repository,
    FlutterSecureStorage? storage,
  }) : _storage = storage ?? const FlutterSecureStorage();

  static const String firstUseStorageKey = 'kerno_ai_first_use_acknowledged';

  final KernoAiRepository repository;
  final FlutterSecureStorage _storage;

  KernoAiStatus _status = KernoAiStatus.initial;
  KernoAiDiagnostic? _diagnostic;
  String? _errorMessage;
  String? _quotaMessage;
  bool _isQuotaExhausted = false;
  bool _firstUseAcknowledged = false;
  bool _firstUseLoaded = false;
  KernoAiFeedbackRating? _pendingFeedback;
  String? _feedbackErrorMessage;
  bool _feedbackSubmitted = false;
  bool _disposed = false;
  int _generation = 0;

  KernoAiStatus get status => _status;
  KernoAiDiagnostic? get diagnostic => _diagnostic;
  String? get errorMessage => _errorMessage;
  String? get quotaMessage => _quotaMessage;
  bool get isQuotaExhausted => _isQuotaExhausted;
  bool get firstUseAcknowledged => _firstUseAcknowledged;
  bool get firstUseLoaded => _firstUseLoaded;
  bool get needsFirstUseNotice => _firstUseLoaded && !_firstUseAcknowledged;
  KernoAiFeedbackRating? get pendingFeedback => _pendingFeedback;
  bool get isSubmittingFeedback => _pendingFeedback != null;
  String? get feedbackErrorMessage => _feedbackErrorMessage;
  bool get feedbackSubmitted => _feedbackSubmitted;
  bool get isBusy =>
      _status == KernoAiStatus.loading || _status == KernoAiStatus.generating;
  bool get canGenerate =>
      _firstUseAcknowledged && !isBusy && !_isQuotaExhausted;

  /// Carrega o aceite de primeiro uso e o diagnóstico em cache (GET 200/204).
  Future<void> load() async {
    final requestGeneration = ++_generation;
    _status = KernoAiStatus.loading;
    _errorMessage = null;
    _safeNotify();

    await _loadFirstUseAcknowledgement();
    if (_isStale(requestGeneration)) return;

    try {
      final cached = await repository.getCachedDiagnostic();
      if (_isStale(requestGeneration)) return;
      _diagnostic = cached;
      _feedbackSubmitted = cached?.feedbackRating != null;
      _isQuotaExhausted = cached?.usage?.isDailyExhausted ?? false;
      _status = cached == null ? KernoAiStatus.empty : KernoAiStatus.loaded;
    } catch (e, stackTrace) {
      debugPrint('[KernoAiProvider] ERROR on load: $e\n$stackTrace');
      if (_isStale(requestGeneration)) return;
      _errorMessage = _formatError(e);
      _status = KernoAiStatus.error;
    }
    _safeNotify();
  }

  /// Persiste a confirmação do aviso LGPD/ZDR de primeiro uso.
  Future<void> acknowledgeFirstUse() async {
    _firstUseAcknowledged = true;
    _firstUseLoaded = true;
    _safeNotify();
    try {
      await _storage.write(key: firstUseStorageKey, value: 'true');
    } catch (e, stackTrace) {
      debugPrint(
        '[KernoAiProvider] ERROR persisting first-use acknowledgement: $e\n$stackTrace',
      );
    }
  }

  /// Solicita um novo diagnóstico (POST). Nunca deixa a tela em erro fatal:
  /// 429 mantém o último diagnóstico com aviso de cota e falhas preservam o
  /// diagnóstico anterior quando existente.
  Future<void> generate() async {
    if (!_firstUseAcknowledged || isBusy) {
      return;
    }
    final requestGeneration = ++_generation;
    final previous = _diagnostic;
    _status = KernoAiStatus.generating;
    _errorMessage = null;
    _quotaMessage = null;
    _feedbackErrorMessage = null;
    _safeNotify();

    try {
      final result = await repository.generateDiagnostic();
      if (_isStale(requestGeneration)) return;
      _diagnostic = result;
      _feedbackSubmitted = result.feedbackRating != null;
      _isQuotaExhausted = result.usage?.isDailyExhausted ?? false;
      _status = KernoAiStatus.loaded;
    } on KernoAiQuotaExceededException catch (e, stackTrace) {
      debugPrint('[KernoAiProvider] WARN quota exceeded: $e\n$stackTrace');
      if (_isStale(requestGeneration)) return;
      _isQuotaExhausted = true;
      _quotaMessage = e.message;
      _diagnostic = e.latestDiagnostic ?? previous;
      _feedbackSubmitted = _diagnostic?.feedbackRating != null;
      _status = _diagnostic == null ? KernoAiStatus.empty : KernoAiStatus.loaded;
    } catch (e, stackTrace) {
      debugPrint('[KernoAiProvider] ERROR on generate: $e\n$stackTrace');
      if (_isStale(requestGeneration)) return;
      _errorMessage = _formatError(e);
      _diagnostic = previous;
      _status = previous == null ? KernoAiStatus.error : KernoAiStatus.loaded;
    }
    _safeNotify();
  }

  /// Registra 👍/👎 (`SM-5`) com atualização otimista do botão.
  Future<void> submitFeedback(KernoAiFeedbackRating rating) async {
    final current = _diagnostic;
    final diagnosticId = current?.diagnosticId;
    if (current == null || diagnosticId == null || isSubmittingFeedback) {
      return;
    }
    if (current.feedbackRating == rating) {
      return;
    }
    final previousRating = current.feedbackRating;
    _pendingFeedback = rating;
    _feedbackErrorMessage = null;
    _diagnostic = current.copyWith(feedbackRating: rating);
    _safeNotify();

    try {
      await repository.submitFeedback(
        diagnosticId: diagnosticId,
        rating: rating,
      );
      if (_disposed) return;
      _feedbackSubmitted = true;
    } catch (e, stackTrace) {
      debugPrint('[KernoAiProvider] ERROR on submitFeedback: $e\n$stackTrace');
      if (_disposed) return;
      if (_diagnostic?.diagnosticId == diagnosticId) {
        _diagnostic = KernoAiDiagnostic(
          diagnosticId: current.diagnosticId,
          source: current.source,
          isCached: current.isCached,
          isFreeTier: current.isFreeTier,
          blocks: current.blocks,
          localMetrics: current.localMetrics,
          usage: current.usage,
          feedbackRating: previousRating,
          generatedAt: current.generatedAt,
        );
      }
      _feedbackErrorMessage =
          'Não foi possível registrar sua avaliação. Tente novamente.';
    } finally {
      _pendingFeedback = null;
      _safeNotify();
    }
  }

  /// Limpa o estado em memória (ex.: troca de usuário autenticado).
  void reset() {
    _generation++;
    _status = KernoAiStatus.initial;
    _diagnostic = null;
    _errorMessage = null;
    _quotaMessage = null;
    _isQuotaExhausted = false;
    _firstUseAcknowledged = false;
    _firstUseLoaded = false;
    _pendingFeedback = null;
    _feedbackErrorMessage = null;
    _feedbackSubmitted = false;
    _safeNotify();
  }

  Future<void> _loadFirstUseAcknowledgement() async {
    try {
      final raw = await _storage.read(key: firstUseStorageKey);
      _firstUseAcknowledged = raw?.trim().toLowerCase() == 'true';
    } catch (e, stackTrace) {
      debugPrint(
        '[KernoAiProvider] ERROR reading first-use acknowledgement: $e\n$stackTrace',
      );
      _firstUseAcknowledged = false;
    }
    _firstUseLoaded = true;
  }

  bool _isStale(int requestGeneration) =>
      _disposed || requestGeneration != _generation;

  String _formatError(Object error) {
    final text = error.toString().replaceFirst('Exception: ', '').trim();
    return text.isEmpty
        ? 'Não foi possível carregar o Kerno AI no momento.'
        : text;
  }

  void _safeNotify() {
    if (!_disposed) {
      notifyListeners();
    }
  }

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }
}
