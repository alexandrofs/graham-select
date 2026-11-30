import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/features/ai_analysis/domain/entities/kerno_ai_diagnostic.dart';
import 'package:frontend/src/features/ai_analysis/presentation/providers/kerno_ai_provider.dart';

import 'kerno_ai_test_fixtures.dart';

void main() {
  late StubKernoAiRepository repository;
  late FakeKernoAiSecureStorage storage;
  late KernoAiProvider provider;

  setUp(() {
    repository = StubKernoAiRepository();
    storage = FakeKernoAiSecureStorage();
    provider = KernoAiProvider(repository: repository, storage: storage);
  });

  tearDown(() => provider.dispose());

  test('load sem cache e sem aceite exibe aviso de primeiro uso e estado vazio', () async {
    await provider.load();

    expect(provider.status, KernoAiStatus.empty);
    expect(provider.needsFirstUseNotice, isTrue);
    expect(provider.canGenerate, isFalse);
  });

  test('acknowledgeFirstUse persiste kerno_ai_first_use_acknowledged em FlutterSecureStorage', () async {
    await provider.load();
    await provider.acknowledgeFirstUse();

    expect(storage.data[KernoAiProvider.firstUseStorageKey], 'true');
    expect(provider.needsFirstUseNotice, isFalse);
    expect(provider.canGenerate, isTrue);

    final reloaded = KernoAiProvider(repository: repository, storage: storage);
    await reloaded.load();
    expect(reloaded.firstUseAcknowledged, isTrue);
    reloaded.dispose();
  });

  test('falha de leitura do storage assume aviso pendente sem lançar exceção', () async {
    storage.throwOnRead = true;

    await provider.load();

    expect(provider.needsFirstUseNotice, isTrue);
    expect(provider.status, KernoAiStatus.empty);
  });

  test('load com cache hit expõe diagnóstico e feedback já registrado', () async {
    repository.onGetCached = () async =>
        llmDiagnosticFixture(feedbackRating: KernoAiFeedbackRating.useful);

    await provider.load();

    expect(provider.status, KernoAiStatus.loaded);
    expect(provider.diagnostic!.isCached, isTrue);
    expect(provider.feedbackSubmitted, isTrue);
  });

  test('generate é bloqueado até o aceite de primeiro uso', () async {
    repository.onGenerate = () async => llmDiagnosticFixture(isCached: false);
    await provider.load();

    await provider.generate();
    expect(repository.generateCalls, 0);

    await provider.acknowledgeFirstUse();
    await provider.generate();
    expect(repository.generateCalls, 1);
    expect(provider.status, KernoAiStatus.loaded);
  });

  test('generate com fallback determinístico mantém tela utilizável', () async {
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGenerate = () async => fallbackDiagnosticFixture();
    await provider.load();

    await provider.generate();

    expect(provider.status, KernoAiStatus.loaded);
    expect(provider.diagnostic!.isFallback, isTrue);
    expect(provider.errorMessage, isNull);
  });

  test('429 mantém último diagnóstico com aviso de cota esgotada', () async {
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGenerate = () async => throw KernoAiQuotaExceededException(
          message: 'Limite atingido (5/5).',
          latestDiagnostic: llmDiagnosticFixture(diagnosticId: 77, dailyUsed: 5),
        );
    await provider.load();

    await provider.generate();

    expect(provider.status, KernoAiStatus.loaded);
    expect(provider.isQuotaExhausted, isTrue);
    expect(provider.quotaMessage, contains('5/5'));
    expect(provider.diagnostic!.diagnosticId, 77);
    expect(provider.canGenerate, isFalse);
  });

  test('erro genérico sem diagnóstico prévio vai para estado de erro recuperável', () async {
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGenerate = () async => throw Exception('Erro de comunicação com o servidor.');
    await provider.load();

    await provider.generate();

    expect(provider.status, KernoAiStatus.error);
    expect(provider.errorMessage, 'Erro de comunicação com o servidor.');
    expect(provider.isBusy, isFalse);
  });

  test('erro genérico preserva diagnóstico prévio em estado loaded com errorMessage', () async {
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGetCached = () async => llmDiagnosticFixture(diagnosticId: 42);
    repository.onGenerate = () async => throw Exception('Timeout transitório de conexão.');
    await provider.load();

    expect(provider.status, KernoAiStatus.loaded);
    expect(provider.diagnostic, isNotNull);

    await provider.generate();

    expect(provider.status, KernoAiStatus.loaded);
    expect(provider.diagnostic, isNotNull);
    expect(provider.diagnostic!.diagnosticId, 42);
    expect(provider.errorMessage, 'Timeout transitório de conexão.');
    expect(provider.isBusy, isFalse);
  });

  test('submitFeedback atualiza o botão otimisticamente e confirma', () async {
    final completer = Completer<void>();
    repository.onGetCached = () async => llmDiagnosticFixture();
    repository.onFeedback = (id, rating) => completer.future;
    await provider.load();

    final future = provider.submitFeedback(KernoAiFeedbackRating.useful);
    expect(provider.diagnostic!.feedbackRating, KernoAiFeedbackRating.useful);
    expect(provider.isSubmittingFeedback, isTrue);

    completer.complete();
    await future;

    expect(provider.isSubmittingFeedback, isFalse);
    expect(provider.feedbackSubmitted, isTrue);
    expect(repository.feedbackCalls, <KernoAiFeedbackRating>[KernoAiFeedbackRating.useful]);
  });

  test('submitFeedback reverte o estado e exibe erro em falha', () async {
    repository.onGetCached = () async => llmDiagnosticFixture();
    repository.onFeedback = (id, rating) async => throw Exception('404');
    await provider.load();

    await provider.submitFeedback(KernoAiFeedbackRating.notUseful);

    expect(provider.diagnostic!.feedbackRating, isNull);
    expect(provider.feedbackErrorMessage, isNotNull);
  });

  test('submitFeedback é ignorado para diagnóstico sem diagnosticId (fallback)', () async {
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGenerate = () async => fallbackDiagnosticFixture();
    await provider.load();
    await provider.generate();

    await provider.submitFeedback(KernoAiFeedbackRating.useful);

    expect(repository.feedbackCalls, isEmpty);
  });

  test('reset limpa diagnóstico e estado de primeiro uso em memória', () async {
    repository.onGetCached = () async => llmDiagnosticFixture();
    await provider.load();

    provider.reset();

    expect(provider.status, KernoAiStatus.initial);
    expect(provider.diagnostic, isNull);
    expect(provider.firstUseLoaded, isFalse);
  });
}
