import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/api/api_client.dart';
import 'package:frontend/src/core/security/privacy_provider.dart';
import 'package:frontend/src/core/theme/app_theme.dart';
import 'package:frontend/src/features/gps_aporte/data/datasources/gps_remote_data_source.dart';
import 'package:frontend/src/features/gps_aporte/data/models/gps_simulation_models.dart';
import 'package:frontend/src/features/gps_aporte/domain/entities/gps_simulation.dart';
import 'package:frontend/src/features/gps_aporte/domain/repositories/gps_repository.dart';
import 'package:frontend/src/features/gps_aporte/domain/services/contribution_amount_parser.dart';
import 'package:frontend/src/features/gps_aporte/presentation/pages/gps_aporte_page.dart';
import 'package:frontend/src/features/gps_aporte/presentation/providers/gps_aporte_provider.dart';
import 'package:provider/provider.dart';

class _FakeApiClient extends Fake implements ApiClient {
  Future<Response> Function(String path, dynamic data)? onPost;

  @override
  Future<Response> post(
    String path, {
    dynamic data,
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) => onPost!(path, data);
}

class _StubRepo implements GpsRepository {
  Future<GpsSimulation> Function(double amount)? handler;
  final List<double> calls = <double>[];

  @override
  Future<GpsSimulation> simulate(double amount) {
    calls.add(amount);
    return handler!(amount);
  }
}

Map<String, dynamic> _lineJson({
  String ticker = 'ITSA4',
  Object? lpa = '1.50',
  Object? vpa = 10,
  bool bonus = false,
  int quantity = 10,
}) => <String, dynamic>{
  'ticker': ticker,
  'macroClass': 'ACOES_BR',
  'qualityGrade': 8,
  'quantity': quantity,
  'allocatedAmount': '1000.00',
  'preContributionPct': '10.00',
  'effectiveTargetPct': 15,
  'postContributionPct': '12.50',
  'riskCeilingPct': 10,
  'lpa': lpa,
  'vpa': vpa,
  'intrinsicValue': '18.37',
  'grahamMarginPct': '22.10',
  'grahamStatus': 'DADOS_DESATUALIZADOS',
  'grahamBonusApplied': bonus,
  'grahamMultiplier': bonus ? '1.30' : '1.00',
};

Map<String, dynamic> _responseJson({
  List<Map<String, dynamic>>? lines,
  bool upgrade = false,
  Object? protectedBalance = 0,
  String disclaimer = 'Aviso CVM da API.',
}) => <String, dynamic>{
  'contributionAmount': '1500.00',
  'currentPortfolioValue': 10000,
  'projectedPortfolioValue': '11500.00',
  'totalAllocatedAmount': '1400.00',
  'unallocatedRiskProtectedBalance': protectedBalance,
  'unallocatedEmptyClassBalance': 0,
  'residualChangeBalance': '0.00',
  'lines': lines ?? <Map<String, dynamic>>[_lineJson(bonus: true), _lineJson(ticker: 'BBAS3', quantity: 0)],
  'macroClassSummary': <Map<String, dynamic>>[
    <String, dynamic>{
      'macroClass': 'ACOES_BR',
      'targetPct': 40,
      'currentValue': 4000,
      'allocatedAmount': '1400.00',
      'preContributionPct': '40.00',
      'postContributionPct': '41.00',
    },
  ],
  'upgradeRequired': upgrade,
  'cvmDisclaimer': disclaimer,
};

GpsSimulation _sim({
  List<Map<String, dynamic>>? lines,
  bool upgrade = false,
  Object? protectedBalance = 0,
  String disclaimer = 'Aviso CVM da API.',
}) => GpsSimulationModel.fromJson(
  _responseJson(
    lines: lines,
    upgrade: upgrade,
    protectedBalance: protectedBalance,
    disclaimer: disclaimer,
  ),
);

Future<void> _pump(
  WidgetTester tester,
  GpsAporteProvider provider, {
  PrivacyProvider? privacy,
  Size size = const Size(420, 1600),
}) async {
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    MultiProvider(
      providers: <ChangeNotifierProvider<ChangeNotifier>>[
        ChangeNotifierProvider<GpsAporteProvider>.value(value: provider),
        if (privacy != null)
          ChangeNotifierProvider<PrivacyProvider>.value(value: privacy),
      ],
      child: MaterialApp(theme: AppTheme.lightTheme, home: const GpsAportePage()),
    ),
  );
  await tester.pumpAndSettle();
}

