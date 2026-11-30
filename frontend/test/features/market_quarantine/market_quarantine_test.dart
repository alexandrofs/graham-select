import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/api/api_client.dart';
import 'package:frontend/src/core/security/privacy_provider.dart';
import 'package:frontend/src/core/theme/app_theme.dart';
import 'package:frontend/src/features/gps_aporte/presentation/pages/gps_aporte_page.dart';
import 'package:frontend/src/features/gps_aporte/presentation/providers/gps_aporte_provider.dart';
import 'package:frontend/src/features/cerrado_diagram/presentation/widgets/cvm_regulatory_footer.dart';
import 'package:frontend/src/features/gps_aporte/data/models/gps_simulation_models.dart';
import 'package:frontend/src/features/gps_aporte/domain/entities/gps_simulation.dart';
import 'package:frontend/src/features/gps_aporte/domain/repositories/gps_repository.dart';
import 'package:frontend/src/features/market_quarantine/data/datasources/market_quarantine_remote_data_source.dart';
import 'package:frontend/src/features/portfolio/presentation/providers/portfolio_provider.dart';
import 'package:frontend/src/features/market_quarantine/data/models/market_quarantine_model.dart';
import 'package:frontend/src/features/market_quarantine/domain/entities/market_quarantine.dart';
import 'package:frontend/src/features/market_quarantine/domain/repositories/market_quarantine_repository.dart';
import 'package:frontend/src/features/market_quarantine/presentation/providers/market_quarantine_provider.dart';
import 'package:frontend/src/features/market_quarantine/presentation/widgets/quarantine_alerts_section.dart';
import 'package:provider/provider.dart';

class _FakeApiClient extends Fake implements ApiClient {
  Future<Response> Function(String path)? onGet;
  Future<Response> Function(String path)? onPost;

