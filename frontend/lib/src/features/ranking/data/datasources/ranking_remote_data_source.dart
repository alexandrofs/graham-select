import 'dart:convert';

import 'package:dio/dio.dart';

import '../../../../core/api/api_client.dart';
import '../models/ranked_company_model.dart';

class RankingRemoteDataSource {
  final ApiClient apiClient;

  const RankingRemoteDataSource({
    required this.apiClient,
  });

  Future<List<RankedCompanyModel>> getRankedCompanies({String? token}) async {
    try {
      final response = await apiClient.get('/api/v1/ranked-companies');
      if (response.statusCode == 200) {
        final raw = response.data;
        final List<dynamic> jsonList = raw is List<dynamic>
            ? raw
            : jsonDecode(raw as String) as List<dynamic>;
        return jsonList
            .map((json) => RankedCompanyModel.fromJson(json))
            .toList();
      }
      throw Exception('Falha ao carregar ranking. Status: ${response.statusCode}');
    } on DioException catch (e) {
      if (e.response != null) {
        throw Exception(
          'Falha ao carregar ranking. Status: ${e.response!.statusCode}',
        );
      }
      throw Exception('Erro de conexão ou ao processar dados: ${e.message ?? e.type.name}');
    } catch (e) {
      throw Exception('Erro de conexão ou ao processar dados: $e');
    }
  }
}