Future<void> _typeAndCalculate(WidgetTester tester, String digits) async {
  await tester.enterText(find.byKey(const Key('gps_input_currency')), digits);
  await tester.pump();
  await tester.tap(find.byKey(const Key('gps_calculate_button')));
  await tester.pumpAndSettle();
}

void main() {
  group('ContributionAmountParser', () {
    test('valida > 0 e até 2 casas', () {
      expect(ContributionAmountParser.parse('1.500,25'), 1500.25);
      expect(ContributionAmountParser.parse('R\$ 1.500,00'), 1500.0);
      expect(ContributionAmountParser.parse('1500.5'), 1500.5);
      expect(ContributionAmountParser.parse(''), isNull);
      expect(ContributionAmountParser.parse('0,00'), isNull);
      expect(ContributionAmountParser.parse('10,123'), isNull);
      expect(ContributionAmountParser.parse('abc'), isNull);
      expect(ContributionAmountParser.parse('-5,00'), isNull);
    });

    test('fromDigits converte centavos', () {
      expect(ContributionAmountParser.fromDigits('150000'), 1500.0);
      expect(ContributionAmountParser.fromDigits(''), 0);
      expect(ContributionAmountParser.isValid(double.infinity), isFalse);
    });
  });

  group('GpsSimulationModel', () {
    test('lê num e String, derive preço unitário e flags', () {
      final sim = _sim();
      expect(sim.contributionAmount, 1500.0);
      expect(sim.lines.first.allocatedAmount, 1000.0);
      expect(sim.lines.first.unitPrice, 100.0);
      expect(sim.lines.first.grahamBonusApplied, isTrue);
      expect(sim.lines[1].unitPrice, isNull);
      expect(sim.lines[1].isContinuousContribution, isTrue);
      expect(sim.macroClassSummary.single.label, 'Ações BR');
    });

    test('valores inválidos viram null e LPA <= 0 marca inaplicável', () {
      final sim = _sim(
        lines: <Map<String, dynamic>>[_lineJson(lpa: 'NaN', vpa: -1)],
      );
      expect(sim.lines.single.lpa, isNull);
      expect(sim.lines.single.grahamFormulaInapplicable, isTrue);
    });

    test('disclaimer vazio usa texto padrão', () {
      expect(_sim(disclaimer: ' ').effectiveDisclaimer, kGpsDefaultCvmDisclaimer);
    });
  });

  group('GpsRemoteDataSource', () {
    late _FakeApiClient api;
    late GpsRemoteDataSource ds;
    setUp(() {
      api = _FakeApiClient();
      ds = GpsRemoteDataSource(apiClient: api);
    });

    Response resp(int status, Object? data) => Response(
      requestOptions: RequestOptions(path: GpsRemoteDataSource.simulatePath),
      statusCode: status,
      data: data,
    );

    test('POST com amount e parse 200', () async {
      api.onPost = (path, data) async {
        expect(path, '/api/v1/gps/simulate');
        expect(data, <String, dynamic>{'amount': 1500.0});
        return resp(200, _responseJson());
      };
      final sim = await ds.simulate(1500);
      expect(sim.lines, hasLength(2));
    });

    test('404 vira GpsNoPreferencesException', () async {
      api.onPost = (_, _) async => throw DioException(
        requestOptions: RequestOptions(path: ''),
        response: resp(404, null),
      );
      await expectLater(ds.simulate(1), throwsA(isA<GpsNoPreferencesException>()));
    });

    test('422 expõe detail do ProblemDetail', () async {
      api.onPost = (_, _) async => throw DioException(
        requestOptions: RequestOptions(path: ''),
        response: resp(422, <String, dynamic>{'detail': 'Valor muito alto'}),
      );
      await expectLater(
        ds.simulate(1),
        throwsA(
          isA<GpsValidationException>().having((e) => e.message, 'message', 'Valor muito alto'),
        ),
      );
    });

    test('5xx e falha de rede viram GpsRequestException', () async {
      api.onPost = (_, _) async => throw DioException(
        requestOptions: RequestOptions(path: ''),
        response: resp(500, '{"detail":"boom"}'),
      );
      await expectLater(
        ds.simulate(1),
        throwsA(
          isA<GpsRequestException>().having(
            (e) => e.message,
            'message',
            isNot(contains('boom')),
          ),
        ),
      );
      api.onPost = (_, _) async =>
          throw DioException(requestOptions: RequestOptions(path: ''));
      await expectLater(ds.simulate(1), throwsA(isA<GpsRequestException>()));
    });
  });

  group('GpsAporteProvider', () {
    test('não simula sem valor válido; simula e reseta', () async {
      final repo = _StubRepo()..handler = (_) async => _sim();
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);

      expect(provider.canSimulate, isFalse);
      await provider.simulate();
      expect(repo.calls, isEmpty);

      provider.amountInput.setAmount(1500);
      expect(provider.canSimulate, isTrue);
      await provider.simulate();
      expect(repo.calls, <double>[1500]);
      expect(provider.status, GpsAporteStatus.loaded);
      expect(provider.announcement, contains('2 ativos'));

      provider.reset();
      expect(provider.status, GpsAporteStatus.initial);
      expect(provider.simulation, isNull);
      expect(provider.amountInput.amount, isNull);
    });

    test('resposta tardia após reset é descartada', () async {
      final completer = Completer<GpsSimulation>();
      final repo = _StubRepo()..handler = (_) => completer.future;
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      provider.amountInput.setAmount(100);
      final future = provider.simulate();
      expect(provider.status, GpsAporteStatus.loading);
      provider.reset();
      completer.complete(_sim());
      await future;
      expect(provider.status, GpsAporteStatus.initial);
      expect(provider.simulation, isNull);
    });

    test('editar o valor limpa resultado e erro anteriores', () async {
      final repo = _StubRepo()..handler = (_) async => _sim();
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      provider.amountInput.setAmount(1500);
      await provider.simulate();
      expect(provider.status, GpsAporteStatus.loaded);

      provider.amountInput.setAmount(2000);
      expect(provider.status, GpsAporteStatus.initial);
      expect(provider.simulation, isNull);

      repo.handler = (_) async => throw const GpsRequestException();
      await provider.simulate();
      expect(provider.status, GpsAporteStatus.error);
      provider.amountInput.setAmount(2100);
      expect(provider.status, GpsAporteStatus.initial);
      expect(provider.errorMessage, isNull);
    });

    test('mapeia tipos de erro', () async {
      final repo = _StubRepo();
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      provider.amountInput.setAmount(10);

      repo.handler = (_) async => throw const GpsNoPreferencesException();
      await provider.simulate();
      expect(provider.errorKind, GpsAporteErrorKind.noPreferences);

      repo.handler = (_) async => throw const GpsValidationException('ruim');
      await provider.simulate();
      expect(provider.errorKind, GpsAporteErrorKind.validation);
      expect(provider.errorMessage, 'ruim');

      repo.handler = (_) async => throw StateError('x');
      await provider.simulate();
      expect(provider.errorKind, GpsAporteErrorKind.generic);
    });
  });

  group('GpsAportePage', () {
    testWidgets('botão desabilitado sem valor; inicia com rodapé CVM padrão', (tester) async {
      final repo = _StubRepo();
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider);

      final button = tester.widget<FilledButton>(find.byKey(const Key('gps_calculate_button')));
      expect(button.onPressed, isNull);
      expect(find.text(kGpsDefaultCvmDisclaimer), findsOneWidget);

      await tester.enterText(find.byKey(const Key('gps_input_currency')), '0');
      await tester.pump();
      expect(find.text('Informe um valor maior que R\$ 0,00.'), findsOneWidget);
      expect(repo.calls, isEmpty);
    });

    testWidgets('formata R\$ em tempo real e exibe cartões, selo e acordeão', (tester) async {
      final repo = _StubRepo()..handler = (_) async => _sim();
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider);

      await tester.enterText(find.byKey(const Key('gps_input_currency')), '150000');
      await tester.pump();
      expect(find.text('R\$ 1.500,00'), findsOneWidget);
      await tester.tap(find.byKey(const Key('gps_calculate_button')));
      await tester.pumpAndSettle();

      expect(repo.calls, <double>[1500]);
      expect(find.text('ITSA4'), findsWidgets);
      expect(find.text('10 cotas × R\$ 100,00'), findsOneWidget);
      expect(find.text('Aporte contínuo em R\$'), findsOneWidget);
      expect(find.text('Margem Graham Positiva'), findsOneWidget);
      expect(find.text('Aviso CVM da API.'), findsOneWidget);
      expect(find.text('% meta efetiva'), findsNothing);

      await tester.tap(find.text('Por que estes ativos?'));
      await tester.pumpAndSettle();
      expect(find.text('% meta efetiva'), findsWidgets);
      expect(find.text('Multiplicador'), findsWidgets);
      expect(find.text('1,30x'), findsOneWidget);
      expect(find.text('DADOS_DESATUALIZADOS'), findsWidgets);
    });

    testWidgets('LPA <= 0 mostra fórmula inaplicável e multiplicador 1,00x', (tester) async {
      final repo = _StubRepo()
        ..handler = (_) async => _sim(lines: <Map<String, dynamic>>[_lineJson(lpa: -2)]);
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider);
      await _typeAndCalculate(tester, '100000');
      await tester.tap(find.text('Por que estes ativos?'));
      await tester.pumpAndSettle();

      expect(
        find.text('Fórmula de Graham Inaplicável (Empresa com Prejuízo ou PL Negativo)'),
        findsOneWidget,
      );
      expect(find.text('1,00x'), findsOneWidget);
      expect(find.text('Margem Graham Positiva'), findsNothing);
    });

    testWidgets('saldo protegido exibe card âmbar', (tester) async {
      final repo = _StubRepo()..handler = (_) async => _sim(protectedBalance: '100.00');
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider);
      await _typeAndCalculate(tester, '100000');
      expect(find.byKey(const Key('gps_risk_ceiling_card')), findsOneWidget);
      expect(find.text('Teto de risco atingido'), findsOneWidget);
    });

    testWidgets('sem saldo protegido não exibe o card', (tester) async {
      final repo = _StubRepo()..handler = (_) async => _sim();
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider);
      await _typeAndCalculate(tester, '100000');
      expect(find.byKey(const Key('gps_risk_ceiling_card')), findsNothing);
    });

    testWidgets('Free pós-trial mostra resumo e CTA, sem cartões por ticker', (tester) async {
      final repo = _StubRepo()
        ..handler = (_) async => _sim(lines: <Map<String, dynamic>>[], upgrade: true);
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider);
      await _typeAndCalculate(tester, '100000');
      expect(find.byKey(const Key('gps_macro_summary_card')), findsOneWidget);
      expect(find.byKey(const Key('gps_upgrade_cta')), findsOneWidget);
      expect(find.text('Por que estes ativos?'), findsNothing);
    });

    testWidgets('Premium sem linhas mostra estado vazio', (tester) async {
      final repo = _StubRepo()
        ..handler = (_) async => _sim(lines: <Map<String, dynamic>>[], protectedBalance: 50);
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider);
      await _typeAndCalculate(tester, '100000');
      expect(find.byKey(const Key('gps_empty')), findsOneWidget);
      expect(find.byKey(const Key('gps_risk_ceiling_card')), findsOneWidget);
    });

    testWidgets('404 orienta configurar o Diagrama do Cerrado', (tester) async {
      final repo = _StubRepo()..handler = (_) async => throw const GpsNoPreferencesException();
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider);
      await _typeAndCalculate(tester, '100000');
      expect(find.byKey(const Key('gps_no_preferences')), findsOneWidget);
      expect(find.text('Configurar Diagrama do Cerrado'), findsOneWidget);
      expect(find.text(kGpsDefaultCvmDisclaimer), findsOneWidget);
    });

    testWidgets('422 mostra detail e permite tentar novamente', (tester) async {
      var fail = true;
      final repo = _StubRepo()
        ..handler = (_) async {
          if (fail) throw const GpsValidationException('Valor acima do limite');
          return _sim();
        };
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider);
      await _typeAndCalculate(tester, '100000');
      expect(find.text('Valor acima do limite'), findsOneWidget);

      fail = false;
      await tester.tap(find.text('Tentar novamente'));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('gps_card_ITSA4')), findsOneWidget);
    });

    testWidgets('Modo Privacidade mascara valores em R\$', (tester) async {
      final repo = _StubRepo()..handler = (_) async => _sim();
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      final privacy = PrivacyProvider(initialPrivacyMode: true);
      addTearDown(privacy.dispose);
      await _pump(tester, provider, privacy: privacy);
      await _typeAndCalculate(tester, '100000');
      expect(find.text('10 cotas × ${PrivacyProvider.maskedCurrencyValue}'), findsOneWidget);
      expect(
        find.byWidgetPredicate(
          (w) => w is Text && (w.data ?? '').contains('1.000,00'),
        ),
        findsNothing,
      );
    });

    testWidgets('layout desktop exibe cartões e resumo lateral', (tester) async {
      final repo = _StubRepo()..handler = (_) async => _sim();
      final provider = GpsAporteProvider(repository: repo);
      addTearDown(provider.dispose);
      await _pump(tester, provider, size: const Size(1280, 1600));
      await _typeAndCalculate(tester, '100000');
      expect(find.byKey(const Key('gps_card_ITSA4')), findsOneWidget);
      expect(find.byKey(const Key('gps_macro_summary_card')), findsOneWidget);
    });
  });
}
