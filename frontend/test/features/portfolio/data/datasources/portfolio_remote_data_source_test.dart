import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/api/api_client.dart';
import 'package:frontend/src/features/portfolio/data/datasources/portfolio_remote_data_source.dart';

typedef _MockDioHandler = Future<({int statusCode, String body})> Function(
  RequestOptions options,
);

class _MockHttpClientAdapter implements HttpClientAdapter {
  _MockHttpClientAdapter(this.handler);
  final _MockDioHandler handler;

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    final result = await handler(options);
    return ResponseBody.fromString(
      result.body,
      result.statusCode,
      headers: {
        Headers.contentTypeHeader: [Headers.jsonContentType],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

class _FakeTokenProvider implements TokenProvider {
  _FakeTokenProvider(this.token);
  final String? token;

  @override
  Future<String?> getPersistedToken() async => token;
}

class _EmptySecureStorage extends FlutterSecureStorage {
  const _EmptySecureStorage();

  @override
  Future<String?> read({
    required String key,
    AppleOptions? iOptions,
    AndroidOptions? aOptions,
    LinuxOptions? lOptions,
    WebOptions? webOptions,
    MacOsOptions? mOptions,
    WindowsOptions? wOptions,
  }) async =>
      null;
}

ApiClient _buildTestApiClient(_MockDioHandler handler, {String? token}) {
  const baseUrl = 'http://localhost:8080';
  final dio = Dio(BaseOptions(baseUrl: baseUrl));
  dio.httpClientAdapter = _MockHttpClientAdapter(handler);
  final client = ApiClient(
    baseUrl: baseUrl,
    dio: dio,
    storage: const _EmptySecureStorage(),
  );
  if (token != null) {
    client.setTokenProvider(_FakeTokenProvider(token));
  }
  return client;
}

void main() {
  group('PortfolioRemoteDataSource', () {
    const tBaseUrl = 'http://localhost:8080';

    test('deve retornar a lista de posições e o metadado priceUpdatedAt com status 200', () async {
      final jsonResponse = {
        'data': [
          {
            'ticker': 'PETR4',
            'quantity': '100.00',
            'averagePrice': '30.00',
            'currentPrice': '35.00',
            'marketValue': '3500.00',
            'gainLossPercentage': '16.67',
            'priceSource': 'LIVE',
            'priceUpdatedAt': '2026-05-30T18:00:00Z',
          }
        ],
        'meta': {
          'priceUpdatedAt': '2026-05-30T18:00:00Z',
        }
      };

      final apiClient = _buildTestApiClient((options) async {
        expect(options.uri.toString(), equals('$tBaseUrl/api/v1/portfolios/custody'));
        expect(options.method, equals('GET'));
        expect(options.headers['Authorization'], equals('Bearer test-token'));
        expect(options.headers['X-Correlation-ID'], isNotEmpty);
        return (statusCode: 200, body: jsonEncode(jsonResponse));
      }, token: 'test-token');

      final dataSource = PortfolioRemoteDataSource(apiClient: apiClient);

      final result = await dataSource.getCustodyPositions(token: 'test-token');

      expect(result.positions.length, equals(1));
      expect(result.positions[0].ticker, equals('PETR4'));
      expect(result.metaPriceUpdatedAt, equals(DateTime.parse('2026-05-30T18:00:00Z')));
      expect(result.untaggedAssetsCount, equals(0));
      expect(result.untaggedTickers, isEmpty);
    });

    test('deve repassar query param tagId e extrair metadados de ativos sem tag na custódia', () async {
      final jsonResponse = {
        'data': [
          {
            'ticker': 'PETR4',
            'quantity': '100.00',
            'averagePrice': '30.00',
            'currentPrice': '35.00',
            'marketValue': '3500.00',
            'gainLossPercentage': '16.67',
            'priceSource': 'LIVE',
            'priceUpdatedAt': '2026-05-30T18:00:00Z',
          }
        ],
        'meta': {
          'priceUpdatedAt': '2026-05-30T18:00:00Z',
          'untaggedAssetsCount': 2,
          'untaggedTickers': ['VALE3', 'ITUB4'],
        }
      };

      final apiClient = _buildTestApiClient((options) async {
        expect(options.uri.toString(), equals('$tBaseUrl/api/v1/portfolios/custody?tagId=tag-1'));
        return (statusCode: 200, body: jsonEncode(jsonResponse));
      }, token: 'test-token');

      final dataSource = PortfolioRemoteDataSource(apiClient: apiClient);
      final result = await dataSource.getCustodyPositions(token: 'test-token', tagId: 'tag-1');

      expect(result.positions.length, equals(1));
      expect(result.untaggedAssetsCount, equals(2));
      expect(result.untaggedTickers, equals(['VALE3', 'ITUB4']));
    });

    test('deve enviar query param tagId em getSummary e getPortfolioEvolution', () async {
      final requestedUrls = <String>[];
      final apiClient = _buildTestApiClient((options) async {
        requestedUrls.add(options.uri.toString());
        if (options.path.endsWith('/summary')) {
          return (
            statusCode: 200,
            body: jsonEncode({
              'totalEquity': 5000.0,
              'grossYieldPercentage': 10.0,
              'accumulatedDividends': 250.0,
              'monthlyProjection': 40.0,
            }),
          );
        }
        return (
          statusCode: 200,
          body: jsonEncode({
            'monthlyData': [
              {'month': '2026-05', 'totalContributions': 1000.0, 'totalDividends': 50.0},
            ],
          }),
        );
      }, token: 't');

      final dataSource = PortfolioRemoteDataSource(apiClient: apiClient);
      final summary = await dataSource.getSummary(token: 't', tagId: 'tag-1');
      final evolution = await dataSource.getPortfolioEvolution(token: 't', tagId: 'tag-1');

      expect(requestedUrls, equals([
        '$tBaseUrl/api/v1/portfolios/summary?tagId=tag-1',
        '$tBaseUrl/api/v1/portfolios/evolution?tagId=tag-1',
      ]));
      expect(summary.totalEquity, equals(5000.0));
      expect(evolution.monthlyData.length, equals(1));
    });

    test('deve lançar Exception se o statusCode for diferente de 200', () async {
      final apiClient = _buildTestApiClient(
        (_) async => (statusCode: 500, body: 'Internal Server Error'),
        token: 'test-token',
      );

      final dataSource = PortfolioRemoteDataSource(apiClient: apiClient);

      expect(
        () => dataSource.getCustodyPositions(token: 'test-token'),
        throwsException,
      );
    });

    test('getManualTrades retorna lista de TradeModel mapeando assetClass e profileId', () async {
      final apiClient = _buildTestApiClient((options) async {
        expect(options.method, equals('GET'));
        expect(options.uri.toString(), equals('$tBaseUrl/api/v1/trades/manual'));
        expect(options.headers['Authorization'], equals('Bearer tok'));
        return (
          statusCode: 200,
          body: jsonEncode([
            {
              'id': 'id-1',
              'userId': 'u-1',
              'profileId': 'prof-1',
              'ticker': 'IVVB11',
              'side': 'COMPRA',
              'tradeDate': '2026-05-10',
              'quantity': 10,
              'price': 310.5,
              'broker': 'Manual',
              'assetClass': 'Internacional',
              'createdAt': '2026-05-10T10:00:00Z',
            }
          ]),
        );
      }, token: 'tok');

      final dataSource = PortfolioRemoteDataSource(apiClient: apiClient);
      final trades = await dataSource.getManualTrades(token: 'tok');

      expect(trades.length, equals(1));
      expect(trades[0].id, equals('id-1'));
      expect(trades[0].profileId, equals('prof-1'));
      expect(trades[0].assetClass, equals('Internacional'));
    });

    test('createManualTrade envia assetClass e profileId e trata 404 e 409', () async {
      final apiClient = _buildTestApiClient((options) async {
        expect(options.method, equals('POST'));
        expect(options.uri.toString(), equals('$tBaseUrl/api/v1/trades/manual'));
        final body = options.data as Map<String, dynamic>;
        expect(body['assetClass'], equals('Criptoativos'));
        expect(body['profileId'], equals('prof-1'));
        return (
          statusCode: 201,
          body: jsonEncode({
            'id': 'id-2',
            'userId': 'u-1',
            'profileId': 'prof-1',
            'ticker': 'BTC',
            'side': 'COMPRA',
            'tradeDate': '2026-05-10',
            'quantity': 0.05,
            'price': 350000,
            'broker': 'Manual',
            'assetClass': 'Criptoativos',
            'createdAt': '2026-05-10T10:00:00Z',
          }),
        );
      }, token: 'tok');

      final dataSource = PortfolioRemoteDataSource(apiClient: apiClient);
      final created = await dataSource.createManualTrade(
        ticker: 'BTC',
        side: 'COMPRA',
        tradeDate: DateTime(2026, 5, 10),
        quantity: 0.05,
        price: 350000,
        broker: 'Manual',
        assetClass: 'Criptoativos',
        profileId: 'prof-1',
        token: 'tok',
      );
      expect(created.assetClass, equals('Criptoativos'));

      final notFoundDs = PortfolioRemoteDataSource(
        apiClient: _buildTestApiClient((_) async => (statusCode: 404, body: '')),
      );
      expect(
        () => notFoundDs.createManualTrade(
          ticker: 'BTC',
          side: 'COMPRA',
          tradeDate: DateTime(2026, 5, 10),
          quantity: 1,
          price: 100,
          broker: 'Manual',
          profileId: 'missing',
        ),
        throwsException,
      );
    });

    test('updateManualTrade e deleteManualTrade enviam PUT e DELETE e tratam 404/409', () async {
      final putDs = PortfolioRemoteDataSource(
        apiClient: _buildTestApiClient((options) async {
          expect(options.method, equals('PUT'));
          expect(options.uri.toString(), equals('$tBaseUrl/api/v1/trades/manual/id-1'));
          return (
            statusCode: 200,
            body: jsonEncode({
              'id': 'id-1',
              'userId': 'u-1',
              'ticker': 'PETR4',
              'side': 'COMPRA',
              'tradeDate': '2026-05-11',
              'quantity': 20,
              'price': 32,
              'broker': 'XP',
              'assetClass': 'Ações BR',
              'createdAt': '2026-05-10T10:00:00Z',
            }),
          );
        }),
      );
      final updated = await putDs.updateManualTrade(
        id: 'id-1',
        ticker: 'PETR4',
        side: 'COMPRA',
        tradeDate: DateTime(2026, 5, 11),
        quantity: 20,
        price: 32,
        broker: 'XP',
        assetClass: 'Ações BR',
      );
      expect(updated.quantity, equals(20));

      final deleteDs = PortfolioRemoteDataSource(
        apiClient: _buildTestApiClient((options) async {
          expect(options.method, equals('DELETE'));
          expect(options.uri.toString(), equals('$tBaseUrl/api/v1/trades/manual/id-1'));
          return (statusCode: 204, body: '');
        }),
      );
      await deleteDs.deleteManualTrade(id: 'id-1');

      final conflictDs = PortfolioRemoteDataSource(
        apiClient: _buildTestApiClient((_) async => (statusCode: 409, body: '')),
      );
      expect(
        () => conflictDs.updateManualTrade(
          id: 'id-1',
          ticker: 'PETR4',
          side: 'COMPRA',
          tradeDate: DateTime(2026, 5, 11),
          quantity: 20,
          price: 32,
          broker: 'XP',
        ),
        throwsException,
      );

      final deleteNotFoundDs = PortfolioRemoteDataSource(
        apiClient: _buildTestApiClient((_) async => (statusCode: 404, body: '')),
      );
      await expectLater(
        () => deleteNotFoundDs.deleteManualTrade(id: 'missing-id'),
        throwsA(
          isA<Exception>().having(
            (e) => e.toString(),
            'message',
            contains('Operação não encontrada.'),
          ),
        ),
      );
    });

    test('createManualTrade trata 409 e erro de rede sem response', () async {
      final conflictDs = PortfolioRemoteDataSource(
        apiClient: _buildTestApiClient((_) async => (statusCode: 409, body: '')),
      );
      await expectLater(
        () => conflictDs.createManualTrade(
          ticker: 'PETR4',
          side: 'COMPRA',
          tradeDate: DateTime(2026, 5, 11),
          quantity: 10,
          price: 30,
          broker: 'XP',
        ),
        throwsA(
          isA<Exception>().having(
            (e) => e.toString(),
            'message',
            contains('Operação duplicada detectada.'),
          ),
        ),
      );

      final dio = Dio(BaseOptions(baseUrl: tBaseUrl));
      dio.interceptors.add(
        InterceptorsWrapper(
          onRequest: (options, handler) => handler.reject(
            DioException(
              requestOptions: options,
              type: DioExceptionType.connectionError,
            ),
          ),
        ),
      );
      final networkErrorDs = PortfolioRemoteDataSource(
        apiClient: ApiClient(
          baseUrl: tBaseUrl,
          dio: dio,
          storage: const _EmptySecureStorage(),
        ),
      );
      await expectLater(
        () => networkErrorDs.getSummary(),
        throwsA(
          isA<Exception>().having(
            (e) => e.toString(),
            'message',
            contains('connectionError'),
          ),
        ),
      );
    });
  });
}
