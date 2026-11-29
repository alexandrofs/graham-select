import 'package:flutter/widgets.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';

import '../../../../core/security/privacy_provider.dart';

const String kGpsPlaceholder = '—';

final NumberFormat _currency = NumberFormat.currency(
  locale: 'pt_BR',
  symbol: 'R\$',
);
final NumberFormat _decimal = NumberFormat('#,##0.00', 'pt_BR');

/// Formata R$ (sem máscara); valor ausente ou não finito vira "—".
String gpsFormatCurrency(double? value) {
  if (value == null || !value.isFinite) return kGpsPlaceholder;
  return _currency.format(value).replaceAll(' ', ' ');
}

String gpsFormatPercent(double? value) {
  if (value == null || !value.isFinite) return kGpsPlaceholder;
  return '${_decimal.format(value)}%';
}

String gpsFormatDecimal(double? value) {
  if (value == null || !value.isFinite) return kGpsPlaceholder;
  return _decimal.format(value);
}

String gpsFormatMultiplier(double? value) {
  if (value == null || !value.isFinite) return kGpsPlaceholder;
  return '${_decimal.format(value)}x';
}

/// Formata R$ respeitando o Modo Privacidade (quando o provider existe).
String gpsMoney(BuildContext context, double? value) {
  PrivacyProvider? privacy;
  try {
    privacy = context.watch<PrivacyProvider>();
  } on ProviderNotFoundException {
    privacy = null;
  }
  if (privacy == null || value == null || !value.isFinite) {
    return gpsFormatCurrency(value);
  }
  return privacy.formatCurrencyOrMask(() => gpsFormatCurrency(value));
}
