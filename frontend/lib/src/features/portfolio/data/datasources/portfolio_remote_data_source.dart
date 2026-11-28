import 'dart:convert';

import 'package:dio/dio.dart';

import '../../../../core/api/api_client.dart';
import '../models/custody_position_model.dart';
import '../models/monthly_evolution_model.dart';
import '../models/portfolio_summary_model.dart';
import '../models/trade_model.dart';

class PortfolioRemoteDataSource {
  final ApiClient apiClient;

  const PortfolioRemoteDataSource({
    required this.apiClient,
  });

  Map<String, dynamic>? _buildPortfolioQuery({String? tagId, String? profileId}) {
    final query = <String, dynamic>{};
    final normalizedTagId = tagId?.trim();
    if (normalizedTagId != null && normalizedTagId.isNotEmpty) {
      query['tagId'] = normalizedTagId;
    }
    final normalizedProfileId = profileId?.trim();
    if (normalizedProfileId != null && normalizedProfileId.isNotEmpty) {
      query['profileId'] = normalizedProfileId;
    }
    return query.isEmpty ? null : query;
  }

  Map<String, dynamic> _asMap(dynamic data) {
    if (data is Map<String, dynamic>) {
      return data;
    }
    if (data is Map) {
      return Map<String, dynamic>.from(data);
    }
    if (data is String && data.trim().isNotEmpty) {
      return jsonDecode(data) as Map<String, dynamic>;
    }
    throw const FormatException('Resposta JSON inválida.');
  }

  List<dynamic> _asList(dynamic data) {
    if (data is List<dynamic>) {
      return data;
    }
    if (data is String && data.trim().isNotEmpty) {
      return jsonDecode(data) as List<dynamic>;
    }
    throw const FormatException('Lista JSON inválida.');
  }

  Future<PortfolioSummaryModel> getSummary({
    String? tagId,
    String? profileId,
  }) async {
    try {
      final response = await apiClient.get(
        '/api/v1/portfolios/summary',
        queryParameters: _buildPortfolioQuery(tagId: tagId, profileId: profileId),
      );
      if (response.statusCode == 200) {
        return PortfolioSummaryModel.fromJson(_asMap(response.data));
      }
      throw Exception('Erro ao buscar resumo do portfólio: ${response.statusCode}');
    } on DioException catch (e) {
      final detail = e.response?.statusCode?.toString() ?? e.type.name;
      throw Exception('Erro ao buscar resumo do portfólio: $detail');
    }
  }

  Future<List<TradeModel>> getManualTrades() async {
    try {
      final response = await apiClient.get('/api/v1/trades/manual');
      if (response.statusCode == 200) {
        return _asList(response.data)
            .map((json) => TradeModel.fromJson(_asMap(json)))
            .toList();
      }
      throw Exception('Erro ao listar operações manuais: ${response.statusCode}');
    } on DioException catch (e) {
      final detail = e.response?.statusCode?.toString() ?? e.type.name;
      throw Exception('Erro ao listar operações manuais: $detail');
    }
  }

  Future<TradeModel> createManualTrade({
    required String ticker,
    required String side,
    required DateTime tradeDate,
    required double quantity,
    required double price,
    required String broker,
    String? assetClass,
    String? profileId,
  }) async {
    final payload = {
      'ticker': ticker,
      'side': side,
      'tradeDate': tradeDate.toIso8601String().split('T')[0],
      'quantity': quantity,
      'price': price,
      'broker': broker,
      if (assetClass != null && assetClass.trim().isNotEmpty)
        'assetClass': assetClass.trim(),
      if (profileId != null && profileId.trim().isNotEmpty)
        'profileId': profileId.trim(),
    };
    try {
      final response = await apiClient.post('/api/v1/trades/manual', data: payload);
      if (response.statusCode == 201) {
        return TradeModel.fromJson(_asMap(response.data));
      }
      throw _mapCreateTradeError(response.statusCode);
    } on DioException catch (e) {
      throw _mapCreateTradeError(e.response?.statusCode);
    }
  }

  Exception _mapCreateTradeError(int? statusCode) {
    if (statusCode == 409) {
      return Exception('Operação duplicada detectada.');
    }
    if (statusCode == 404) {
      return Exception('Perfil familiar não encontrado.');
    }
    return Exception('Erro ao criar operação manual: $statusCode');
  }

