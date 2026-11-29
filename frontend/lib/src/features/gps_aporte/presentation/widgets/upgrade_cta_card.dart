import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_accessibility.dart';
import '../../../../core/theme/kerno_tokens.dart';

/// CTA de upgrade para usuários Free pós-trial (leva a `/profile`).
class UpgradeCtaCard extends StatelessWidget {
  const UpgradeCtaCard({super.key, required this.onUpgrade});

  final VoidCallback onUpgrade;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Container(
      key: const Key('gps_upgrade_cta'),
      padding: const EdgeInsets.all(KernoSpacing.cardPaddingMobile),
      decoration: BoxDecoration(
        color: tokens.brandAccentSoft,
        borderRadius: BorderRadius.circular(KernoRadius.lg),
        border: Border.all(color: tokens.brandPrimary),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          const TriadStatusBadge(
            label: 'Recurso Premium',
            icon: Icons.lock_outline,
            tone: TriadStatusTone.brand,
          ),
          const SizedBox(height: KernoSpacing.s3),
          Text(
            'O detalhamento por ativo, com cotas inteiras e justificativa '
            'matemática, está disponível no plano Premium.',
            style: KernoTypography.bodyBase(color: tokens.textPrimary),
          ),
          const SizedBox(height: KernoSpacing.s4),
          ConstrainedBox(
            constraints: const BoxConstraints(
              minHeight: KernoSpacing.touchTargetMin,
            ),
            child: FilledButton.icon(
              onPressed: onUpgrade,
              icon: const Icon(Icons.workspace_premium_outlined),
              label: const Text('Conhecer o Premium'),
            ),
          ),
        ],
      ),
    );
  }
}
