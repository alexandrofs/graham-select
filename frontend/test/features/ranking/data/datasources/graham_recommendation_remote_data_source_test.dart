import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/api/api_client.dart';
import 'package:frontend/src/features/ranking/data/datasources/graham_recommendation_remote_data_source.dart';

class _CapturingHttpAdapter implements HttpClientAdapter {
  _CapturingHttpAdapter(this.handler);

  final Future<({int statusCode, String body})> Function(RequestOptions options)
      handler;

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

class _FakeSecureStorage extends FlutterSecureStorage {
  const _FakeSecureStorage();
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

ApiClient _buildTestApiClient(
  Future<({int statusCode, String body})> Function(RequestOptions options)
      handler,
) {
  final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080'));
  dio.httpClientAdapter = _CapturingHttpAdapter(handler);
  final client = ApiClient(
    baseUrl: 'http://localhost:8080',
    dio: dio,
    storage: const _FakeSecureStorage(),
  );
  client.setTokenProvider(_FakeTokenProvider('jwt'));
  return client;
}

void main() {
  const baseUrl = 'http://localhost:8080/api/v1';

  group('GrahamRecommendationRemoteDataSource', () {
    test('deve incluir query param tagId em getRecommendations e triggerCalculation quando fornecido', () async {
      final urls = <String>[];
      final apiClient = _buildTestApiClient((options) async {
        urls.add(options.uri.toString());
        expect(options.headers['Authorization'], 'Bearer jwt');
        if (options.method == 'GET') {
          return (
            statusCode: 200,
            body: jsonEncode([
              {
                'ticker': 'VALE3',
                'currentPrice': 70.0,
                'intrinsicValue': 90.0,
                'marginOfSafety': 0.28,
                'currentAllocationPct': 5.0,
                'targetAllocationPct': 20.0,
                'allocationGap': 15.0,
                'recommendationScore': 4.2,
              }
            ]),
          );
        }
        return (statusCode: 202, body: '');
      });

      final ds = GrahamRecommendationRemoteDataSource(apiClient: apiClient);
      final list = await ds.getRecommendations(tagId: 'tag-77');
      await ds.triggerCalculation(tagId: 'tag-77');

      expect(urls, [
        '$baseUrl/graham-recommendations?tagId=tag-77',
        '$baseUrl/graham-recommendations/trigger?tagId=tag-77',
      ]);
      expect(list.single.ticker, 'VALE3');
    });

    test('não deve incluir query param tagId quando nulo', () async {
      final urls = <String>[];
      final apiClient = _buildTestApiClient((options) async {
        urls.add(options.uri.toString());
        return (
          statusCode: options.method == 'GET' ? 200 : 202,
          body: options.method == 'GET' ? '[]' : '',
        );
      });

      final ds = GrahamRecommendationRemoteDataSource(apiClient: apiClient);
      await ds.getRecommendations();
      await ds.triggerCalculation();

      expect(urls, [
        '$baseUrl/graham-recommendations',
        '$baseUrl/graham-recommendations/trigger',
      ]);
    });
  });
}
