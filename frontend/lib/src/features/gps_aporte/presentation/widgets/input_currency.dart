import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../../../core/theme/kerno_tokens.dart';
import '../../domain/services/contribution_amount_parser.dart';
import 'gps_formatters.dart';

/// Campo monetário `R$ 0,00` com formatação em tempo real (centavos).
class InputCurrency extends StatefulWidget {
  const InputCurrency({super.key, required this.port, this.enabled = true});

  final ContributionAmountInputPort port;
  final bool enabled;

  @override
  State<InputCurrency> createState() => _InputCurrencyState();
}

class _InputCurrencyState extends State<InputCurrency> {
  late final TextEditingController _controller = TextEditingController();
  bool _touched = false;

  @override
  void initState() {
    super.initState();
    widget.port.addListener(_syncFromPort);
    _syncFromPort();
  }

  @override
  void dispose() {
    widget.port.removeListener(_syncFromPort);
    _controller.dispose();
    super.dispose();
  }

  double get _typedValue =>
      ContributionAmountParser.fromDigits(_controller.text);

  /// Mantém o texto coerente quando outra origem (ex.: saldo livre) ou o
  /// `reset` altera o valor do port.
  void _syncFromPort() {
    final portValue = widget.port.amount;
    if ((portValue ?? 0) == _typedValue) return;
    _setText(portValue ?? 0);
    if (portValue == null) _touched = false;
  }

  void _setText(double value) {
    final text = value <= 0 ? '' : gpsFormatCurrency(value);
    _controller.value = TextEditingValue(
      text: text,
      selection: TextSelection.collapsed(offset: text.length),
    );
  }

  void _onChanged(String raw) {
    final value = ContributionAmountParser.fromDigits(raw);
    setState(() => _touched = true);
    _setText(value);
    widget.port.setAmount(value > 0 ? value : null);
  }

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final showError = _touched && widget.port.amount == null;
    return ConstrainedBox(
      constraints: const BoxConstraints(minHeight: KernoSpacing.touchTargetMin),
      child: TextField(
        key: const Key('gps_input_currency'),
        controller: _controller,
        enabled: widget.enabled,
        keyboardType: TextInputType.number,
        inputFormatters: <TextInputFormatter>[
          FilteringTextInputFormatter.digitsOnly,
        ],
        textInputAction: TextInputAction.done,
        style: KernoTypography.metricCard(color: tokens.textPrimary),
        onChanged: _onChanged,
        decoration: InputDecoration(
          labelText: 'Valor do aporte',
          hintText: 'R\$ 0,00',
          helperText: 'Informe quanto deseja aportar neste mês.',
          errorText: showError ? 'Informe um valor maior que R\$ 0,00.' : null,
          prefixIcon: const Icon(Icons.payments_outlined),
        ),
      ),
    );
  }
}
