import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_accessibility.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../domain/entities/gps_simulation.dart';
import 'gps_formatters.dart';

/// Cartão de um ativo na distribuição do aporte.
class ContributionGpsCard extends StatelessWidget {
  const ContributionGpsCard({
    super.key,
    required this.line,
    this.highlighted = false,
  });

  final GpsLine line;
  final bool highlighted;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final unitPrice = line.unitPrice;
    final money = gpsMoney(context, line.allocatedAmount);

    final String quantityText;
    if (line.quantity > 0) {
      final unit = gpsMoney(context, unitPrice);
      quantityText =
          '${line.quantity} ${line.quantity == 1 ? 'cota' : 'cotas'} × $unit';
    } else if (line.isContinuousContribution) {
      quantityText = 'Aporte contínuo em R\$';
    } else {
      quantityText = 'Sem alocação neste aporte';
    }

    return Semantics(
      container: true,
      child: Card(
        key: Key('gps_card_${line.ticker}'),
        margin: EdgeInsets.zero,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(KernoRadius.lg),
          side: BorderSide(
            color: highlighted ? tokens.brandPrimary : tokens.borderSubtle,
            width: highlighted ? 2 : 1,
          ),
        ),
        child: Padding(
          padding: const EdgeInsets.all(KernoSpacing.cardPaddingMobile),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              Wrap(
                spacing: KernoSpacing.s2,
                runSpacing: KernoSpacing.s2,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: <Widget>[
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: KernoSpacing.s3,
                      vertical: KernoSpacing.s1,
                    ),
                    decoration: BoxDecoration(
                      color: tokens.brandAccentSoft,
                      borderRadius: BorderRadius.circular(KernoRadius.full),
                    ),
                    child: Text(
                      line.ticker,
                      style: KernoTypography.tickerBadge(
                        color: tokens.brandPrimaryDeep,
                      ),
                    ),
                  ),
                  Text(
                    line.macroClassLabel,
                    style: KernoTypography.bodySm(color: tokens.textSecondary),
                  ),
                  Text(
                    'Nota ${line.qualityGrade}',
                    style: KernoTypography.bodySm(color: tokens.textSecondary),
                  ),
                  if (line.grahamBonusApplied)
                    const TriadStatusBadge(
                      key: Key('badge-graham-bonus'),
                      label: 'Margem Graham Positiva',
                      icon: Icons.verified_outlined,
                      tone: TriadStatusTone.emerald,
                    ),
                ],
              ),
              const SizedBox(height: KernoSpacing.s3),
              Text(
                money,
                style: KernoTypography.metricCard(color: tokens.textPrimary),
              ),
              const SizedBox(height: KernoSpacing.s1),
              Text(
                quantityText,
                style: KernoTypography.bodyBase(color: tokens.textSecondary),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
