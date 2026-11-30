import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/security/privacy_provider.dart';
import 'package:frontend/src/core/theme/app_theme.dart';
import 'package:frontend/src/features/ai_analysis/domain/entities/kerno_ai_diagnostic.dart';
import 'package:frontend/src/features/ai_analysis/presentation/pages/kerno_ai_page.dart';
import 'package:frontend/src/features/ai_analysis/presentation/providers/kerno_ai_provider.dart';
import 'package:frontend/src/features/ai_analysis/presentation/widgets/kerno_ai_diagnostic_card.dart';
import 'package:frontend/src/features/ai_analysis/presentation/widgets/kerno_ai_paywall_card.dart';
import 'package:provider/provider.dart';

import 'kerno_ai_test_fixtures.dart';

Widget _wrap({
  required KernoAiProvider provider,
  required PrivacyProvider privacy,
  double textScale = 1.0,
}) {
  return MultiProvider(
    providers: [
      ChangeNotifierProvider<KernoAiProvider>.value(value: provider),
      ChangeNotifierProvider<PrivacyProvider>.value(value: privacy),
    ],
    child: MaterialApp(
      theme: AppTheme.lightTheme,
      builder: (context, child) => MediaQuery(
        data: MediaQuery.of(context).copyWith(textScaler: TextScaler.linear(textScale)),
        child: child!,
      ),
      home: const Scaffold(body: KernoAiPage()),
    ),
  );
}

