import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_tokens.dart';

/// Cartão de upgrade exibido no lugar dos blocos 2, 3 e 4 na camada Free
/// pós-trial, preservando o Bloco 1 determinístico (downgrade não destrutivo).
class KernoAiPaywallCard extends StatelessWidget {
  const KernoAiPaywallCard({
    super.key,
    required this.onUpgrade,
  });

  final VoidCallback onUpgrade;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Container(
      key: const Key('kerno_ai_paywall_card'),
      padding: const EdgeInsets.all(KernoSpacing.s4),
      decoration: BoxDecoration(
        color: tokens.founderGoldSurface,
        borderRadius: BorderRadius.circular(KernoRadius.lg),
        border: Border.all(color: tokens.founderGoldBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              Icon(Icons.lock_outline, color: tokens.founderGold),
              const SizedBox(width: KernoSpacing.s2),
              Expanded(
                child: Semantics(
                  header: true,
                  child: Text(
                    'Blocos Analíticos 2, 3 e 4 (Camada Pro / Founder)',
                    softWrap: true,
                    style: KernoTypography.bodySm(color: tokens.founderGold)
                        .copyWith(fontWeight: FontWeight.w700),
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: KernoSpacing.s3),
          Text(
            'Seu período de degustação encerrou. Seus dados, ativos e Notas de '
            'Qualidade (1–10) permanecem 100% salvos e visíveis.',
            softWrap: true,
            style: KernoTypography.bodySm(color: tokens.textPrimary)
                .copyWith(fontWeight: FontWeight.w400),
          ),
          const SizedBox(height: KernoSpacing.s2),
          Text(
            'Faça upgrade para o Kerno Pro para desbloquear a síntese por IA de '
            'Pontos Fortes, Alertas de Risco e Concentração e Racional do Plano '
            'de Aporte.',
            softWrap: true,
            style: KernoTypography.bodySm(color: tokens.textPrimary)
                .copyWith(fontWeight: FontWeight.w400),
          ),
          const SizedBox(height: KernoSpacing.s4),
          ConstrainedBox(
            constraints: const BoxConstraints(
              minHeight: KernoSpacing.touchTargetMin,
            ),
            child: FilledButton.icon(
              key: const Key('kerno_ai_paywall_upgrade'),
              onPressed: onUpgrade,
              icon: const Icon(Icons.workspace_premium_outlined),
              label: const Text('Fazer Upgrade para Kerno Pro'),
            ),
          ),
        ],
      ),
    );
  }
}
