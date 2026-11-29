import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_accessibility.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../domain/entities/gps_simulation.dart';
import 'gps_formatters.dart';

/// Explica saldos não alocados: teto de risco (âmbar), classe vazia e troco.
class RiskCeilingSaturationCard extends StatelessWidget {
  const RiskCeilingSaturationCard({super.key, required this.simulation});

  final GpsSimulation simulation;

  bool get hasContent =>
      simulation.hasRiskProtectedBalance ||
      simulation.hasEmptyClassBalance ||
      simulation.hasResidualChange;

  @override
  Widget build(BuildContext context) {
    if (!hasContent) return const SizedBox.shrink();
    final tokens = KernoThemeData.of(context);
    final protected = simulation.hasRiskProtectedBalance;
    final items = <Widget>[
      if (protected)
        _Item(
          title: 'Saldo protegido pelo teto de risco',
          amount: simulation.unallocatedRiskProtectedBalance,
          explanation:
              'Parte do aporte não foi alocada porque os ativos elegíveis '
              'atingiram o Teto Máximo de Risco definido pela nota de qualidade.',
        ),
      if (simulation.hasEmptyClassBalance)
        _Item(
          title: 'Saldo de classe sem ativos',
          amount: simulation.unallocatedEmptyClassBalance,
          explanation:
              'A meta de uma classe de ativos não tem ativo elegível na carteira '
              'para receber este valor.',
        ),
      if (simulation.hasResidualChange)
        _Item(
          title: 'Troco residual',
          amount: simulation.residualChangeBalance,
          explanation:
              'Valor menor que o preço de uma cota inteira dos ativos elegíveis.',
        ),
    ];

    return Container(
      key: const Key('gps_risk_ceiling_card'),
      padding: const EdgeInsets.all(KernoSpacing.cardPaddingMobile),
      decoration: BoxDecoration(
        color: protected ? tokens.amberSurface : tokens.surfaceSubtle,
        borderRadius: BorderRadius.circular(KernoRadius.lg),
        border: Border.all(
          color: protected ? tokens.amberBorder : tokens.borderSubtle,
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          TriadStatusBadge(
            label: protected ? 'Teto de risco atingido' : 'Saldo não alocado',
            icon: protected ? Icons.shield_outlined : Icons.info_outline,
            tone: protected ? TriadStatusTone.amber : TriadStatusTone.brand,
          ),
          for (final item in items) ...<Widget>[
            const SizedBox(height: KernoSpacing.s3),
            item,
          ],
        ],
      ),
    );
  }
}

class _Item extends StatelessWidget {
  const _Item({
    required this.title,
    required this.amount,
    required this.explanation,
  });

  final String title;
  final double amount;
  final String explanation;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: <Widget>[
        Text(
          '$title: ${gpsMoney(context, amount)}',
          style: KernoTypography.bodyBase(color: tokens.textPrimary),
        ),
        const SizedBox(height: KernoSpacing.s1),
        Text(
          explanation,
          style: KernoTypography.bodySm(color: tokens.textSecondary),
        ),
      ],
    );
  }
}
