import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_tokens.dart';
import '../../domain/entities/gps_simulation.dart';
import 'gps_formatters.dart';

/// Resumo agregado por Macro Classe (também usado no painel lateral desktop).
class MacroClassSummaryCard extends StatelessWidget {
  const MacroClassSummaryCard({super.key, required this.simulation});

  final GpsSimulation simulation;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Card(
      key: const Key('gps_macro_summary_card'),
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(KernoRadius.lg),
        side: BorderSide(color: tokens.borderSubtle),
      ),
      child: Padding(
        padding: const EdgeInsets.all(KernoSpacing.cardPaddingMobile),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Text(
              'Resumo por classe de ativos',
              style: KernoTypography.heading3(color: tokens.textPrimary),
            ),
            const SizedBox(height: KernoSpacing.s2),
            Text(
              'Aporte de ${gpsMoney(context, simulation.contributionAmount)}',
              style: KernoTypography.bodySm(color: tokens.textSecondary),
            ),
            const SizedBox(height: KernoSpacing.s3),
            for (final macro in simulation.macroClassSummary)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: KernoSpacing.s2),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: <Widget>[
                    Row(
                      children: <Widget>[
                        Expanded(
                          child: Text(
                            macro.label,
                            style: KernoTypography.bodyBase(
                              color: tokens.textPrimary,
                            ),
                          ),
                        ),
                        Text(
                          gpsMoney(context, macro.allocatedAmount),
                          style: KernoTypography.bodyBase(
                            color: tokens.textPrimary,
                          ),
                        ),
                      ],
                    ),
                    Text(
                      '${gpsFormatPercent(macro.preContributionPct)} → '
                      '${gpsFormatPercent(macro.postContributionPct)} '
                      '(meta ${gpsFormatPercent(macro.targetPct)})',
                      style: KernoTypography.caption(
                        color: tokens.textSecondary,
                      ),
                    ),
                  ],
                ),
              ),
          ],
        ),
      ),
    );
  }
}
