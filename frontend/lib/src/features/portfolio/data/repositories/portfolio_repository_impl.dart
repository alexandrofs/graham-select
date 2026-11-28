import '../../domain/entities/portfolio_summary.dart';
import '../../domain/entities/trade.dart';
import '../../domain/entities/custody_position.dart';
import '../../domain/entities/monthly_evolution.dart';
import '../../domain/repositories/portfolio_repository.dart';
import '../datasources/portfolio_remote_data_source.dart';

class PortfolioRepositoryImpl implements PortfolioRepository {
  final PortfolioRemoteDataSource remoteDataSource;

  PortfolioRepositoryImpl(this.remoteDataSource);

  @override
  Future<List<Trade>> getManualTrades() =>
      remoteDataSource.getManualTrades();

  @override
  Future<PortfolioSummary> getSummary({String? tagId, String? profileId}) =>
      remoteDataSource.getSummary(tagId: tagId, profileId: profileId);

  @override
  Future<Trade> createManualTrade({
    required String ticker,
    required String side,
    required DateTime tradeDate,
    required double quantity,
    required double price,
    required String broker,
    String? assetClass,
    String? profileId,
  }) =>
      remoteDataSource.createManualTrade(
        ticker: ticker,
        side: side,
        tradeDate: tradeDate,
        quantity: quantity,
        price: price,
        broker: broker,
        assetClass: assetClass,
        profileId: profileId,
      );

  @override
  Future<Trade> updateManualTrade({
    required String id,
    required String ticker,
    required String side,
    required DateTime tradeDate,
    required double quantity,
    required double price,
    required String broker,
    String? assetClass,
    String? profileId,
  }) =>
      remoteDataSource.updateManualTrade(
        id: id,
        ticker: ticker,
        side: side,
        tradeDate: tradeDate,
        quantity: quantity,
        price: price,
        broker: broker,
        assetClass: assetClass,
        profileId: profileId,
      );

  @override
  Future<void> deleteManualTrade(String id) =>
      remoteDataSource.deleteManualTrade(id: id);

  @override
  Future<({
    List<CustodyPosition> positions,
    DateTime? metaPriceUpdatedAt,
    int untaggedAssetsCount,
    List<String> untaggedTickers,
  })> getCustodyPositions({String? tagId, String? profileId}) =>
      remoteDataSource.getCustodyPositions(tagId: tagId, profileId: profileId);

  @override
  Future<PortfolioEvolution> getPortfolioEvolution({
    String? tagId,
    String? profileId,
  }) =>
      remoteDataSource.getPortfolioEvolution(tagId: tagId, profileId: profileId);
}
