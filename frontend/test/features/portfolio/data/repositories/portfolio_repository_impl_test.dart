import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/api/api_client.dart';
import 'package:frontend/src/features/portfolio/data/datasources/portfolio_remote_data_source.dart';
import 'package:frontend/src/features/portfolio/data/models/custody_position_model.dart';
import 'package:frontend/src/features/portfolio/data/models/monthly_evolution_model.dart';
import 'package:frontend/src/features/portfolio/data/models/portfolio_summary_model.dart';
import 'package:frontend/src/features/portfolio/data/repositories/portfolio_repository_impl.dart';

class FakeApiClient extends ApiClient {
  FakeApiClient() : super(baseUrl: 'http://localhost:8080');
}

class MockPortfolioRemoteDataSource extends PortfolioRemoteDataSource {
  ({
    List<CustodyPositionModel> positions,
    DateTime? metaPriceUpdatedAt,
    int untaggedAssetsCount,
    List<String> untaggedTickers,
  })? responseToReturn;
  PortfolioEvolutionModel? evolutionResponseToReturn;
  PortfolioSummaryModel? summaryResponseToReturn;
  String? capturedTagId;

  MockPortfolioRemoteDataSource() : super(apiClient: FakeApiClient());

  @override
  Future<PortfolioSummaryModel> getSummary({String? tagId, String? profileId}) async {
    capturedTagId = tagId;
    if (summaryResponseToReturn != null) {
      return summaryResponseToReturn!;
    }
    throw UnimplementedError();
  }

  @override
  Future<({
    List<CustodyPositionModel> positions,
    DateTime? metaPriceUpdatedAt,
    int untaggedAssetsCount,
    List<String> untaggedTickers,
  })> getCustodyPositions({String? tagId, String? profileId}) async {
    capturedTagId = tagId;
    if (responseToReturn != null) {
      return responseToReturn!;
    }
    throw UnimplementedError();
  }

  @override
  Future<PortfolioEvolutionModel> getPortfolioEvolution({
    String? tagId,
    String? profileId,
  }) async {
    capturedTagId = tagId;
    if (evolutionResponseToReturn != null) {
      return evolutionResponseToReturn!;
    }
    throw UnimplementedError();
  }
}

void main() {
  group('PortfolioRepositoryImpl', () {
    late MockPortfolioRemoteDataSource mockRemoteDataSource;
    late PortfolioRepositoryImpl repository;

    setUp(() {
      mockRemoteDataSource = MockPortfolioRemoteDataSource();
      repository = PortfolioRepositoryImpl(mockRemoteDataSource);
    });

    test('deve repassar tagId e retornar posições de custódia do RemoteDataSource', () async {
      final tDate = DateTime.utc(2026, 5, 30, 18, 0, 0);
      final tResponse = (
        positions: [
          const CustodyPositionModel(
            ticker: 'PETR4',
            quantity: 10.0,
            averagePrice: 30.0,
            currentPrice: 35.0,
            marketValue: 350.0,
            gainLossPercentage: 16.67,
            priceSource: 'LIVE',
            assetClass: 'Ações',
          )
        ],
        metaPriceUpdatedAt: tDate,
        untaggedAssetsCount: 1,
        untaggedTickers: const ['VALE3'],
      );

      mockRemoteDataSource.responseToReturn = tResponse;

      final result = await repository.getCustodyPositions(tagId: 'tag-abc');

      expect(mockRemoteDataSource.capturedTagId, equals('tag-abc'));
      expect(result.positions.length, equals(1));
      expect(result.positions[0].ticker, equals('PETR4'));
      expect(result.metaPriceUpdatedAt, equals(tDate));
      expect(result.untaggedAssetsCount, equals(1));
      expect(result.untaggedTickers, equals(['VALE3']));
    });

    test('deve repassar tagId em getSummary e getPortfolioEvolution', () async {
      mockRemoteDataSource.summaryResponseToReturn = PortfolioSummaryModel(
        totalEquity: 2000.0,
        grossYieldPercentage: 5.0,
        accumulatedDividends: 100.0,
        monthlyProjection: 10.0,
      );
      mockRemoteDataSource.evolutionResponseToReturn = const PortfolioEvolutionModel(monthlyData: []);

      final summary = await repository.getSummary(tagId: 'tag-1');
      expect(summary.totalEquity, equals(2000.0));
      expect(mockRemoteDataSource.capturedTagId, equals('tag-1'));

      await repository.getPortfolioEvolution(tagId: 'tag-2');
      expect(mockRemoteDataSource.capturedTagId, equals('tag-2'));
    });
  });
}