  Future<TradeModel> updateManualTrade({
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
    final payload = {
      'ticker': ticker,
      'side': side,
      'tradeDate': tradeDate.toIso8601String().split('T')[0],
      'quantity': quantity,
      'price': price,
      'broker': broker,
      if (assetClass != null && assetClass.trim().isNotEmpty)
        'assetClass': assetClass.trim(),
      if (profileId != null && profileId.trim().isNotEmpty)
        'profileId': profileId.trim(),
    };
    try {
      final response = await apiClient.put('/api/v1/trades/manual/$id', data: payload);
      if (response.statusCode == 200) {
        return TradeModel.fromJson(_asMap(response.data));
      }
      throw _mapUpdateTradeError(response.statusCode);
    } on DioException catch (e) {
      throw _mapUpdateTradeError(e.response?.statusCode);
    }
  }

  Exception _mapUpdateTradeError(int? statusCode) {
    if (statusCode == 409) {
      return Exception('Operação duplicada detectada.');
    }
    if (statusCode == 404) {
      return Exception('Operação ou perfil não encontrado.');
    }
    return Exception('Erro ao atualizar operação manual: $statusCode');
  }

  Future<void> deleteManualTrade({
    required String id,
  }) async {
    try {
      final response = await apiClient.delete('/api/v1/trades/manual/$id');
      if (response.statusCode == 204 || response.statusCode == 200) {
        return;
      }
      throw _mapDeleteTradeError(response.statusCode);
    } on DioException catch (e) {
      throw _mapDeleteTradeError(e.response?.statusCode);
    }
  }

  Exception _mapDeleteTradeError(int? statusCode) {
    if (statusCode == 404) {
      return Exception('Operação não encontrada.');
    }
    return Exception('Erro ao excluir operação manual: $statusCode');
  }

  /// Retorna as posições de custódia, o priceUpdatedAt autoritativo do backend e metadados de ativos sem tag.
  /// O campo [metaPriceUpdatedAt] pode ser null quando todas as posições são CACHE sem data real.
  Future<({
    List<CustodyPositionModel> positions,
    DateTime? metaPriceUpdatedAt,
    int untaggedAssetsCount,
    List<String> untaggedTickers,
  })> getCustodyPositions({String? tagId, String? profileId}) async {
    try {
      final response = await apiClient.get(
        '/api/v1/portfolios/custody',
        queryParameters: _buildPortfolioQuery(tagId: tagId, profileId: profileId),
      );
      if (response.statusCode == 200) {
        final body = _asMap(response.data);
        final data = _asList(body['data']);
        final meta = body['meta'] != null
            ? _asMap(body['meta'])
            : const <String, dynamic>{};

        final positions = data
            .map((json) => CustodyPositionModel.fromJson(_asMap(json)))
            .toList();
        final rawUpdatedAt = meta['priceUpdatedAt'];
        final metaUpdatedAt = rawUpdatedAt is String
            ? DateTime.tryParse(rawUpdatedAt)
            : null;
        final untaggedAssetsCount =
            (meta['untaggedAssetsCount'] as num?)?.toInt() ?? 0;
        final untaggedRaw = meta['untaggedTickers'] as List<dynamic>?;
        final untaggedTickers = untaggedRaw
                ?.map((e) => e.toString().trim().toUpperCase())
                .where((e) => e.isNotEmpty)
                .toList() ??
            const <String>[];

        return (
          positions: positions,
          metaPriceUpdatedAt: metaUpdatedAt,
          untaggedAssetsCount: untaggedAssetsCount,
          untaggedTickers: untaggedTickers,
        );
      }
      throw Exception('Erro ao buscar posições de custódia: ${response.statusCode}');
    } on DioException catch (e) {
      final detail = e.response?.statusCode?.toString() ?? e.type.name;
      throw Exception('Erro ao buscar posições de custódia: $detail');
    }
  }

  Future<PortfolioEvolutionModel> getPortfolioEvolution({
    String? tagId,
    String? profileId,
  }) async {
    try {
      final response = await apiClient.get(
        '/api/v1/portfolios/evolution',
        queryParameters: _buildPortfolioQuery(tagId: tagId, profileId: profileId),
      );
      if (response.statusCode == 200) {
        return PortfolioEvolutionModel.fromJson(_asMap(response.data));
      }
      throw Exception('Erro ao buscar evolução do portfólio: ${response.statusCode}');
    } on DioException catch (e) {
      final detail = e.response?.statusCode?.toString() ?? e.type.name;
      throw Exception('Erro ao buscar evolução do portfólio: $detail');
    }
  }
}
