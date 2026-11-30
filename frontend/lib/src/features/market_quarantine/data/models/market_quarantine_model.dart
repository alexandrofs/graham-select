import '../../domain/entities/market_quarantine.dart';

class MarketQuarantineModel {
  /// BigDecimal chega como `num` ou `String`; valores não finitos viram nulos.
  static double? _num(Object? raw) {
    double? value;
    if (raw is num) {
      value = raw.toDouble();
    } else if (raw is String) {
      value = double.tryParse(raw.trim());
    }
    return value != null && value.isFinite ? value : null;
  }

  static MarketQuarantine? fromJson(Map<String, dynamic> json) {
    final ticker = (json['ticker'] as String?)?.trim().toUpperCase();
    if (ticker == null || ticker.isEmpty) return null;
    return MarketQuarantine(
      ticker: ticker,
      frozenPrice: _num(json['frozenPrice']),
      anomalousPrice: _num(json['anomalousPrice']),
      variationPercent: _num(json['variationPercent']),
    );
  }
}
