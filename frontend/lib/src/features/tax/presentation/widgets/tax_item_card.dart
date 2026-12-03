import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import '../../domain/entities/tax_declaration_item.dart';
import '../../../../core/security/privacy_provider.dart';
import '../../../../core/theme/kerno_tokens.dart';

class TaxItemCard extends StatelessWidget {
  final TaxDeclarationItem item;
  final int previousYear;
  final int reportYear;

  const TaxItemCard({
    super.key,
    required this.item,
    required this.previousYear,
    required this.reportYear,
  });

  @override
  Widget build(BuildContext context) {
    final t = KernoThemeData.of(context);
    final isMasked = Provider.of<PrivacyProvider?>(context)?.isPrivacyMode ?? false;
    final currencyFormatter = NumberFormat.currency(locale: 'pt_BR', symbol: 'R\$');
    final quantityFormatter = NumberFormat('#,##0.####', 'pt_BR');
    String formatMoney(double value) =>
        isMasked ? PrivacyProvider.maskedCurrencyValue : currencyFormatter.format(value);

    return Card(
      margin: const EdgeInsets.symmetric(vertical: 8.0),
      child: Padding(
        padding: const EdgeInsets.all(16.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  child: Wrap(
                    spacing: 8,
                    runSpacing: 4,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                        decoration: BoxDecoration(
                          color: t.brandPrimary.withValues(alpha: 0.15),
                          borderRadius: BorderRadius.circular(6),
                          border: Border.all(color: t.brandPrimary.withValues(alpha: 0.3)),
                        ),
                        child: Text(
                          'Grupo ${item.groupCode} • Código ${item.itemCode}',
                          style: TextStyle(
                            fontSize: 12,
                            fontWeight: FontWeight.w600,
                            color: t.brandPrimary,
                          ),
                        ),
                      ),
                      Text(
                        item.ticker,
                        style: Theme.of(context).textTheme.titleMedium?.copyWith(
                              fontWeight: FontWeight.bold,
                            ),
                      ),
                      if (item.liquidated)
                        Container(
                          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                          decoration: BoxDecoration(
                            color: t.amberSurface,
                            borderRadius: BorderRadius.circular(6),
                            border: Border.all(color: t.amberBorder),
                          ),
                          child: Text(
                            'Alienado no ano',
                            style: TextStyle(
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: t.amber,
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
                TextButton.icon(
                  key: Key('copy_discrimination_${item.ticker}'),
                  onPressed: () {
                    Clipboard.setData(ClipboardData(text: item.discrimination));
                    ScaffoldMessenger.of(context).showSnackBar(
                      SnackBar(
                        content: Text('Discriminação de ${item.ticker} copiada com sucesso!'),
                        backgroundColor: t.emerald,
                        duration: const Duration(seconds: 2),
                      ),
                    );
                  },
                  icon: const Icon(Icons.copy_rounded, size: 16),
                  label: const Text('Copiar'),
                  style: TextButton.styleFrom(
                    foregroundColor: t.emerald,
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 6),
            Text(
              item.companyName,
              style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                    color: t.textSecondary,
                  ),
            ),
            const SizedBox(height: 4),
            Text(
              'CNPJ: ${item.cnpj}',
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: t.textMuted,
                  ),
            ),
            const Divider(height: 24),
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Situação em 31/12/$previousYear',
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(color: t.textMuted),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        formatMoney(item.previousYearValue),
                        style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 14),
                      ),
                    ],
                  ),
                ),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Situação em 31/12/$reportYear',
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(color: t.textMuted),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        formatMoney(item.currentYearValue),
                        style: TextStyle(
                          fontWeight: FontWeight.bold,
                          fontSize: 14,
                          color: item.liquidated ? t.textMuted : t.textPrimary,
                        ),
                      ),
                    ],
                  ),
                ),
                if (!item.liquidated) ...[
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Quantidade / PM',
                          style: Theme.of(context).textTheme.bodySmall?.copyWith(color: t.textMuted),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          '${quantityFormatter.format(item.quantity)} • ${formatMoney(item.averagePrice)}',
                          style: TextStyle(fontSize: 13, color: t.textSecondary),
                        ),
                      ],
                    ),
                  ),
                ],
              ],
            ),
            const SizedBox(height: 14),
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: t.surfaceSubtle,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: t.borderSubtle),
              ),
              child: SelectableText(
                item.discrimination,
                style: TextStyle(
                  fontSize: 12.5,
                  height: 1.4,
                  color: t.textSecondary,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
