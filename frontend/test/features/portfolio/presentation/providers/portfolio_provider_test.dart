import 'dart:async';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/security/encrypted_portfolio_cache.dart';
import 'package:frontend/src/features/portfolio/data/datasources/notification_service.dart';
import 'package:frontend/src/features/portfolio/domain/entities/custody_position.dart';
import 'package:frontend/src/features/portfolio/domain/entities/portfolio_summary.dart';
import 'package:frontend/src/features/portfolio/domain/entities/portfolio_notification_event.dart';
import 'package:frontend/src/features/portfolio/domain/entities/monthly_evolution.dart';
import 'package:frontend/src/features/portfolio/domain/repositories/portfolio_repository.dart';
import 'package:frontend/src/features/portfolio/presentation/providers/portfolio_provider.dart';
import 'package:frontend/src/features/portfolio/domain/entities/trade.dart';

class FakeNotificationService implements NotificationService {
  final StreamController<PortfolioNotificationEvent> _controller =
      StreamController<PortfolioNotificationEvent>.broadcast();

  @override
  bool get isConnected => true;

  @override
  Stream<PortfolioNotificationEvent> get notificationStream => _controller.stream;

  @override
  Future<void> connect() async {}

  @override
  void dispose() {
    _controller.close();
  }

  void emit(PortfolioNotificationEvent event) => _controller.add(event);
}

class MockPortfolioRepository implements PortfolioRepository {
  bool shouldThrow = false;
  List<CustodyPosition> positionsToReturn = [];
  DateTime? metaPriceUpdatedAtToReturn;
  int untaggedAssetsCountToReturn = 0;
  List<String> untaggedTickersToReturn = const [];
  PortfolioSummary? summaryToReturn;
  PortfolioEvolution? evolutionToReturn;
  final List<String?> summaryTagCalls = [];
  final List<String?> custodyTagCalls = [];
  final List<String?> evolutionTagCalls = [];
  Future<PortfolioSummary> Function(String? tagId)? summaryHandler;
  Future<({List<CustodyPosition> positions, DateTime? metaPriceUpdatedAt, int untaggedAssetsCount, List<String> untaggedTickers})> Function(String? tagId)? custodyHandler;

  List<Trade> manualTradesToReturn = [];

  @override
  Future<List<Trade>> getManualTrades() async {
    if (shouldThrow) {
      throw Exception('Failed to list manual trades');
    }
    return manualTradesToReturn;
  }

  @override
  Future<Trade> createManualTrade({
    required String ticker,
    required String side,
    required DateTime tradeDate,
    required double quantity,
    required double price,
    required String broker,
    String? assetClass,
    String? profileId,
  }) async {
    if (shouldThrow) {
      throw Exception('Failed to create manual trade');
    }
    return Trade(
      id: '123',
      userId: 'user-123',
      profileId: profileId,
      ticker: ticker,
      side: side,
      tradeDate: tradeDate,
      quantity: quantity,
      price: price,
      broker: broker,
      assetClass: assetClass,
      createdAt: DateTime.now(),
    );
  }

  @override
  Future<Trade> updateManualTrade({
    required String id,
    required String ticker,
    required String side,
    required DateTime tradeDate,
    required double quantity,
    required double price,
    required String broker,
    String? assetClass,
    String? profileId,
  }) async {
    if (shouldThrow) {
      throw Exception('Failed to update manual trade');
    }
    return Trade(
      id: id,
      userId: 'user-123',
      profileId: profileId,
      ticker: ticker,
      side: side,
      tradeDate: tradeDate,
      quantity: quantity,
      price: price,
      broker: broker,
      assetClass: assetClass,
      createdAt: DateTime.now(),
    );
  }

  @override
  Future<void> deleteManualTrade(String id) async {
    if (shouldThrow) {
      throw Exception('Failed to delete manual trade');
    }
    manualTradesToReturn =
        manualTradesToReturn.where((t) => t.id != id).toList();
  }

  @override
  Future<PortfolioSummary> getSummary({String? tagId, String? profileId}) async {
    summaryTagCalls.add(tagId);
    if (summaryHandler != null) return summaryHandler!(tagId);
    if (shouldThrow) {
      throw Exception('Erro ao buscar resumo');
    }
    if (summaryToReturn != null) {
      return summaryToReturn!;
    }
    return PortfolioSummary(
      totalEquity: 10000.0,
      grossYieldPercentage: 15.0,
      accumulatedDividends: 1500.0,
      monthlyProjection: 200.0,
    );
  }

