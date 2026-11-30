/// Ticker em `QUARENTENA_EVENTO_CORPORATIVO`: cotação congelada até o usuário
/// confirmar a posição atual.
class MarketQuarantine {
  const MarketQuarantine({
    required this.ticker,
    this.frozenPrice,
    this.anomalousPrice,
    this.variationPercent,
  });

  final String ticker;
  final double? frozenPrice;
  final double? anomalousPrice;
  final double? variationPercent;
}

enum MarketQuarantineFailure { notFound, forbidden, generic }

/// Falha ao listar ou encerrar quarentenas.
class MarketQuarantineException implements Exception {
  const MarketQuarantineException(this.failure, [this.message]);

  final MarketQuarantineFailure failure;
  final String? message;

  @override
  String toString() => 'MarketQuarantineException($failure)';
}