  @override
  Future<Response> get(
    String path, {
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) => onGet!(path);

  @override
  Future<Response> post(
    String path, {
    dynamic data,
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) => onPost!(path);
}

class _FakePortfolio extends ChangeNotifier
    with Fake
    implements PortfolioProvider {
  PortfolioStatus _status = PortfolioStatus.initial;

  @override
  PortfolioStatus get custodyStatus => _status;

  void emit(PortfolioStatus status) {
    _status = status;
    notifyListeners();
  }
}

class _StubRepo implements MarketQuarantineRepository {
  Future<List<MarketQuarantine>> Function()? onList;
  Future<void> Function(String ticker)? onOverride;
  final List<String> overridden = <String>[];

  @override
  Future<List<MarketQuarantine>> listMine() => onList!();

  @override
  Future<void> overrideQuarantine(String ticker) {
    overridden.add(ticker);
    return onOverride!(ticker);
  }
}

class _NoopGpsRepo implements GpsRepository {
  @override
  Future<GpsSimulation> simulate(double amount) => throw UnimplementedError();
}

class _LoadedGpsRepo implements GpsRepository {
  @override
  Future<GpsSimulation> simulate(double amount) async =>
      GpsSimulationModel.fromJson(<String, dynamic>{
        'contributionAmount': '1500.00',
        'currentPortfolioValue': 10000,
        'projectedPortfolioValue': '11500.00',
        'totalAllocatedAmount': '0.00',
        'unallocatedRiskProtectedBalance': 0,
        'unallocatedEmptyClassBalance': 0,
        'residualChangeBalance': '0.00',
        'lines': <Map<String, dynamic>>[],
        'macroClassSummary': <Map<String, dynamic>>[],
        'upgradeRequired': false,
        'cvmDisclaimer': 'Aviso CVM da API.',
      });
}

const MarketQuarantine _petr = MarketQuarantine(
  ticker: 'PETR4',
  frozenPrice: 40,
  anomalousPrice: 20,
  variationPercent: 50,
);

Response _resp(int status, Object? data) => Response(
  requestOptions: RequestOptions(path: ''),
  statusCode: status,
  data: data,
);

DioException _dioError(int status) => DioException(
  requestOptions: RequestOptions(path: ''),
  response: _resp(status, null),
);

Future<void> _pump(
  WidgetTester tester,
  MarketQuarantineProvider provider, {
  PrivacyProvider? privacy,
  GpsAporteProvider? gps,
}) async {
  tester.view.physicalSize = const Size(420, 1600);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    MultiProvider(
      providers: <ChangeNotifierProvider<ChangeNotifier>>[
        ChangeNotifierProvider<MarketQuarantineProvider>.value(value: provider),
        if (privacy != null)
          ChangeNotifierProvider<PrivacyProvider>.value(value: privacy),
        if (gps != null)
          ChangeNotifierProvider<GpsAporteProvider>.value(value: gps),
      ],
      child: MaterialApp(
        theme: AppTheme.lightTheme,
        home: const Scaffold(
          body: SingleChildScrollView(child: QuarantineAlertsSection()),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  group('MarketQuarantineModel', () {
    test('lê num e String e normaliza o ticker', () {
      final q = MarketQuarantineModel.fromJson(<String, dynamic>{
        'ticker': ' petr4 ',
        'frozenPrice': '40.00',
        'anomalousPrice': 20,
        'variationPercent': 50.0,
      });
      expect(q!.ticker, 'PETR4');
      expect(q.frozenPrice, 40.0);
      expect(q.anomalousPrice, 20.0);
      expect(q.variationPercent, 50.0);
    });

    test(
      'valor não finito ou inválido vira nulo; ticker ausente é descartado',
      () {
        final q = MarketQuarantineModel.fromJson(<String, dynamic>{
          'ticker': 'VALE3',
          'frozenPrice': 'Infinity',
          'anomalousPrice': 'abc',
          'variationPercent': double.nan,
        });
        expect(q!.frozenPrice, isNull);
        expect(q.anomalousPrice, isNull);
        expect(q.variationPercent, isNull);
        expect(
          MarketQuarantineModel.fromJson(<String, dynamic>{'frozenPrice': 1}),
          isNull,
        );
      },
    );
  });

  group('MarketQuarantineRemoteDataSource', () {
    late _FakeApiClient api;
    late MarketQuarantineRemoteDataSource ds;
    setUp(() {
      api = _FakeApiClient();
      ds = MarketQuarantineRemoteDataSource(apiClient: api);
    });

    test('GET lista e ignora itens malformados', () async {
      api.onGet = (path) async {
        expect(path, '/api/v1/market/tickers/quarantines');
        return _resp(200, <dynamic>[
          <String, dynamic>{'ticker': 'PETR4', 'frozenPrice': '40.00'},
          'lixo',
          <String, dynamic>{'frozenPrice': 1},
        ]);
      };
      final list = await ds.listMine();
      expect(list.map((q) => q.ticker), <String>['PETR4']);
    });

    test('POST override usa o caminho correto e aceita 200', () async {
      api.onPost = (path) async {
        expect(path, '/api/v1/market/tickers/PETR4/override-quarantine');
        return _resp(200, <String, dynamic>{});
      };
      await ds.overrideQuarantine('PETR4');
    });

    test('mapeia 404, 403 e demais falhas', () async {
      api.onPost = (_) async => throw _dioError(404);
      await expectLater(
        ds.overrideQuarantine('PETR4'),
        throwsA(
          isA<MarketQuarantineException>().having(
            (e) => e.failure,
            'failure',
            MarketQuarantineFailure.notFound,
          ),
        ),
      );
      api.onPost = (_) async => throw _dioError(403);
      await expectLater(
        ds.overrideQuarantine('PETR4'),
        throwsA(
          isA<MarketQuarantineException>().having(
            (e) => e.failure,
            'failure',
            MarketQuarantineFailure.forbidden,
          ),
        ),
      );
      api.onPost = (_) async => throw _dioError(500);
      await expectLater(
        ds.overrideQuarantine('PETR4'),
        throwsA(
          isA<MarketQuarantineException>().having(
            (e) => e.failure,
            'failure',
            MarketQuarantineFailure.generic,
          ),
        ),
      );
      api.onGet = (_) async => throw Exception('rede');
      await expectLater(
        ds.listMine(),
        throwsA(
          isA<MarketQuarantineException>().having(
            (e) => e.failure,
            'failure',
            MarketQuarantineFailure.generic,
          ),
        ),
      );
    });
  });

  group('MarketQuarantineProvider', () {
    late _StubRepo repo;
    late MarketQuarantineProvider provider;
    setUp(() {
      repo = _StubRepo()
        ..onList = (() async => <MarketQuarantine>[_petr])
        ..onOverride = ((_) async {});
      provider = MarketQuarantineProvider(repository: repo);
    });
    tearDown(() => provider.dispose());

    test('load popula os itens', () async {
      await provider.load();
      expect(provider.status, MarketQuarantineStatus.loaded);
      expect(provider.items, <MarketQuarantine>[_petr]);
    });

    test('falha ao listar vai para error', () async {
      repo.onList = () async => throw const MarketQuarantineException(
        MarketQuarantineFailure.generic,
      );
      await provider.load();
      expect(provider.status, MarketQuarantineStatus.error);
    });

    test('resume remove o item, anuncia e retorna true', () async {
      await provider.load();
      expect(await provider.resume('PETR4'), isTrue);
      expect(provider.items, isEmpty);
      expect(provider.announcement, contains('PETR4'));
      expect(provider.isResuming('PETR4'), isFalse);
    });

    test('404 remove o item, informa e retorna true (estado mudou)', () async {
      await provider.load();
      repo.onOverride = (_) async => throw const MarketQuarantineException(
        MarketQuarantineFailure.notFound,
      );
      expect(await provider.resume('PETR4'), isTrue);
      expect(provider.items, isEmpty);
      expect(provider.feedback, contains('não está mais em quarentena'));
    });

    test('403 mantém o item e mostra permissão', () async {
      await provider.load();
      repo.onOverride = (_) async => throw const MarketQuarantineException(
        MarketQuarantineFailure.forbidden,
      );
      expect(await provider.resume('PETR4'), isFalse);
      expect(provider.items, hasLength(1));
      expect(provider.feedback, contains('permissão'));
    });

    test('erro genérico mantém o item e permite tentar de novo', () async {
      await provider.load();
      repo.onOverride = (_) async => throw const MarketQuarantineException(
        MarketQuarantineFailure.generic,
      );
      expect(await provider.resume('PETR4'), isFalse);
      expect(provider.items, hasLength(1));
      expect(provider.feedback, contains('Tente novamente'));
      repo.onOverride = (_) async {};
      expect(await provider.resume('PETR4'), isTrue);
    });

    test('segunda chamada simultânea é ignorada', () async {
      await provider.load();
      final completer = Completer<void>();
      repo.onOverride = (_) => completer.future;
      final first = provider.resume('PETR4');
      expect(provider.isResuming('PETR4'), isTrue);
      expect(await provider.resume('PETR4'), isFalse);
      completer.complete();
      expect(await first, isTrue);
      expect(repo.overridden, <String>['PETR4']);
    });

    test(
      'retomada concluída durante um load em andamento não fica presa nem é revertida',
      () async {
        await provider.load();
        final listCompleter = Completer<List<MarketQuarantine>>();
        repo.onList = () => listCompleter.future;
        final loading = provider.load();
        expect(await provider.resume('PETR4'), isTrue);
        expect(provider.isResuming('PETR4'), isFalse);
        // A listagem iniciada antes da retomada ainda traz o ticker.
        listCompleter.complete(<MarketQuarantine>[_petr]);
        await loading;
        expect(provider.items, isEmpty);
      },
    );

    test(
      'ticker retomado reaparece em um load posterior (nova quarentena)',
      () async {
        await provider.load();
        expect(await provider.resume('PETR4'), isTrue);
        await provider.load();
        expect(provider.items, <MarketQuarantine>[_petr]);
      },
    );

    test('resposta tardia após reset é descartada', () async {
      await provider.load();
      final completer = Completer<void>();
      repo.onOverride = (_) => completer.future;
      final pending = provider.resume('PETR4');
      provider.reset();
      completer.complete();
      expect(await pending, isFalse);
      expect(provider.items, isEmpty);
      expect(provider.status, MarketQuarantineStatus.initial);
    });
  });

  group('QuarantineAlertsSection', () {
    late _StubRepo repo;
    late MarketQuarantineProvider provider;
    setUp(() {
      repo = _StubRepo()
        ..onList = (() async => <MarketQuarantine>[_petr])
        ..onOverride = ((_) async {});
      provider = MarketQuarantineProvider(repository: repo);
    });
    tearDown(() => provider.dispose());

    testWidgets('sem provider não renderiza nada', (tester) async {
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.lightTheme,
          home: const Scaffold(body: QuarantineAlertsSection()),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('quarantine_alerts_section')), findsNothing);
    });

    testWidgets('sem quarentenas não renderiza nada', (tester) async {
      repo.onList = () async => <MarketQuarantine>[];
      await _pump(tester, provider);
      expect(find.byKey(const Key('quarantine_alerts_section')), findsNothing);
    });

    testWidgets('exibe selo com rótulo, cotação congelada, variação e ação', (
      tester,
    ) async {
      await _pump(tester, provider);
      expect(find.text('PETR4'), findsOneWidget);
      expect(
        find.text('Cotação em verificação de evento corporativo'),
        findsOneWidget,
      );
      expect(find.textContaining('Variação detectada: 50,00%'), findsOneWidget);
      expect(find.textContaining('40,00'), findsOneWidget);
      final button = find.byKey(const Key('quarantine_resume_PETR4'));
      expect(button, findsOneWidget);
      expect(tester.getSize(button).height, greaterThanOrEqualTo(48));
      expect(find.textContaining('venda'), findsNothing);
    });

    testWidgets('Modo Privacidade mascara a cotação congelada', (tester) async {
      final privacy = PrivacyProvider(initialPrivacyMode: true);
      addTearDown(privacy.dispose);
      await _pump(tester, provider, privacy: privacy);
      expect(
        find.textContaining(PrivacyProvider.maskedCurrencyValue),
        findsOneWidget,
      );
      expect(find.textContaining('40,00'), findsNothing);
      expect(find.byKey(const Key('quarantine_resume_PETR4')), findsOneWidget);
    });

    testWidgets('cancelar o diálogo não chama a API', (tester) async {
      await _pump(tester, provider);
      await tester.tap(find.byKey(const Key('quarantine_resume_PETR4')));
      await tester.pumpAndSettle();
      expect(find.text('Retomar cotação de PETR4?'), findsOneWidget);
      await tester.tap(find.text('Cancelar'));
      await tester.pumpAndSettle();
      expect(repo.overridden, isEmpty);
      expect(find.text('PETR4'), findsOneWidget);
    });

    testWidgets('confirmar retoma a cotação e remove o alerta', (tester) async {
      await _pump(tester, provider);
      await tester.tap(find.byKey(const Key('quarantine_resume_PETR4')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('quarantine_confirm_resume')));
      await tester.pumpAndSettle();
      expect(repo.overridden, <String>['PETR4']);
      expect(find.byKey(const Key('quarantine_alerts_section')), findsNothing);
    });

    testWidgets(
      'confirmar invalida o resultado já carregado do GPS e mantém o valor digitado',
      (tester) async {
        final gps = GpsAporteProvider(repository: _LoadedGpsRepo());
        addTearDown(gps.dispose);
        gps.amountInput.setAmount(1500);
        await gps.simulate();
        expect(gps.status, GpsAporteStatus.loaded);

        await _pump(tester, provider, gps: gps);
        await tester.tap(find.byKey(const Key('quarantine_resume_PETR4')));
        await tester.pumpAndSettle();
        await tester.tap(find.byKey(const Key('quarantine_confirm_resume')));
        await tester.pumpAndSettle();

        expect(repo.overridden, <String>['PETR4']);
        expect(gps.status, GpsAporteStatus.initial);
        expect(gps.simulation, isNull);
        expect(gps.amountInput.amount, 1500);
      },
    );

    testWidgets('o diálogo mostra a cotação recebida que passará a valer', (
      tester,
    ) async {
      await _pump(tester, provider);
      await tester.tap(find.byKey(const Key('quarantine_resume_PETR4')));
      await tester.pumpAndSettle();
      expect(find.textContaining('A cotação recebida (R\$'), findsOneWidget);
      expect(find.textContaining('20,00'), findsOneWidget);
    });

    testWidgets('o diálogo mascara a cotação recebida no Modo Privacidade', (
      tester,
    ) async {
      final privacy = PrivacyProvider(initialPrivacyMode: true);
      addTearDown(privacy.dispose);
      await _pump(tester, provider, privacy: privacy);
      await tester.tap(find.byKey(const Key('quarantine_resume_PETR4')));
      await tester.pumpAndSettle();
      expect(find.textContaining('20,00'), findsNothing);
      expect(
        find.textContaining(PrivacyProvider.maskedCurrencyValue),
        findsWidgets,
      );
    });

    testWidgets('403 mantém o alerta e mostra a mensagem de permissão', (
      tester,
    ) async {
      repo.onOverride = (_) async => throw const MarketQuarantineException(
        MarketQuarantineFailure.forbidden,
      );
      await _pump(tester, provider);
      await tester.tap(find.byKey(const Key('quarantine_resume_PETR4')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('quarantine_confirm_resume')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('quarantine_feedback')), findsOneWidget);
      expect(find.textContaining('permissão'), findsOneWidget);
      expect(find.text('PETR4'), findsOneWidget);
      await tester.tap(find.byTooltip('Fechar aviso'));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('quarantine_feedback')), findsNothing);
    });

    testWidgets('404 informa que o ativo não está mais em quarentena', (
      tester,
    ) async {
      repo.onOverride = (_) async => throw const MarketQuarantineException(
        MarketQuarantineFailure.notFound,
      );
      await _pump(tester, provider);
      await tester.tap(find.byKey(const Key('quarantine_resume_PETR4')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('quarantine_confirm_resume')));
      await tester.pumpAndSettle();
      expect(
        find.textContaining('não está mais em quarentena'),
        findsOneWidget,
      );
      expect(find.byKey(const Key('quarantine_resume_PETR4')), findsNothing);
    });

    testWidgets('falha ao listar mostra "Tentar novamente"', (tester) async {
      var calls = 0;
      repo.onList = () async {
        calls++;
        if (calls == 1) {
          throw const MarketQuarantineException(
            MarketQuarantineFailure.generic,
          );
        }
        return <MarketQuarantine>[_petr];
      };
      await _pump(tester, provider);
      expect(
        find.text('Não foi possível verificar ativos em quarentena.'),
        findsOneWidget,
      );
      await tester.tap(find.byKey(const Key('quarantine_retry')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('quarantine_resume_PETR4')), findsOneWidget);
    });
  });

  group('integração com o GPS de Aporte', () {
    testWidgets(
      'a página do GPS exibe o alerta de quarentena e mantém o rodapé CVM',
      (tester) async {
        final repo = _StubRepo()
          ..onList = (() async => <MarketQuarantine>[_petr])
          ..onOverride = ((_) async {});
        final quarantine = MarketQuarantineProvider(repository: repo);
        addTearDown(quarantine.dispose);
        final gps = GpsAporteProvider(repository: _NoopGpsRepo());
        addTearDown(gps.dispose);
        tester.view.physicalSize = const Size(420, 2000);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.reset);
        await tester.pumpWidget(
          MultiProvider(
            providers: <ChangeNotifierProvider<ChangeNotifier>>[
              ChangeNotifierProvider<MarketQuarantineProvider>.value(
                value: quarantine,
              ),
              ChangeNotifierProvider<GpsAporteProvider>.value(value: gps),
            ],
            child: MaterialApp(
              theme: AppTheme.lightTheme,
              home: const GpsAportePage(),
            ),
          ),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const Key('quarantine_resume_PETR4')),
          findsOneWidget,
        );
        expect(find.byType(CvmRegulatoryFooter), findsOneWidget);
      },
    );

    test('invalidateSimulation mantém o valor digitado e limpa o estado', () {
      final gps = GpsAporteProvider(repository: _NoopGpsRepo());
      addTearDown(gps.dispose);
      gps.amountInput.setAmount(1500);
      gps.invalidateSimulation();
      expect(gps.amountInput.amount, 1500);
      expect(gps.status, GpsAporteStatus.initial);
      expect(gps.simulation, isNull);
    });
  });

  group('recarga da lista', () {
    testWidgets(
      'recarrega quando a custódia termina de recarregar, e não a cada rebuild',
      (tester) async {
        var calls = 0;
        final repo = _StubRepo()
          ..onList = (() async {
            calls++;
            return calls == 1
                ? <MarketQuarantine>[]
                : <MarketQuarantine>[_petr];
          })
          ..onOverride = ((_) async {});
        final quarantine = MarketQuarantineProvider(repository: repo);
        addTearDown(quarantine.dispose);
        final portfolio = _FakePortfolio()..emit(PortfolioStatus.success);
        addTearDown(portfolio.dispose);
        tester.view.physicalSize = const Size(420, 1600);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.reset);
        await tester.pumpWidget(
          MultiProvider(
            providers: <ChangeNotifierProvider<ChangeNotifier>>[
              ChangeNotifierProvider<MarketQuarantineProvider>.value(
                value: quarantine,
              ),
              ChangeNotifierProvider<PortfolioProvider>.value(value: portfolio),
            ],
            child: MaterialApp(
              theme: AppTheme.lightTheme,
              home: const Scaffold(
                body: SingleChildScrollView(child: QuarantineAlertsSection()),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
        expect(calls, 1);
        expect(find.byKey(const Key('quarantine_resume_PETR4')), findsNothing);

        portfolio.emit(PortfolioStatus.loading);
        await tester.pumpAndSettle();
        expect(calls, 1);

        portfolio.emit(PortfolioStatus.success);
        await tester.pumpAndSettle();
        expect(calls, 2);
        expect(
          find.byKey(const Key('quarantine_resume_PETR4')),
          findsOneWidget,
        );
      },
    );
  });
}