  @override
  Future<({List<CustodyPosition> positions, DateTime? metaPriceUpdatedAt, int untaggedAssetsCount, List<String> untaggedTickers})>
      getCustodyPositions({String? tagId, String? profileId}) async {
    custodyTagCalls.add(tagId);
    if (custodyHandler != null) return custodyHandler!(tagId);
    if (shouldThrow) {
      throw Exception('Erro ao buscar custódia');
    }
    return (
      positions: positionsToReturn,
      metaPriceUpdatedAt: metaPriceUpdatedAtToReturn,
      untaggedAssetsCount: untaggedAssetsCountToReturn,
      untaggedTickers: untaggedTickersToReturn,
    );
  }

  @override
  Future<PortfolioEvolution> getPortfolioEvolution({
    String? tagId,
    String? profileId,
  }) async {
    evolutionTagCalls.add(tagId);
    if (shouldThrow) {
      throw Exception('Erro ao buscar evolução');
    }
    if (evolutionToReturn != null) {
      return evolutionToReturn!;
    }
    return const PortfolioEvolution(monthlyData: []);
  }
}

void main() {
  group('PortfolioProvider', () {
    late MockPortfolioRepository mockRepository;
    late PortfolioProvider provider;

    setUp(() {
      mockRepository = MockPortfolioRepository();
      provider = PortfolioProvider(mockRepository);
    });

    test('deve ter estado inicial correto', () {
      expect(provider.custodyStatus, equals(PortfolioStatus.initial));
      expect(provider.custodyPositions, isEmpty);
      expect(provider.custodyError, isNull);
      expect(provider.custodyMetaPriceUpdatedAt, isNull);
    });

    group('loadCustodyPositions', () {
      final tPositions = [
        const CustodyPosition(
          ticker: 'PETR4',
          quantity: 100.0,
          averagePrice: 30.0,
          currentPrice: 35.0,
          marketValue: 3500.0,
          gainLossPercentage: 16.67,
          priceSource: 'LIVE',
          priceUpdatedAt: null,
          assetClass: 'Ações',
        ),
        const CustodyPosition(
          ticker: 'VALE3',
          quantity: 50.0,
          averagePrice: 80.0,
          currentPrice: 75.0,
          marketValue: 3750.0,
          gainLossPercentage: -6.25,
          priceSource: 'CACHE',
          priceUpdatedAt: null,
          assetClass: 'Ações',
        ),
      ];
      final tDate = DateTime.utc(2026, 5, 30, 18, 0, 0);

      test('deve carregar posições de custódia com sucesso', () async {
        mockRepository.positionsToReturn = tPositions;
        mockRepository.metaPriceUpdatedAtToReturn = tDate;

        final future = provider.loadCustodyPositions();

        expect(provider.custodyStatus, equals(PortfolioStatus.loading));

        await future;

        expect(provider.custodyStatus, equals(PortfolioStatus.success));
        expect(provider.custodyPositions.length, equals(2));
        expect(provider.custodyMetaPriceUpdatedAt, equals(tDate));
        expect(provider.custodyError, isNull);
      });

      test('deve atualizar estado para erro se a chamada falhar', () async {
        mockRepository.shouldThrow = true;

        await provider.loadCustodyPositions();

        expect(provider.custodyStatus, equals(PortfolioStatus.error));
        expect(provider.custodyPositions, isEmpty);
        expect(provider.custodyError, equals('Erro ao buscar custódia'));
      });
    });

    group('sortBy', () {
      final tPositions = [
        const CustodyPosition(
          ticker: 'VALE3',
          quantity: 50.0,
          averagePrice: 80.0,
          currentPrice: 75.0,
          marketValue: 3750.0,
          gainLossPercentage: -6.25,
          priceSource: 'CACHE',
          assetClass: 'Ações',
        ),
        const CustodyPosition(
          ticker: 'PETR4',
          quantity: 100.0,
          averagePrice: 30.0,
          currentPrice: 35.0,
          marketValue: 3500.0,
          gainLossPercentage: 16.67,
          priceSource: 'LIVE',
          assetClass: 'Ações',
        ),
      ];

      setUp(() async {
        mockRepository.positionsToReturn = tPositions;
        await provider.loadCustodyPositions();
      });

      test('deve ordenar por ticker de forma ascendente por padrão', () {
        expect(provider.sortColumn, equals('ticker'));
        expect(provider.sortAscending, isTrue);

        final sorted = provider.custodyPositions;
        expect(sorted[0].ticker, equals('PETR4'));
        expect(sorted[1].ticker, equals('VALE3'));
      });

      test('deve inverter ordenação ao chamar sortBy na mesma coluna', () {
        provider.sortBy('ticker');

        expect(provider.sortColumn, equals('ticker'));
        expect(provider.sortAscending, isFalse);

        final sorted = provider.custodyPositions;
        expect(sorted[0].ticker, equals('VALE3'));
        expect(sorted[1].ticker, equals('PETR4'));
      });

      test('deve alterar a coluna de ordenação com asc=true por padrão', () {
        provider.sortBy('marketValue');

        expect(provider.sortColumn, equals('marketValue'));
        expect(provider.sortAscending, isTrue);

        final sorted = provider.custodyPositions;
        expect(sorted[0].ticker, equals('PETR4'));
        expect(sorted[1].ticker, equals('VALE3'));
      });
    });

    test('resetStatus deve limpar mensagens de erro e voltar para o estado initial', () async {
      mockRepository.shouldThrow = true;
      await provider.loadSummary();

      expect(provider.status, equals(PortfolioStatus.error));
      expect(provider.errorMessage, equals('Erro ao buscar resumo'));

      provider.resetStatus();

      expect(provider.status, equals(PortfolioStatus.initial));
      expect(provider.errorMessage, isNull);
    });

    group('createManualTrade — tradeStatus independente', () {
      test('estado inicial do tradeStatus deve ser initial', () {
        expect(provider.tradeStatus, equals(TradeStatus.initial));
        expect(provider.tradeError, isNull);
      });

      test('deve atualizar tradeStatus para success após salvar com sucesso', () async {
        final future = provider.createManualTrade(
          ticker: 'PETR4',
          side: 'BUY',
          tradeDate: DateTime(2026, 6, 6),
          quantity: 10,
          price: 40.89,
          broker: 'XP',
        );

        expect(provider.tradeStatus, equals(TradeStatus.loading));

        await future;

        expect(provider.tradeStatus, equals(TradeStatus.success));
        expect(provider.tradeError, isNull);
      });

      test('deve atualizar tradeStatus para error quando o repositório lança exceção', () async {
        mockRepository.shouldThrow = true;

        await provider.createManualTrade(
          ticker: 'PETR4',
          side: 'BUY',
          tradeDate: DateTime(2026, 6, 6),
          quantity: 10,
          price: 40.89,
          broker: 'XP',
        );

        expect(provider.tradeStatus, equals(TradeStatus.error));
        expect(provider.tradeError, equals('Failed to create manual trade'));
      });

      test('resetTradeStatus deve limpar tradeStatus e tradeError', () async {
        mockRepository.shouldThrow = true;
        await provider.createManualTrade(
          ticker: 'PETR4',
          side: 'BUY',
          tradeDate: DateTime(2026, 6, 6),
          quantity: 10,
          price: 40.89,
          broker: 'XP',
        );

        expect(provider.tradeStatus, equals(TradeStatus.error));

        provider.resetTradeStatus();

        expect(provider.tradeStatus, equals(TradeStatus.initial));
        expect(provider.tradeError, isNull);
      });

      test('tradeStatus não deve impactar o status global do dashboard', () async {
        // Carrega o dashboard com sucesso primeiro
        await provider.loadSummary();
        expect(provider.status, equals(PortfolioStatus.success));

        // Salva um trade com sucesso
        await provider.createManualTrade(
          ticker: 'VALE3',
          side: 'BUY',
          tradeDate: DateTime(2026, 6, 6),
          quantity: 5,
          price: 65.00,
          broker: 'Clear',
        );

        // Trade status atualiza, mas status do dashboard permanece intacto
        expect(provider.tradeStatus, equals(TradeStatus.success));
        expect(provider.status, equals(PortfolioStatus.success));
      });
    });


    group('loadEvolutionData', () {
      test('deve carregar os dados de evolução com sucesso', () async {
        const tEvolution = PortfolioEvolution(
          monthlyData: [
            MonthlyEvolution(month: '2026-04', totalContributions: 1000.0, totalDividends: 50.0),
            MonthlyEvolution(month: '2026-05', totalContributions: 2000.0, totalDividends: 100.0),
          ],
        );

        mockRepository.evolutionToReturn = tEvolution;
        expect(provider.evolutionStatus, equals(PortfolioStatus.initial));

        final future = provider.loadEvolutionData();
        expect(provider.evolutionStatus, equals(PortfolioStatus.loading));

        await future;

        expect(provider.evolutionStatus, equals(PortfolioStatus.success));
        expect(provider.evolutionData, equals(tEvolution));
        expect(provider.evolutionError, isNull);
      });

      test('deve definir o estado de erro se falhar no carregamento', () async {
        mockRepository.shouldThrow = true;

        await provider.loadEvolutionData();

        expect(provider.evolutionStatus, equals(PortfolioStatus.error));
        expect(provider.evolutionData, isNull);
        expect(provider.evolutionError, equals('Erro ao buscar evolução'));
      });
    });

    group('Filtro por classe de ativos', () {
      final tPositions = [
        const CustodyPosition(
          ticker: 'PETR4',
          quantity: 100.0,
          averagePrice: 30.0,
          currentPrice: 35.0,
          marketValue: 3500.0,
          gainLossPercentage: 16.67,
          priceSource: 'LIVE',
          assetClass: 'Ações',
        ),
        const CustodyPosition(
          ticker: 'HGLG11',
          quantity: 10.0,
          averagePrice: 160.0,
          currentPrice: 165.0,
          marketValue: 1650.0,
          gainLossPercentage: 3.125,
          priceSource: 'LIVE',
          assetClass: 'FIIs',
        ),
      ];

      setUp(() async {
        mockRepository.positionsToReturn = tPositions;
        await provider.loadCustodyPositions();
      });

      test('deve retornar todas as posições sem filtro por padrão', () {
        expect(provider.selectedAssetClassFilter, isNull);
        expect(provider.custodyPositions.length, equals(2));
      });

      test('deve filtrar posições quando selecionado uma classe de ativos', () {
        provider.selectAssetClassFilter('FIIs');

        expect(provider.selectedAssetClassFilter, equals('FIIs'));
        expect(provider.custodyPositions.length, equals(1));
        expect(provider.custodyPositions[0].ticker, equals('HGLG11'));
      });

      test('deve retornar todas as posições ao limpar o filtro', () {
        provider.selectAssetClassFilter('FIIs');
        provider.selectAssetClassFilter(null);

        expect(provider.selectedAssetClassFilter, isNull);
        expect(provider.custodyPositions.length, equals(2));
      });
    });

    group('Filtro por tag e guarda de concorrência', () {
      test('deve preservar globalSummary separado ao carregar resumo de uma tag', () async {
        mockRepository.summaryHandler = (tagId) async {
          if (tagId == null) {
            return PortfolioSummary(
              totalEquity: 20000.0,
              grossYieldPercentage: 12.0,
              accumulatedDividends: 1000.0,
              monthlyProjection: 150.0,
            );
          }
          return PortfolioSummary(
            totalEquity: 4000.0,
            grossYieldPercentage: 20.0,
            accumulatedDividends: 200.0,
            monthlyProjection: 30.0,
          );
        };

        await provider.loadSummary();
        expect(provider.summary!.totalEquity, equals(20000.0));
        expect(provider.globalSummary!.totalEquity, equals(20000.0));

        await provider.loadSummary(tagId: 'tag-1');
        expect(provider.activeTagId, equals('tag-1'));
        expect(provider.summary!.totalEquity, equals(4000.0));
        expect(provider.globalSummary!.totalEquity, equals(20000.0));
      });

      test('deve armazenar untaggedAssetsCount e untaggedTickers da custódia e ignorar respostas obsoletas', () async {
        final slowCompleter = Completer<({List<CustodyPosition> positions, DateTime? metaPriceUpdatedAt, int untaggedAssetsCount, List<String> untaggedTickers})>();
        mockRepository.custodyHandler = (tagId) {
          if (tagId == 'tag-slow') return slowCompleter.future;
          return Future.value((
            positions: const <CustodyPosition>[],
            metaPriceUpdatedAt: null,
            untaggedAssetsCount: 3,
            untaggedTickers: const ['BBAS3', 'ITSA4', 'WEGE3'],
          ));
        };

        final slowFuture = provider.loadCustodyPositions(tagId: 'tag-slow');
        final fastFuture = provider.loadCustodyPositions(tagId: 'tag-fast');

        await fastFuture;
        expect(provider.activeTagId, equals('tag-fast'));
        expect(provider.untaggedAssetsCount, equals(3));

        slowCompleter.complete((
          positions: const <CustodyPosition>[],
          metaPriceUpdatedAt: null,
          untaggedAssetsCount: 99,
          untaggedTickers: const ['OBSOLETO'],
        ));
        await slowFuture;

        expect(provider.activeTagId, equals('tag-fast'));
        expect(provider.untaggedAssetsCount, equals(3));
        expect(provider.untaggedTickers, equals(['BBAS3', 'ITSA4', 'WEGE3']));
      });

      test('SSE PORTFOLIO_UPDATED deve recarregar usando o activeTagId atual', () async {
        final sseService = FakeNotificationService();
        final sseProvider = PortfolioProvider(mockRepository, sseService);
        addTearDown(sseProvider.dispose);

        await sseProvider.loadSummary(tagId: 'tag-sse');
        await sseProvider.loadCustodyPositions(tagId: 'tag-sse');
        mockRepository.summaryTagCalls.clear();
        mockRepository.custodyTagCalls.clear();
        mockRepository.evolutionTagCalls.clear();

        sseProvider.startListeningForUpdates();
        sseService.emit(PortfolioNotificationEvent(
          userId: 'u1',
          event: 'PORTFOLIO_UPDATED',
          timestamp: DateTime.utc(2026, 11, 14),
        ));
        await Future.delayed(Duration.zero);

        expect(mockRepository.summaryTagCalls, contains('tag-sse'));
        expect(mockRepository.custodyTagCalls, equals(['tag-sse']));
        expect(mockRepository.evolutionTagCalls, equals(['tag-sse']));
      });
    });

    group('Cache offline criptografado e reset', () {
      late _InMemoryStorage storage;
      late EncryptedPortfolioCache cache;
      late PortfolioProvider cachedProvider;
      final fixedNow = DateTime.utc(2026, 11, 27, 14, 0, 0);

      setUp(() {
        storage = _InMemoryStorage();
        cache = EncryptedPortfolioCache(storage: storage, now: () => fixedNow);
        cachedProvider = PortfolioProvider(
          mockRepository,
          null,
          cache,
          () => 'user-1',
        );
      });

      test('salva snapshot no sucesso e carrega fallback offline em falha de rede', () async {
        mockRepository.positionsToReturn = const [
          CustodyPosition(
            ticker: 'ITUB4',
            quantity: 20,
            averagePrice: 30,
            currentPrice: 34,
            marketValue: 680,
            gainLossPercentage: 13.33,
            priceSource: 'LIVE',
            assetClass: 'Ações',
          ),
        ];

        await cachedProvider.loadSummary(tagId: 'tag-a');
        await cachedProvider.loadCustodyPositions(tagId: 'tag-a');
        expect(cachedProvider.isOfflineCache, isFalse);

        // Simula queda de rede
        mockRepository.shouldThrow = true;
        final offlineProvider = PortfolioProvider(
          mockRepository,
          null,
          cache,
          () => 'user-1',
        );

        await offlineProvider.loadSummary(tagId: 'tag-a');
        await offlineProvider.loadCustodyPositions(tagId: 'tag-a');

        expect(offlineProvider.status, equals(PortfolioStatus.success));
        expect(offlineProvider.custodyStatus, equals(PortfolioStatus.success));
        expect(offlineProvider.isOfflineCache, isTrue);
        expect(offlineProvider.lastSyncedAt, equals(fixedNow));
        expect(offlineProvider.summary?.totalEquity, equals(10000.0));
        expect(offlineProvider.custodyPositions.length, equals(1));
        expect(offlineProvider.custodyPositions.first.ticker, equals('ITUB4'));
      });

      test('mantém estado de erro quando falha rede e não há snapshot em cache', () async {
        mockRepository.shouldThrow = true;
        await cachedProvider.loadSummary(tagId: 'tag-empty');

        expect(cachedProvider.status, equals(PortfolioStatus.error));
        expect(cachedProvider.isOfflineCache, isFalse);
      });

      test('reset limpa todo o estado em memória incluindo isOfflineCache', () async {
        await cachedProvider.loadSummary();
        cachedProvider.reset();

        expect(cachedProvider.status, equals(PortfolioStatus.initial));
        expect(cachedProvider.summary, isNull);
        expect(cachedProvider.globalSummary, isNull);
        expect(cachedProvider.custodyPositions, isEmpty);
        expect(cachedProvider.isOfflineCache, isFalse);
        expect(cachedProvider.lastSyncedAt, isNull);
      });
    });

    group('CRUD Manual Multi-Classe', () {
      test('loadManualTrades carrega lista e trata erro', () async {
        mockRepository.manualTradesToReturn = [
          Trade(
            id: 't-1',
            userId: 'u-1',
            ticker: 'IVVB11',
            side: 'COMPRA',
            tradeDate: DateTime(2026, 5, 10),
            quantity: 10,
            price: 300,
            broker: 'Manual',
            assetClass: 'Internacional',
            createdAt: DateTime(2026, 5, 10),
          ),
        ];

        await provider.loadManualTrades();
        expect(provider.manualTrades.length, equals(1));
        expect(provider.manualTradesError, isNull);

        mockRepository.shouldThrow = true;
        await provider.loadManualTrades();
        expect(provider.manualTradesError, isNotNull);
      });

      test('preserva manualTrades quando mutação falha e atualiza após sucesso', () async {
        mockRepository.manualTradesToReturn = [
          Trade(
            id: 't-1',
            userId: 'u-1',
            ticker: 'PETR4',
            side: 'COMPRA',
            tradeDate: DateTime(2026, 5, 10),
            quantity: 10,
            price: 30,
            broker: 'Manual',
            assetClass: 'Ações BR',
            createdAt: DateTime(2026, 5, 10),
          ),
        ];
        await provider.loadManualTrades();
        expect(provider.manualTrades.length, equals(1));

        // Falha na mutação preserva lista existente
        mockRepository.shouldThrow = true;
        final okFail = await provider.updateManualTrade(
          id: 't-1',
          ticker: 'PETR4',
          side: 'COMPRA',
          tradeDate: DateTime(2026, 5, 10),
          quantity: 20,
          price: 31,
          broker: 'XP',
        );
        expect(okFail, isFalse);
        expect(provider.tradeStatus, equals(TradeStatus.error));
        expect(provider.manualTrades.length, equals(1));

        // Sucesso na mutação executa refresh
        mockRepository.shouldThrow = false;
        mockRepository.summaryToReturn = PortfolioSummary(
          totalEquity: 1000,
          grossYieldPercentage: 5,
          accumulatedDividends: 0,
          monthlyProjection: 0,
        );
        mockRepository.evolutionToReturn = const PortfolioEvolution(monthlyData: []);
        final okUpdate = await provider.updateManualTrade(
          id: 't-1',
          ticker: 'PETR4',
          side: 'COMPRA',
          tradeDate: DateTime(2026, 5, 10),
          quantity: 20,
          price: 31,
          broker: 'XP',
        );
        expect(okUpdate, isTrue);
        expect(provider.tradeStatus, equals(TradeStatus.success));
        expect(mockRepository.summaryTagCalls.length, greaterThanOrEqualTo(1));

        final okDelete = await provider.deleteManualTrade('t-1');
        expect(okDelete, isTrue);
        expect(provider.manualTrades, isEmpty);
      });
    });
  });
}

