import 'dart:convert';

import 'package:dio/dio.dart';

import '../../../../core/api/api_client.dart';
import '../models/graham_recommendation_model.dart';

class GrahamRecommendationRemoteDataSource {
  final ApiClient apiClient;

  const GrahamRecommendationRemoteDataSource({
    required this.apiClient,
  });

  Map<String, dynamic>? _buildTagQuery(String? tagId) {
    final normalized = tagId?.trim();
    if (normalized == null || normalized.isEmpty) {
      return null;
    }
    return {'tagId': normalized};
  }

  Exception _mapStatusError(int? statusCode, String defaultMessage) {
    if (statusCode == 403) {
      return Exception('Funcionalidade exclusiva para usuários Premium.');
    }
    if (statusCode == 404) {
      return Exception('Tag selecionada não encontrada.');
    }
    if (statusCode == 429) {
      return Exception(
        'Aguarde alguns segundos antes de solicitar um novo recálculo para esta visão.',
      );
    }
    return Exception('$defaultMessage Status: $statusCode');
  }

  Future<List<GrahamRecommendationModel>> getRecommendations({
    String? token,
    String? tagId,
  }) async {
    try {
      final response = await apiClient.get(
        '/api/v1/graham-recommendations',
        queryParameters: _buildTagQuery(tagId),
      );
      if (response.statusCode == 200) {
        final raw = response.data;
        final List<dynamic> jsonList = raw is List<dynamic>
            ? raw
            : jsonDecode(raw as String) as List<dynamic>;
        return jsonList
            .map((json) => GrahamRecommendationModel.fromJson(json))
            .toList();
      }
      throw _mapStatusError(
        response.statusCode,
        'Falha ao obter recomendações de Graham.',
      );
    } on DioException catch (e) {
      if (e.response != null) {
        throw _mapStatusError(
          e.response!.statusCode,
          'Falha ao obter recomendações de Graham.',
        );
      }
      throw Exception('Erro de conexão ou ao processar dados: ${e.message ?? e.type.name}');
    }
  }

  Future<void> triggerCalculation({
    String? token,
    String? tagId,
  }) async {
    try {
      final response = await apiClient.post(
        '/api/v1/graham-recommendations/trigger',
        queryParameters: _buildTagQuery(tagId),
      );
      if (response.statusCode == 202) {
        return;
      }
      throw _mapStatusError(
        response.statusCode,
        'Falha ao solicitar cálculo.',
      );
    } on DioException catch (e) {
      if (e.response != null) {
        throw _mapStatusError(
          e.response!.statusCode,
          'Falha ao solicitar cálculo.',
        );
      }
      throw Exception('Erro de conexão ao disparar cálculo: ${e.message ?? e.type.name}');
    }
  }
}
