import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';

import '../../../../core/api/api_client.dart';
import '../../domain/entities/market_quarantine.dart';
import '../models/market_quarantine_model.dart';

class MarketQuarantineRemoteDataSource {
  const MarketQuarantineRemoteDataSource({required this.apiClient});

  final ApiClient apiClient;

  static const String listPath = '/api/v1/market/tickers/quarantines';

  static String overridePath(String ticker) =>
      '/api/v1/market/tickers/${Uri.encodeComponent(ticker)}/override-quarantine';

  Future<List<MarketQuarantine>> listMine() async {
    debugPrint('[MarketQuarantineRemoteDataSource] Requesting GET $listPath');
    try {
      final response = await apiClient.get(listPath);
      final data = response.data;
      if (response.statusCode == 200 && data is List) {
        return data
            .whereType<Map>()
            .map(
              (item) => MarketQuarantineModel.fromJson(
                Map<String, dynamic>.from(item),
              ),
            )
            .whereType<MarketQuarantine>()
            .toList();
      }
      throw _mapStatus(response.statusCode);
    } on MarketQuarantineException catch (e, stackTrace) {
      debugPrint(
        '[MarketQuarantineRemoteDataSource] ERROR on GET $listPath: $e\n$stackTrace',
      );
      rethrow;
    } on DioException catch (e, stackTrace) {
      debugPrint(
        '[MarketQuarantineRemoteDataSource] ERROR on GET $listPath: $e\n$stackTrace',
      );
      throw _mapStatus(e.response?.statusCode);
    } catch (e, stackTrace) {
      debugPrint(
        '[MarketQuarantineRemoteDataSource] ERROR unexpected on list: $e\n$stackTrace',
      );
      throw const MarketQuarantineException(MarketQuarantineFailure.generic);
    }
  }

  Future<void> overrideQuarantine(String ticker) async {
    final path = overridePath(ticker);
    debugPrint('[MarketQuarantineRemoteDataSource] Requesting POST $path');
    try {
      final response = await apiClient.post(path);
      if (response.statusCode == 200) return;
      throw _mapStatus(response.statusCode);
    } on MarketQuarantineException catch (e, stackTrace) {
      debugPrint(
        '[MarketQuarantineRemoteDataSource] ERROR on POST $path: $e\n$stackTrace',
      );
      rethrow;
    } on DioException catch (e, stackTrace) {
      debugPrint(
        '[MarketQuarantineRemoteDataSource] ERROR on POST $path: $e\n$stackTrace',
      );
      throw _mapStatus(e.response?.statusCode);
    } catch (e, stackTrace) {
      debugPrint(
        '[MarketQuarantineRemoteDataSource] ERROR unexpected on override: $e\n$stackTrace',
      );
      throw const MarketQuarantineException(MarketQuarantineFailure.generic);
    }
  }

  MarketQuarantineException _mapStatus(int? status) {
    if (status == 404) {
      return const MarketQuarantineException(MarketQuarantineFailure.notFound);
    }
    if (status == 403) {
      return const MarketQuarantineException(MarketQuarantineFailure.forbidden);
    }
    return const MarketQuarantineException(MarketQuarantineFailure.generic);
  }
}
