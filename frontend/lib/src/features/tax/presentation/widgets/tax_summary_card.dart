import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import '../../domain/entities/tax_declaration_report.dart';
import '../../../../core/security/privacy_provider.dart';
import '../../../../core/theme/kerno_tokens.dart';

class TaxSummaryCard extends StatelessWidget {
  final TaxDeclarationReport report;

  const TaxSummaryCard({super.key, required this.report});

  @override
  Widget build(BuildContext context) {
    final t = KernoThemeData.of(context);
    final isMasked = Provider.of<PrivacyProvider?>(context)?.isPrivacyMode ?? false;
    final currencyFormatter = NumberFormat.currency(locale: 'pt_BR', symbol: 'R\$');
    String formatMoney(double value) =>
        isMasked ? PrivacyProvider.maskedCurrencyValue : currencyFormatter.format(value);
    final isPositive = report.netVariation >= 0;
    final variationColor = isPositive ? t.emerald : t.crimson;
    final variationText = isMasked
        ? PrivacyProvider.maskedCurrencyValue
        : '${isPositive ? '+' : ''}${currencyFormatter.format(report.netVariation)} (${report.percentageVariation.toStringAsFixed(2)}%)';

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(20.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(Icons.account_balance_outlined, color: t.brandPrimary, size: 24),
                const SizedBox(width: 8),
                Text(
                  'Posição Patrimonial Consolidada',
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.bold,
                      ),
                ),
              ],
            ),
            const SizedBox(height: 16),
            LayoutBuilder(
              builder: (context, constraints) {
                final isNarrow = constraints.maxWidth < 600;
                if (isNarrow) {
                  return Column(
                    children: [
                      _buildMetric(
                        context,
                        'Situação em 31/12/${report.previousYear}',
                        formatMoney(report.previousYearTotal),
                        t.textSecondary,
                      ),
                      const SizedBox(height: 12),
                      _buildMetric(
                        context,
                        'Situação em 31/12/${report.year}',
                        formatMoney(report.currentYearTotal),
                        t.textPrimary,
                      ),
                      const SizedBox(height: 12),
                      _buildMetric(
                        context,
                        'Variação Patrimonial',
                        variationText,
                        variationColor,
                      ),
                    ],
                  );
                }

                return Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Expanded(
                      child: _buildMetric(
                        context,
                        'Situação em 31/12/${report.previousYear}',
                        formatMoney(report.previousYearTotal),
                        t.textSecondary,
                      ),
                    ),
                    Container(
                      width: 1,
                      height: 48,
                      color: t.surfaceSubtle,
                    ),
                    Expanded(
                      child: _buildMetric(
                        context,
                        'Situação em 31/12/${report.year}',
                        formatMoney(report.currentYearTotal),
                        t.textPrimary,
                      ),
                    ),
                    Container(
                      width: 1,
                      height: 48,
                      color: t.surfaceSubtle,
                    ),
                    Expanded(
                      child: _buildMetric(
                        context,
                        'Variação Patrimonial',
                        variationText,
                        variationColor,
                      ),
                    ),
                  ],
                );
              },
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildMetric(BuildContext context, String label, String value, Color valueColor) {
    final t = KernoThemeData.of(context);
    final isMasked = value == PrivacyProvider.maskedCurrencyValue;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 8.0),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            label,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: t.textMuted,
                ),
          ),
          const SizedBox(height: 4),
          Semantics(
            label: isMasked ? '$label: ${PrivacyProvider.maskedSemanticsLabel}' : '$label: $value',
            child: Text(
              value,
              style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.bold,
                    color: valueColor,
                  ),
            ),
          ),
        ],
      ),
    );
  }
}