class _InMemoryStorage extends Fake implements FlutterSecureStorage {
  final Map<String, String> _data = {};

  @override
  Future<void> write({
    required String key,
    required String? value,
    IOSOptions? iOptions,
    AndroidOptions? aOptions,
    LinuxOptions? lOptions,
    WebOptions? webOptions,
    MacOsOptions? mOptions,
    WindowsOptions? wOptions,
  }) async {
    if (value == null) {
      _data.remove(key);
    } else {
      _data[key] = value;
    }
  }

  @override
  Future<String?> read({
    required String key,
    IOSOptions? iOptions,
    AndroidOptions? aOptions,
    LinuxOptions? lOptions,
    WebOptions? webOptions,
    MacOsOptions? mOptions,
    WindowsOptions? wOptions,
  }) async =>
      _data[key];

  @override
  Future<void> delete({
    required String key,
    IOSOptions? iOptions,
    AndroidOptions? aOptions,
    LinuxOptions? lOptions,
    WebOptions? webOptions,
    MacOsOptions? mOptions,
    WindowsOptions? wOptions,
  }) async {
    _data.remove(key);
  }

  @override
  Future<Map<String, String>> readAll({
    IOSOptions? iOptions,
    AndroidOptions? aOptions,
    LinuxOptions? lOptions,
    WebOptions? webOptions,
    MacOsOptions? mOptions,
    WindowsOptions? wOptions,
  }) async =>
      Map<String, String>.from(_data);
}
