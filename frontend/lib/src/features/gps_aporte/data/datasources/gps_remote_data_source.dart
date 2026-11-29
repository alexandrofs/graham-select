import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';

import '../../../../core/api/api_client.dart';
import '../../domain/entities/gps_simulation.dart';
import '../models/gps_simulation_models.dart';

class GpsRemoteDataSource {
  const GpsRemoteDataSource({required this.apiClient});

  final ApiClient apiClient;

  static const String simulatePath = '/api/v1/gps/simulate';

  Future<GpsSimulation> simulate(double amount) async {
    debugPrint('[GpsRemoteDataSource] Requesting POST $simulatePath');
    try {
      final response = await apiClient.post(
        simulatePath,
        data: <String, dynamic>{'amount': amount},
      );
      final status = response.statusCode;
      if (status == 200) {
        final data = response.data;
        if (data is Map) {
          return GpsSimulationModel.fromJson(Map<String, dynamic>.from(data));
        }
        throw const GpsRequestException('Resposta inválida da simulação.');
      }
      throw _mapStatus(status, response.data);
    } on GpsSimulationException catch (e, stackTrace) {
      debugPrint('[GpsRemoteDataSource] ERROR on POST $simulatePath: $e\n$stackTrace');
      rethrow;
    } on DioException catch (e, stackTrace) {
      debugPrint('[GpsRemoteDataSource] ERROR on POST $simulatePath: $e\n$stackTrace');
      throw _mapStatus(e.response?.statusCode, e.response?.data);
    } catch (e, stackTrace) {
      debugPrint('[GpsRemoteDataSource] ERROR unexpected on simulate: $e\n$stackTrace');
      throw const GpsRequestException();
    }
  }

  GpsSimulationException _mapStatus(int? status, Object? body) {
    if (status == 404) return const GpsNoPreferencesException();
    if (status == 400 || status == 422) {
      return GpsValidationException(
        _detail(body) ?? 'Valor de aporte inválido.',
      );
    }
    return const GpsRequestException();
  }

  String? _detail(Object? body) {
    Map<String, dynamic>? map;
    if (body is Map) {
      map = Map<String, dynamic>.from(body);
    } else if (body is String && body.trim().isNotEmpty) {
      try {
        final decoded = jsonDecode(body);
        if (decoded is Map) map = Map<String, dynamic>.from(decoded);
      } on FormatException catch (e, stackTrace) {
        debugPrint('[GpsRemoteDataSource] WARN failed to decode error body: $e\n$stackTrace');
      }
    }
    if (map == null) return null;
    for (final key in const ['detail', 'message', 'title']) {
      final candidate = map[key]?.toString().trim();
      if (candidate != null && candidate.isNotEmpty) return candidate;
    }
    return null;
  }
}
