import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_accessibility.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../domain/entities/gps_simulation.dart';
import 'gps_formatters.dart';

/// Acordeão "Por que estes ativos?" com a justificativa matemática por ativo.
class MathTransparencyAccordion extends StatelessWidget {
  const MathTransparencyAccordion({super.key, required this.lines});

  final List<GpsLine> lines;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Card(
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(KernoRadius.lg),
        side: BorderSide(color: tokens.borderSubtle),
      ),
      clipBehavior: Clip.antiAlias,
      child: ExpansionTile(
        key: const Key('gps_math_accordion'),
        minTileHeight: KernoSpacing.touchTargetMin,
        expansionAnimationStyle: AnimationStyle(
          duration: const Duration(milliseconds: 150),
        ),
        shape: const Border(),
        collapsedShape: const Border(),
        leading: Icon(Icons.functions, color: tokens.brandPrimary),
        title: Text(
          'Por que estes ativos?',
          style: KernoTypography.bodyLg(color: tokens.textPrimary),
        ),
        childrenPadding: const EdgeInsets.fromLTRB(
          KernoSpacing.s4,
          0,
          KernoSpacing.s4,
          KernoSpacing.s4,
        ),
        expandedCrossAxisAlignment: CrossAxisAlignment.stretch,
        children: <Widget>[
          for (final line in lines) _LineMath(line: line),
        ],
      ),
    );
  }
}

class _LineMath extends StatelessWidget {
  const _LineMath({required this.line});

  final GpsLine line;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final rows = <(String, String)>[
      ('% atual (pré-aporte)', gpsFormatPercent(line.preContributionPct)),
      ('% meta efetiva', gpsFormatPercent(line.effectiveTargetPct)),
      ('% pós-aporte', gpsFormatPercent(line.postContributionPct)),
      ('Nota de qualidade', '${line.qualityGrade}'),
      ('Teto de risco', gpsFormatPercent(line.riskCeilingPct)),
    ];
    final inapplicable = line.grahamFormulaInapplicable;
    final grahamRows = <(String, String)>[
      ('LPA', gpsFormatDecimal(line.lpa)),
      ('VPA', gpsFormatDecimal(line.vpa)),
      if (!inapplicable) ('Valor intrínseco (VI)', gpsFormatDecimal(line.intrinsicValue)),
      if (!inapplicable) ('Margem de segurança', gpsFormatPercent(line.grahamMarginPct)),
      (
        'Multiplicador',
        inapplicable ? '1,00x' : gpsFormatMultiplier(line.grahamMultiplier),
      ),
    ];

    return Padding(
      key: Key('gps_math_${line.ticker}'),
      padding: const EdgeInsets.only(top: KernoSpacing.s3),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: <Widget>[
          Text(
            line.ticker,
            style: KernoTypography.tickerBadge(color: tokens.textPrimary),
          ),
          const SizedBox(height: KernoSpacing.s2),
          for (final row in rows) _MathRow(label: row.$1, value: row.$2),
          const Divider(height: KernoSpacing.s6),
          if (inapplicable)
            const Padding(
              padding: EdgeInsets.only(bottom: KernoSpacing.s2),
              child: Align(
                alignment: Alignment.centerLeft,
                child: TriadStatusBadge(
                  label:
                      'Fórmula de Graham Inaplicável (Empresa com Prejuízo ou PL Negativo)',
                  icon: Icons.block,
                  tone: TriadStatusTone.amber,
                ),
              ),
            )
          else if (line.grahamStatus != null)
            Padding(
              padding: const EdgeInsets.only(bottom: KernoSpacing.s2),
              child: Text(
                line.grahamStatus!,
                style: KernoTypography.bodySm(color: tokens.textSecondary),
              ),
            ),
          for (final row in grahamRows) _MathRow(label: row.$1, value: row.$2),
        ],
      ),
    );
  }
}

class _MathRow extends StatelessWidget {
  const _MathRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: KernoSpacing.s1),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Expanded(
            child: Text(
              label,
              style: KernoTypography.bodySm(color: tokens.textSecondary),
            ),
          ),
          const SizedBox(width: KernoSpacing.s3),
          Text(
            value,
            style: KernoTypography.bodyBase(color: tokens.textPrimary),
          ),
        ],
      ),
    );
  }
}
