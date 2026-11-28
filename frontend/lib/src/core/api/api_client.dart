import 'dart:math';

import 'package:dio/dio.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Contrato mínimo necessário para obter o token — evita dependência circular
/// com AuthRepository completo.
abstract class TokenProvider {
  Future<String?> getPersistedToken();
}

class ApiClient {
  final Dio dio;
  final FlutterSecureStorage _storage;
  TokenProvider? _tokenProvider;

  ApiClient({
    required String baseUrl,
    Dio? dio,
    FlutterSecureStorage? storage,
  })  : dio = dio ??
            Dio(
              BaseOptions(
                baseUrl: baseUrl,
                connectTimeout: const Duration(seconds: 15),
                receiveTimeout: const Duration(seconds: 60),
                sendTimeout: const Duration(seconds: 60),
              ),
            ),
        _storage = storage ?? const FlutterSecureStorage() {
    _initInterceptors();
  }

  /// Injeta o provider de token após a construção (evita dependência circular)
  void setTokenProvider(TokenProvider provider) {
    _tokenProvider = provider;
  }

  void _initInterceptors() {
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, handler) async {
          String? token;

          // Prefere o provider (com auto-refresh) se disponível
          if (_tokenProvider != null) {
            token = await _tokenProvider!.getPersistedToken();
          } else {
            // Fallback direto ao storage
            token = await _storage.read(key: 'jwt_token');
          }

          if (token != null) {
            options.headers['Authorization'] = 'Bearer $token';
          }

          final correlationEntry = options.headers.entries
              .where((e) => e.key.toLowerCase() == 'x-correlation-id')
              .firstOrNull;
          final existingCorrelationId =
              correlationEntry?.value?.toString().trim();
          if (correlationEntry != null &&
              correlationEntry.key != 'X-Correlation-ID') {
            options.headers.remove(correlationEntry.key);
          }
          if (existingCorrelationId != null &&
              _safeCorrelationId.hasMatch(existingCorrelationId)) {
            options.headers['X-Correlation-ID'] = existingCorrelationId;
          } else {
            options.headers['X-Correlation-ID'] = _generateCorrelationId();
          }

          return handler.next(options);
        },
        onError: (DioException e, handler) {
          if (e.response?.statusCode == 401) {
            // Futuro: Lógica para forçar re-login ou notificar o usuário
          }
          return handler.next(e);
        },
      ),
    );
  }

  static final Random _random = Random.secure();
  static final RegExp _safeCorrelationId = RegExp(r'^[A-Za-z0-9._-]{1,64}$');

  static String _generateCorrelationId() {
    final bytes = List<int>.generate(16, (_) => _random.nextInt(256));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    String hex(int byte) => byte.toRadixString(16).padLeft(2, '0');
    final h = bytes.map(hex).join();
    return '${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20, 32)}';
  }

  // Atalhos para métodos comuns
  Future<Response> get(
    String path, {
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) =>
      dio.get(
        path,
        queryParameters: queryParameters,
        options: options,
        cancelToken: cancelToken,
      );

  Future<Response> post(
    String path, {
    dynamic data,
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) =>
      dio.post(
        path,
        data: data,
        queryParameters: queryParameters,
        options: options,
        cancelToken: cancelToken,
      );

  Future<Response> patch(
    String path, {
    dynamic data,
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) =>
      dio.patch(
        path,
        data: data,
        queryParameters: queryParameters,
        options: options,
        cancelToken: cancelToken,
      );

  Future<Response> put(
    String path, {
    dynamic data,
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) =>
      dio.put(
        path,
        data: data,
        queryParameters: queryParameters,
        options: options,
        cancelToken: cancelToken,
      );

  Future<Response> delete(
    String path, {
    dynamic data,
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) =>
      dio.delete(
        path,
        data: data,
        queryParameters: queryParameters,
        options: options,
        cancelToken: cancelToken,
      );
}
