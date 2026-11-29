import 'package:flutter/foundation.dart';

/// Contrato de origem do valor do aporte. Hoje há apenas a digitação manual;
/// o slot de "Usar Saldo Livre do Mês" (módulo Gastos) implementará o mesmo
/// contrato sem alterar a página.
abstract interface class ContributionAmountInputPort implements Listenable {
  /// Valor atual em R$ (null quando vazio/inválido).
  double? get amount;

  void setAmount(double? value);
}

/// Origem manual: valor digitado no `InputCurrency`.
class ManualContributionAmountInput extends ChangeNotifier
    implements ContributionAmountInputPort {
  double? _amount;

  @override
  double? get amount => _amount;

  @override
  void setAmount(double? value) {
    if (_amount == value) return;
    _amount = value;
    notifyListeners();
  }
}

abstract final class ContributionAmountParser {
  /// Faz parse de texto BRL ("1.500,25", "R$ 1.500,25", "1500.25").
  /// Retorna null se vazio, inválido, <= 0 ou com mais de 2 casas decimais.
  static double? parse(String? raw) {
    if (raw == null) return null;
    var text = raw.replaceAll('R\$', '').replaceAll(RegExp(r'\s'), '');
    if (text.isEmpty) return null;
    if (text.contains(',')) {
      text = text.replaceAll('.', '').replaceAll(',', '.');
    } else if (RegExp(r'^\d{1,3}(\.\d{3})+$').hasMatch(text)) {
      text = text.replaceAll('.', '');
    }
    if (!RegExp(r'^\d+(\.\d+)?$').hasMatch(text)) return null;
    final dot = text.indexOf('.');
    if (dot >= 0 && text.length - dot - 1 > 2) return null;
    final value = double.tryParse(text);
    return isValid(value) ? value : null;
  }

  static bool isValid(double? value) =>
      value != null && value.isFinite && value > 0;

  /// Converte dígitos digitados em centavos (máscara `R$ 0,00`).
  static double fromDigits(String digits) {
    final onlyDigits = digits.replaceAll(RegExp(r'\D'), '');
    if (onlyDigits.isEmpty) return 0;
    final trimmed = onlyDigits.length > 13
        ? onlyDigits.substring(0, 13)
        : onlyDigits;
    return int.parse(trimmed) / 100;
  }
}
