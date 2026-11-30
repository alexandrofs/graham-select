import '../entities/market_quarantine.dart';

abstract class MarketQuarantineRepository {
  /// Quarentenas ativas dos ativos em custódia do usuário.
  Future<List<MarketQuarantine>> listMine();

  /// Encerra a quarentena do [ticker] ("Confirmar posição atual / Retomar cotação").
  Future<void> overrideQuarantine(String ticker);
}
