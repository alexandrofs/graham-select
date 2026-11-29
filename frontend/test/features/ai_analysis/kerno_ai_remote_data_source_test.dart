import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/api/api_client.dart';
import 'package:frontend/src/features/ai_analysis/data/datasources/kerno_ai_remote_data_source.dart';
import 'package:frontend/src/features/ai_analysis/data/models/kerno_ai_models.dart';
import 'package:frontend/src/features/ai_analysis/domain/entities/kerno_ai_diagnostic.dart';

class _FakeApiClient extends Fake implements ApiClient {
  Future<Response> Function(String path)? onGet;
  Future<Response> Function(String path, dynamic data, Options? options)?
      onPost;

  @override
  Future<Response> get(
    String path, {
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) {
    return onGet!(path);
  }

  @override
  Future<Response> post(
    String path, {
    dynamic data,
    Map<String, dynamic>? queryParameters,
    Options? options,
    CancelToken? cancelToken,
  }) {
    return onPost!(path, data, options);
  }
}

Map<String, dynamic> _diagnosticJson({
  Object? totalNetWorth = 420000.0,
  Object? grade = 8.1,
}) {
  return <String, dynamic>{
    'diagnosticId': 10,
    'source': 'LLM',
    'isCached': true,
    'isFreeTier': false,
    'blocks': <String, dynamic>{
      'resumoExecutivo': 'Resumo 91,6%.',
      'pontosFortes': 'Fortes.',
      'alertasDeRiscoEConcentracao': 'Alertas.',
      'racionalDoPlanoDeAporte': 'Racional.',
    },
    'localMetrics': <String, dynamic>{
      'totalNetWorthBrl': totalNetWorth,
      'assetCount': 18,
      'weightedAverageGrade': grade,
      'quarantineValueBrl': '46200.00',
      'zeroSales': true,
    },
    'usage': <String, dynamic>{
      'dailyCallsUsed': 1,
      'dailyLimit': 5,
      'monthlyCallsUsed': 3,
      'monthlyLimit': 30,
      'usageDateUtc': '2026-11-29',
    },
    'feedbackRating': 'USEFUL',
    'generatedAt': '2026-11-21T16:42:00Z',
  };
}

void main() {
  late _FakeApiClient apiClient;
  late KernoAiRemoteDataSource dataSource;

  setUp(() {
    apiClient = _FakeApiClient();
    dataSource = KernoAiRemoteDataSource(apiClient: apiClient);
  });

  test('GET 204 (cache miss) retorna null', () async {
    apiClient.onGet = (path) async {
      expect(path, '/api/v1/ai/diagnostic');
      return Response(requestOptions: RequestOptions(path: path), statusCode: 204, data: '');
    };

    expect(await dataSource.fetchCachedDiagnostic(), isNull);
  });

  test('GET 200 faz parse completo do AiDiagnosticResponseDto', () async {
    apiClient.onGet = (path) async => Response(
          requestOptions: RequestOptions(path: path),
          statusCode: 200,
          data: _diagnosticJson(),
        );

    final diagnostic = await dataSource.fetchCachedDiagnostic();

    expect(diagnostic, isNotNull);
    expect(diagnostic!.diagnosticId, 10);
    expect(diagnostic.source, KernoAiSource.llm);
    expect(diagnostic.isCached, isTrue);
    expect(diagnostic.localMetrics.totalNetWorthBrl, 420000.0);
    expect(diagnostic.localMetrics.quarantineValueBrl, 46200.0);
    expect(diagnostic.localMetrics.weightedAverageGrade, 8.1);
    expect(diagnostic.usage!.monthlyCallsUsed, 3);
    expect(diagnostic.feedbackRating, KernoAiFeedbackRating.useful);
    expect(diagnostic.generatedAt, DateTime.utc(2026, 11, 21, 16, 42));
  });

  test('modelo converte valores não finitos/negativos em estado seguro', () {
    final json = _diagnosticJson(totalNetWorth: -5, grade: 'NaN');
    (json['localMetrics'] as Map<String, dynamic>)['quarantineValueBrl'] = 'Infinity';

    final diagnostic = KernoAiDiagnosticModel.fromJson(json);

    expect(diagnostic.localMetrics.totalNetWorthBrl, 0);
    expect(diagnostic.localMetrics.quarantineValueBrl, 0);
    expect(diagnostic.localMetrics.weightedAverageGrade, isNull);
  });

  test('modelo Free pós-trial mantém apenas o Bloco 1', () {
    final diagnostic = KernoAiDiagnosticModel.fromJson(<String, dynamic>{
      'diagnosticId': null,
      'source': 'DETERMINISTIC_FALLBACK',
      'isCached': false,
      'isFreeTier': true,
      'blocks': <String, dynamic>{'resumoExecutivo': 'Resumo local.'},
      'localMetrics': null,
      'usage': null,
    });

    expect(diagnostic.isFreeTier, isTrue);
    expect(diagnostic.isFallback, isTrue);
    expect(diagnostic.blocks.pontosFortes, isNull);
    expect(diagnostic.canReceiveFeedback, isFalse);
    expect(diagnostic.localMetrics.assetCount, 0);
  });

  test('POST usa timeout de recepção acima de 15s e faz parse do fallback', () async {
    apiClient.onPost = (path, data, options) async {
      expect(path, '/api/v1/ai/diagnostic');
      expect(options?.receiveTimeout, greaterThan(const Duration(seconds: 15)));
      final json = _diagnosticJson()
        ..['source'] = 'DETERMINISTIC_FALLBACK'
        ..['diagnosticId'] = null;
      return Response(requestOptions: RequestOptions(path: path), statusCode: 200, data: json);
    };

    final diagnostic = await dataSource.generateDiagnostic();

    expect(diagnostic.isFallback, isTrue);
    expect(diagnostic.diagnosticId, isNull);
  });

  test('POST 429 lança KernoAiQuotaExceededException com último diagnóstico', () async {
    apiClient.onPost = (path, data, options) async {
      final requestOptions = RequestOptions(path: path);
      throw DioException(
        requestOptions: requestOptions,
        response: Response(
          requestOptions: requestOptions,
          statusCode: 429,
          data: <String, dynamic>{
            'status': 429,
            'title': 'AI Rate Limit Exceeded',
            'detail': 'Limite de análises de IA atingido (5/5 diário, 9/30 mensal).',
            'latestDiagnostic': _diagnosticJson(),
          },
        ),
        type: DioExceptionType.badResponse,
      );
    };

    await expectLater(
      dataSource.generateDiagnostic(),
      throwsA(
        isA<KernoAiQuotaExceededException>()
            .having((e) => e.message, 'message', contains('5/5'))
            .having((e) => e.latestDiagnostic?.diagnosticId, 'latest id', 10),
      ),
    );
  });

  test('feedback envia diagnosticId e rating no contrato SM-5', () async {
    apiClient.onPost = (path, data, options) async {
      expect(path, '/api/v1/ai/diagnostic/feedback');
      expect(data, <String, dynamic>{'diagnosticId': 10, 'rating': 'NOT_USEFUL'});
      return Response(requestOptions: RequestOptions(path: path), statusCode: 200, data: <String, dynamic>{});
    };

    await dataSource.submitFeedback(
      diagnosticId: 10,
      rating: KernoAiFeedbackRating.notUseful,
    );
  });

  test('feedback 404 (anti-IDOR) propaga mensagem do ProblemDetail', () async {
    apiClient.onPost = (path, data, options) async {
      final requestOptions = RequestOptions(path: path);
      throw DioException(
        requestOptions: requestOptions,
        response: Response(
          requestOptions: requestOptions,
          statusCode: 404,
          data: <String, dynamic>{'status': 404, 'detail': 'Diagnóstico não encontrado.'},
        ),
        type: DioExceptionType.badResponse,
      );
    };

    await expectLater(
      dataSource.submitFeedback(diagnosticId: 99, rating: KernoAiFeedbackRating.useful),
      throwsA(isA<Exception>().having((e) => e.toString(), 'message', contains('não encontrado'))),
    );
  });
}