void main() {
  late StubKernoAiRepository repository;
  late FakeKernoAiSecureStorage storage;
  late KernoAiProvider provider;
  late PrivacyProvider privacy;

  setUp(() {
    repository = StubKernoAiRepository();
    storage = FakeKernoAiSecureStorage();
    provider = KernoAiProvider(repository: repository, storage: storage);
    privacy = PrivacyProvider(storage: FakeKernoAiSecureStorage());
  });

  tearDown(() {
    provider.dispose();
    privacy.dispose();
  });

  void useTallViewport(WidgetTester tester, {Size size = const Size(400, 2400)}) {
    tester.view.physicalSize = size;
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
  }

  testWidgets('renderiza os 4 cartões híbridos com badges locais em R\$ e narrativa %',
      (tester) async {
    useTallViewport(tester);
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGetCached = () async => llmDiagnosticFixture();

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();

    expect(find.byType(KernoAiDiagnosticCard), findsNWidgets(4));
    expect(find.text('1. Resumo Executivo'), findsOneWidget);
    expect(find.text('2. Pontos Fortes'), findsOneWidget);
    expect(find.text('3. Alertas de Risco e Concentração'), findsOneWidget);
    expect(find.text('4. Racional do Plano de Aporte'), findsOneWidget);
    expect(find.textContaining('420.000,00'), findsOneWidget);
    expect(find.textContaining('18 ativos'), findsOneWidget);
    expect(find.text('Nota Média Pond.: 8,1/10'), findsOneWidget);
    expect(find.textContaining('46.200,00'), findsOneWidget);
    expect(find.text('GPS: Zero Vendas'), findsOneWidget);
    expect(find.textContaining('91,6%'), findsOneWidget);
    expect(find.text('Cota: 1/5 hoje · Cache 24h'), findsOneWidget);
    expect(find.textContaining('CVM 19/20'), findsOneWidget);
    expect(find.textContaining('Google Gemini'), findsOneWidget);
    expect(find.textContaining('Sanitizador LGPD'), findsOneWidget);
    expect(find.byKey(const Key('kerno_ai_regenerate')), findsOneWidget);
    expect(find.byKey(const Key('kerno_ai_first_use_notice')), findsNothing);
  });

  testWidgets('Modo Privacidade mascara R\$ com semântica acessível e preserva narrativa %',
      (tester) async {
    useTallViewport(tester);
    final handle = tester.ensureSemantics();
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGetCached = () async => llmDiagnosticFixture();
    await privacy.setPrivacyMode(true);

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();

    expect(find.textContaining('420.000,00'), findsNothing);
    expect(find.textContaining('46.200,00'), findsNothing);
    expect(find.text('${PrivacyProvider.maskedCurrencyValue} · 18 ativos'), findsOneWidget);
    expect(find.text('Quarentena: ${PrivacyProvider.maskedCurrencyValue}'), findsOneWidget);
    expect(
      find.bySemanticsLabel(RegExp(PrivacyProvider.maskedSemanticsLabel)),
      findsWidgets,
    );
    expect(find.bySemanticsLabel(RegExp(r'420')), findsNothing);
    expect(find.textContaining('91,6%'), findsOneWidget);
    handle.dispose();
  });

  testWidgets('primeiro uso exibe aviso LGPD Art. 9º e persiste confirmação', (tester) async {
    useTallViewport(tester);

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('kerno_ai_first_use_notice')), findsOneWidget);
    expect(find.textContaining('Zero Data Retention'), findsOneWidget);
    expect(find.textContaining('Art. 9º'), findsOneWidget);
    final generateButton = tester.widget<ButtonStyleButton>(
      find.byKey(const Key('kerno_ai_generate')),
    );
    expect(generateButton.onPressed, isNull);

    await tester.tap(find.byKey(const Key('kerno_ai_first_use_acknowledge')));
    await tester.pumpAndSettle();

    expect(storage.data[KernoAiProvider.firstUseStorageKey], 'true');
    expect(find.byKey(const Key('kerno_ai_first_use_notice')), findsNothing);
  });

  testWidgets('cache miss exibe botão Gerar Diagnóstico que dispara POST', (tester) async {
    useTallViewport(tester);
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGenerate = () async => llmDiagnosticFixture(isCached: false);

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('kerno_ai_empty_state')), findsOneWidget);
    await tester.tap(find.byKey(const Key('kerno_ai_generate')));
    await tester.pumpAndSettle();

    expect(repository.generateCalls, 1);
    expect(find.byType(KernoAiDiagnosticCard), findsNWidgets(4));
  });

  testWidgets('feedback 👍/👎 tem área de toque >= 48dp e atualiza o estado do botão',
      (tester) async {
    useTallViewport(tester);
    final handle = tester.ensureSemantics();
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGetCached = () async => llmDiagnosticFixture();

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();

    final usefulFinder = find.byKey(const Key('kerno_ai_feedback_useful'));
    final notUsefulFinder = find.byKey(const Key('kerno_ai_feedback_not_useful'));
    for (final finder in <Finder>[usefulFinder, notUsefulFinder]) {
      final size = tester.getSize(finder);
      expect(size.width, greaterThanOrEqualTo(48.0));
      expect(size.height, greaterThanOrEqualTo(48.0));
    }
    expect(find.text('Este diagnóstico foi útil?'), findsOneWidget);

    await tester.tap(usefulFinder);
    await tester.pumpAndSettle();

    expect(repository.feedbackCalls, <KernoAiFeedbackRating>[KernoAiFeedbackRating.useful]);
    expect(find.text('Obrigado pela avaliação!'), findsOneWidget);
    expect(
      tester.getSemantics(usefulFinder),
      matchesSemantics(
        label: 'Diagnóstico útil',
        isButton: true,
        hasEnabledState: true,
        isEnabled: true,
        hasSelectedState: true,
        isSelected: true,
      ),
    );
    handle.dispose();
  });

  testWidgets('fallback determinístico (timeout > 15s) exibe banner não-bloqueante sem feedback',
      (tester) async {
    useTallViewport(tester);
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGenerate = () async => fallbackDiagnosticFixture();

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('kerno_ai_generate')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('kerno_ai_fallback_banner')), findsOneWidget);
    expect(find.textContaining('cota diária não foi consumida'), findsOneWidget);
    expect(find.text('Modo Determinístico'), findsOneWidget);
    expect(find.text('1. Resumo Executivo (Motor Determinístico)'), findsOneWidget);
    expect(find.byType(KernoAiDiagnosticCard), findsNWidgets(4));
    expect(find.textContaining('aritmética decimal estrita'), findsOneWidget);
    expect(find.byKey(const Key('kerno_ai_feedback_useful')), findsNothing);
  });

  testWidgets('camada Free pós-trial exibe Bloco 1 + KernoAiPaywallCard', (tester) async {
    useTallViewport(tester);
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGenerate = () async => freeTierDiagnosticFixture();

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('kerno_ai_generate')));
    await tester.pumpAndSettle();

    expect(find.byType(KernoAiDiagnosticCard), findsOneWidget);
    expect(find.byType(KernoAiPaywallCard), findsOneWidget);
    expect(find.text('Fazer Upgrade para Kerno Pro'), findsOneWidget);
    expect(find.byKey(const Key('kerno_ai_free_banner')), findsOneWidget);
    expect(find.text('2. Pontos Fortes'), findsNothing);
    expect(find.byKey(const Key('kerno_ai_feedback_useful')), findsNothing);
    expect(find.byKey(const Key('kerno_ai_regenerate')), findsOneWidget);
  });

  testWidgets('cota esgotada (429) renderiza último diagnóstico com badge sem quebrar a tela',
      (tester) async {
    useTallViewport(tester);
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGenerate = () async => throw KernoAiQuotaExceededException(
          message: 'Limite de análises de IA atingido (5/5 diário).',
          latestDiagnostic: llmDiagnosticFixture(diagnosticId: 77, dailyUsed: 5),
        );

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('kerno_ai_generate')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('kerno_ai_quota_badge')), findsOneWidget);
    expect(find.byKey(const Key('kerno_ai_quota_banner')), findsOneWidget);
    expect(find.byType(KernoAiDiagnosticCard), findsNWidgets(4));
    expect(find.byKey(const Key('kerno_ai_regenerate')), findsNothing);
  });

  testWidgets('textScaler 2.0x reflui verticalmente sem overflow nem ellipsis', (tester) async {
    useTallViewport(tester, size: const Size(360, 6000));
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGetCached = () async => llmDiagnosticFixture();

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy, textScale: 2.0));
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(find.byType(KernoAiDiagnosticCard), findsNWidgets(4));
    final texts = tester.widgetList<Text>(
      find.descendant(of: find.byType(KernoAiDiagnosticCard), matching: find.byType(Text)),
    );
    for (final text in texts) {
      expect(text.overflow, isNot(TextOverflow.ellipsis));
      expect(text.style?.overflow, isNot(TextOverflow.ellipsis));
    }
    expect(find.textContaining('420.000,00'), findsOneWidget);
  });

  testWidgets('sem KernoAiProvider na árvore exibe card introdutório estático', (tester) async {
    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.lightTheme,
      home: const Scaffold(body: KernoAiPage()),
    ));
    await tester.pumpAndSettle();

    expect(find.text('Diagnóstico de Carteira'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('toque no botão de regenerar dispara nova geração', (tester) async {
    useTallViewport(tester);
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    repository.onGetCached = () async => llmDiagnosticFixture();
    repository.onGenerate = () async => llmDiagnosticFixture();

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();

    final regenerateFinder = find.byKey(const Key('kerno_ai_regenerate'));
    expect(regenerateFinder, findsOneWidget);
    await tester.tap(regenerateFinder);
    await tester.pumpAndSettle();

    expect(repository.generateCalls, 1);
  });

  testWidgets('falha no carregamento inicial renderiza card de erro com retry funcional', (tester) async {
    useTallViewport(tester);
    storage.data[KernoAiProvider.firstUseStorageKey] = 'true';
    var shouldFail = true;
    repository.onGetCached = () async {
      if (shouldFail) {
        throw Exception('Erro de rede ao buscar cache.');
      }
      return llmDiagnosticFixture();
    };

    await tester.pumpWidget(_wrap(provider: provider, privacy: privacy));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('kerno_ai_error_state')), findsOneWidget);
    expect(find.textContaining('Erro de rede ao buscar cache.'), findsOneWidget);

    shouldFail = false;
    await tester.tap(find.text('Tentar novamente'));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('kerno_ai_error_state')), findsNothing);
    expect(find.byType(KernoAiDiagnosticCard), findsNWidgets(4));
  });
}
