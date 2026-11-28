import 'dart:convert';

import 'package:dio/dio.dart';

import '../../../../core/api/api_client.dart';
import '../../domain/entities/app_file.dart';
import '../models/upload_response_model.dart';
import '../models/upload_status_response_model.dart';

class UploadRemoteDataSource {
  final ApiClient apiClient;

  const UploadRemoteDataSource({
    required this.apiClient,
  });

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
    return <String, dynamic>{};
  }

  Future<UploadResponseModel> _postMultipart(
    String path,
    AppFile file, {
    String? profileId,
    required String errorPrefix,
  }) async {
    try {
      final formData = FormData.fromMap({
        'file': MultipartFile.fromBytes(file.bytes, filename: file.name),
        if (profileId != null && profileId.trim().isNotEmpty)
          'profileId': profileId.trim(),
      });
      final response = await apiClient.post(path, data: formData);
      return UploadResponseModel.fromJson(
        _asMap(response.data),
        response.statusCode ?? 200,
      );
    } on DioException catch (e) {
      if (e.response != null) {
        return UploadResponseModel.fromJson(
          _asMap(e.response!.data),
          e.response!.statusCode ?? 500,
        );
      }
      throw Exception('$errorPrefix: ${e.message ?? e.type.name}');
    } catch (e) {
      throw Exception('$errorPrefix: $e');
    }
  }

  Future<UploadResponseModel> uploadFile(AppFile file, {String? token}) =>
      _postMultipart(
        '/api/v1/upload-financial-data',
        file,
        errorPrefix: 'Erro ao fazer upload',
      );

  Future<UploadResponseModel> uploadB3File(
    AppFile file, {
    String? token,
    String? profileId,
  }) =>
      _postMultipart(
        '/api/v1/upload/b3',
        file,
        profileId: profileId,
        errorPrefix: 'Erro ao fazer upload B3',
      );

  Future<UploadResponseModel> uploadBrokerageNoteFile(
    AppFile file, {
    String? token,
    String? profileId,
  }) =>
      _postMultipart(
        '/api/v1/upload/brokerage-note',
        file,
        profileId: profileId,
        errorPrefix: 'Erro ao fazer upload da nota de corretagem',
      );

  Future<UploadStatusResponseModel> fetchB3UploadStatus(
    String correlationId, {
    String? token,
  }) async {
    try {
      final response =
          await apiClient.get('/api/v1/upload/b3/status/$correlationId');
      return UploadStatusResponseModel.fromJson(_asMap(response.data));
    } on DioException catch (e) {
      if (e.response?.statusCode == 404) {
        throw Exception('Status de processamento não encontrado.');
      }
      throw Exception(
        'Erro ao consultar status do upload B3: ${e.response?.statusCode ?? e.type.name}',
      );
    } catch (e) {
      throw Exception('Erro ao consultar status do upload B3: $e');
    }
  }
}
