import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';

import '../../../../core/api/api_client.dart';
import '../../domain/entities/kerno_ai_diagnostic.dart';
import '../models/kerno_ai_models.dart';

/// Fonte remota do Kerno AI (`/api/v1/ai/diagnostic`) via [ApiClient] (`dio`).
class KernoAiRemoteDataSource {
  const KernoAiRemoteDataSource({required this.apiClient});

  final ApiClient apiClient;

  static const String diagnosticPath = '/api/v1/ai/diagnostic';
  static const String feedbackPath = '/api/v1/ai/diagnostic/feedback';

  /// Timeout de recepção do POST acima do teto de 15s do backend, garantindo
  /// que o fallback determinístico do servidor chegue antes de um erro local.
  static const Duration generationReceiveTimeout = Duration(seconds: 25);

  Future<KernoAiDiagnostic?> fetchCachedDiagnostic() async {
    debugPrint('[KernoAiRemoteDataSource] Requesting GET $diagnosticPath');
    try {
      final response = await apiClient.get(diagnosticPath);
      if (response.statusCode == 204) {
        return null;
      }
      if (response.statusCode == 200) {
        final body = _asStringMap(response.data);
        if (body == null) {
          return null;
        }
        return KernoAiDiagnosticModel.fromJson(body);
      }
      throw Exception(
        'Erro ao carregar diagnóstico do Kerno AI: ${response.statusCode}',
      );
    } on DioException catch (e, stackTrace) {
      debugPrint(
        '[KernoAiRemoteDataSource] ERROR on GET $diagnosticPath: $e\n$stackTrace',
      );
      throw _mapDioException(e);
    }
  }

  Future<KernoAiDiagnostic> generateDiagnostic() async {
    debugPrint('[KernoAiRemoteDataSource] Requesting POST $diagnosticPath');
    try {
      final response = await apiClient.post(
        diagnosticPath,
        options: Options(receiveTimeout: generationReceiveTimeout),
      );
      if (response.statusCode == 200) {
        final body = _asStringMap(response.data);
        if (body != null) {
          return KernoAiDiagnosticModel.fromJson(body);
        }
      }
      throw Exception('Resposta inválida ao gerar diagnóstico do Kerno AI.');
    } on DioException catch (e, stackTrace) {
      debugPrint(
        '[KernoAiRemoteDataSource] ERROR on POST $diagnosticPath: $e\n$stackTrace',
      );
      throw _mapDioException(e);
    }
  }

  Future<void> submitFeedback({
    required int diagnosticId,
    required KernoAiFeedbackRating rating,
  }) async {
    debugPrint(
      '[KernoAiRemoteDataSource] Requesting POST $feedbackPath diagnosticId=$diagnosticId',
    );
    try {
      final response = await apiClient.post(
        feedbackPath,
        data: KernoAiDiagnosticModel.feedbackPayload(
          diagnosticId: diagnosticId,
          rating: rating,
        ),
      );
      if (response.statusCode != 200) {
        throw Exception(
          'Erro ao registrar avaliação do Kerno AI: ${response.statusCode}',
        );
      }
    } on DioException catch (e, stackTrace) {
      debugPrint(
        '[KernoAiRemoteDataSource] ERROR on POST $feedbackPath: $e\n$stackTrace',
      );
      throw _mapDioException(e);
    }
  }

  Map<String, dynamic>? _asStringMap(Object? raw) {
    if (raw is Map) {
      return Map<String, dynamic>.from(raw);
    }
    if (raw is String && raw.trim().isNotEmpty) {
      try {
        final decoded = jsonDecode(raw);
        if (decoded is Map) {
          return Map<String, dynamic>.from(decoded);
        }
      } catch (e, stackTrace) {
        debugPrint(
          '[KernoAiRemoteDataSource] WARN failed to decode body: $e\n$stackTrace',
        );
      }
    }
    return null;
  }

  Exception _mapDioException(DioException e) {
    final parsedMap = _asStringMap(e.response?.data);
    final detail = parsedMap == null
        ? null
        : <String>['detail', 'message', 'title']
            .map((key) => parsedMap[key]?.toString().trim())
            .firstWhere(
              (value) => value != null && value.isNotEmpty,
              orElse: () => null,
            );

    if (e.response?.statusCode == 429) {
      final latestJson = parsedMap == null
          ? null
          : _asStringMap(parsedMap['latestDiagnostic']);
      KernoAiDiagnostic? latest;
      if (latestJson != null) {
        try {
          latest = KernoAiDiagnosticModel.fromJson(latestJson);
        } catch (parseError, stackTrace) {
          debugPrint(
            '[KernoAiRemoteDataSource] WARN failed to parse latestDiagnostic: $parseError\n$stackTrace',
          );
        }
      }
      return KernoAiQuotaExceededException(
        message: detail ?? 'Cota diária do Kerno AI esgotada.',
        latestDiagnostic: latest,
      );
    }

    if (detail != null) {
      return Exception(detail);
    }
    return Exception('Erro de comunicação com o servidor.');
  }
}
