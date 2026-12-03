import 'package:flutter/material.dart';
import '../../../../core/theme/kerno_tokens.dart';

class DividendSummaryHeader extends StatelessWidget {
  final double estimatedTotal;
  final bool hasShares;

  const DividendSummaryHeader({
    super.key,
    required this.estimatedTotal,
    required this.hasShares,
  });

  @override
  Widget build(BuildContext context) {
    final t = KernoThemeData.of(context);
    return Card(
      key: const Key('dividends_estimated_total_card'),
      color: t.surfaceElevated,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(16),
        side: BorderSide(color: t.emerald.withValues(alpha: 0.3)),
      ),
      child: Padding(
        padding: const EdgeInsets.all(20.0),
        child: Row(
          children: [
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: t.emerald.withValues(alpha: 0.15),
                borderRadius: BorderRadius.circular(12),
              ),
              child: Icon(
                Icons.account_balance_wallet_rounded,
                color: t.emerald,
                size: 28,
              ),
            ),
            const SizedBox(width: 16),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Previsão de Recebimento (Próximos 30 dias)',
                    style: TextStyle(
                      color: t.textSecondary,
                      fontSize: 13,
                      fontWeight: FontWeight.w500,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    'R\$ ${estimatedTotal.toStringAsFixed(2).replaceAll('.', ',')}',
                    style: TextStyle(
                      color: t.emerald,
                      fontSize: 24,
                      fontWeight: FontWeight.bold,
                    ),
                  ),
                ],
              ),
            ),
            if (!hasShares)
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                decoration: BoxDecoration(
                  color: t.surfaceSubtle,
                  borderRadius: BorderRadius.circular(8),
                ),
                child: Text(
                  'Sem custódia ativa',
                  style: TextStyle(color: t.textMuted, fontSize: 12),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
