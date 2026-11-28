import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/api/api_client.dart';

class _CapturingHttpClientAdapter implements HttpClientAdapter {
  final List<RequestOptions> capturedRequests = [];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    capturedRequests.add(options);
    return ResponseBody.fromString(
      jsonEncode({'ok': true}),
      200,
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
  _FakeSecureStorage(this._values);
  final Map<String, String> _values;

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
      _values[key];
}

void main() {
  final uuidV4Pattern = RegExp(
    r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$',
  );

  group('ApiClient', () {
    test('injeta X-Correlation-ID UUIDv4 válido e único em cada requisição', () async {
      final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080'));
      final adapter = _CapturingHttpClientAdapter();
      dio.httpClientAdapter = adapter;

      final client = ApiClient(
        baseUrl: 'http://localhost:8080',
        dio: dio,
        storage: _FakeSecureStorage(const {}),
      );

      await client.get('/api/v1/portfolios/summary');
      await client.post('/api/v1/trades/manual', data: {'ticker': 'PETR4'});

      expect(adapter.capturedRequests, hasLength(2));
      final firstId =
          adapter.capturedRequests[0].headers['X-Correlation-ID'] as String?;
      final secondId =
          adapter.capturedRequests[1].headers['X-Correlation-ID'] as String?;

      expect(firstId, isNotNull);
      expect(secondId, isNotNull);
      expect(uuidV4Pattern.hasMatch(firstId!), isTrue);
      expect(uuidV4Pattern.hasMatch(secondId!), isTrue);
      expect(firstId, isNot(equals(secondId)));
    });

    test('normaliza x-correlation-id case-insensitive e substitui valor inválido ou vazio', () async {
      final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080'));
      final adapter = _CapturingHttpClientAdapter();
      dio.httpClientAdapter = adapter;

      final client = ApiClient(
        baseUrl: 'http://localhost:8080',
        dio: dio,
        storage: _FakeSecureStorage(const {}),
      );

      await client.dio.get(
        '/api/v1/portfolios/summary',
        options: Options(headers: {'x-correlation-id': 'trace-lower-1'}),
      );
      expect(
        adapter.capturedRequests.last.headers['X-Correlation-ID'],
        equals('trace-lower-1'),
      );
      expect(
        adapter.capturedRequests.last.headers.keys
            .where((k) => k.toLowerCase() == 'x-correlation-id'),
        equals(['X-Correlation-ID']),
      );

      await client.dio.get(
        '/api/v1/portfolios/summary',
        options: Options(headers: {'X-Correlation-ID': '   '}),
      );
      expect(
        uuidV4Pattern.hasMatch(
          adapter.capturedRequests.last.headers['X-Correlation-ID'] as String,
        ),
        isTrue,
      );

      await client.dio.get(
        '/api/v1/portfolios/summary',
        options: Options(headers: {'X-Correlation-ID': 'invalid id with spaces!'}),
      );
      expect(
        uuidV4Pattern.hasMatch(
          adapter.capturedRequests.last.headers['X-Correlation-ID'] as String,
        ),
        isTrue,
      );
    });

    test('preserva X-Correlation-ID quando já fornecido na requisição', () async {
      final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080'));
      final adapter = _CapturingHttpClientAdapter();
      dio.httpClientAdapter = adapter;

      final client = ApiClient(
        baseUrl: 'http://localhost:8080',
        dio: dio,
        storage: _FakeSecureStorage(const {}),
      );

      await client.dio.get(
        '/api/v1/portfolios/summary',
        options: Options(headers: {'X-Correlation-ID': 'custom-trace-123'}),
      );

      expect(adapter.capturedRequests, hasLength(1));
      expect(
        adapter.capturedRequests.first.headers['X-Correlation-ID'],
        equals('custom-trace-123'),
      );
    });

    test('injeta Authorization do TokenProvider ou fallback do storage', () async {
      final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080'));
      final adapter = _CapturingHttpClientAdapter();
      dio.httpClientAdapter = adapter;

      final client = ApiClient(
        baseUrl: 'http://localhost:8080',
        dio: dio,
        storage: _FakeSecureStorage({'jwt_token': 'storage-token'}),
      );

      await client.get('/api/v1/users/me');
      expect(
        adapter.capturedRequests.last.headers['Authorization'],
        equals('Bearer storage-token'),
      );

      client.setTokenProvider(_FakeTokenProvider('provider-token'));
      await client.get('/api/v1/users/me');
      expect(
        adapter.capturedRequests.last.headers['Authorization'],
        equals('Bearer provider-token'),
      );
    });

    test('configura timeouts padrão em BaseOptions e repassa Options e CancelToken', () async {
      final defaultClient = ApiClient(
        baseUrl: 'http://localhost:8080',
        storage: _FakeSecureStorage(const {}),
      );
      expect(defaultClient.dio.options.connectTimeout, const Duration(seconds: 15));
      expect(defaultClient.dio.options.receiveTimeout, const Duration(seconds: 60));
      expect(defaultClient.dio.options.sendTimeout, const Duration(seconds: 60));

      final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080'));
      final adapter = _CapturingHttpClientAdapter();
      dio.httpClientAdapter = adapter;

      final client = ApiClient(
        baseUrl: 'http://localhost:8080',
        dio: dio,
        storage: _FakeSecureStorage(const {}),
      );
      final cancelToken = CancelToken();

      await client.post(
        '/api/v1/upload/b3',
        data: {'ok': true},
        queryParameters: {'profileId': 'p1'},
        options: Options(headers: {'X-Custom': '1'}),
        cancelToken: cancelToken,
      );

      final captured = adapter.capturedRequests.last;
      expect(captured.queryParameters['profileId'], 'p1');
      expect(captured.headers['X-Custom'], '1');
      expect(captured.cancelToken, same(cancelToken));
    });
  });
}
