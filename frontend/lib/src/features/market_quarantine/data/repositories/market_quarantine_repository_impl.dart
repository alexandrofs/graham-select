import '../../domain/entities/market_quarantine.dart';
import '../../domain/repositories/market_quarantine_repository.dart';
import '../datasources/market_quarantine_remote_data_source.dart';

class MarketQuarantineRepositoryImpl implements MarketQuarantineRepository {
  const MarketQuarantineRepositoryImpl({required this.remoteDataSource});

  final MarketQuarantineRemoteDataSource remoteDataSource;

  @override
  Future<List<MarketQuarantine>> listMine() => remoteDataSource.listMine();

  @override
  Future<void> overrideQuarantine(String ticker) =>
      remoteDataSource.overrideQuarantine(ticker);
}
