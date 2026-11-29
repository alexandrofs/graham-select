import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_tokens.dart';

/// Cartão híbrido do Kerno AI: cabeçalho com título + badge local
/// determinístico (valores em `R$` já mascarados pelo Modo Privacidade) e
/// corpo narrativo percentual. Reflui verticalmente via [Wrap] sob
/// `textScaler` até `2.0x`, sem `TextOverflow.ellipsis` em cifras ou tickers.
class KernoAiDiagnosticCard extends StatelessWidget {
  const KernoAiDiagnosticCard({
    super.key,
    required this.title,
    required this.badgeLabel,
    required this.badgeIcon,
    required this.body,
    this.badgeSemanticsLabel,
  });

  final String title;
  final String badgeLabel;
  final String? badgeSemanticsLabel;
  final IconData badgeIcon;
  final String body;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);

    return Container(
      decoration: BoxDecoration(
        color: tokens.surfaceElevated,
        borderRadius: BorderRadius.circular(KernoRadius.lg),
        border: Border.all(color: tokens.borderSubtle),
      ),
      clipBehavior: Clip.antiAlias,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: <Widget>[
          Container(
            color: tokens.brandAccentSoft,
            padding: const EdgeInsets.symmetric(
              horizontal: KernoSpacing.s4,
              vertical: KernoSpacing.s3,
            ),
            child: Wrap(
              alignment: WrapAlignment.spaceBetween,
              crossAxisAlignment: WrapCrossAlignment.center,
              spacing: KernoSpacing.s2,
              runSpacing: KernoSpacing.s1,
              children: <Widget>[
                Semantics(
                  header: true,
                  child: Text(
                    title,
                    softWrap: true,
                    style: KernoTypography.bodySm(color: tokens.brandPrimaryDeep)
                        .copyWith(fontWeight: FontWeight.w700),
                  ),
                ),
                _LocalBadge(
                  label: badgeLabel,
                  semanticsLabel: badgeSemanticsLabel,
                  icon: badgeIcon,
                ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.all(KernoSpacing.s4),
            child: Text(
              body,
              softWrap: true,
              overflow: TextOverflow.visible,
              style: KernoTypography.bodySm(color: tokens.textPrimary).copyWith(
                fontWeight: FontWeight.w400,
                fontFeatures: KernoTypography.tabularFeatures,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _LocalBadge extends StatelessWidget {
  const _LocalBadge({
    required this.label,
    required this.icon,
    this.semanticsLabel,
  });

  final String label;
  final String? semanticsLabel;
  final IconData icon;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Semantics(
      label: semanticsLabel ?? label,
      excludeSemantics: true,
      child: Container(
        padding: const EdgeInsets.symmetric(
          horizontal: KernoSpacing.s2,
          vertical: 2.0,
        ),
        decoration: BoxDecoration(
          color: tokens.surfaceElevated,
          borderRadius: BorderRadius.circular(KernoRadius.full),
          border: Border.all(color: tokens.borderSubtle),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: <Widget>[
            Icon(icon, size: 14.0, color: tokens.textSecondary),
            const SizedBox(width: KernoSpacing.s1),
            Flexible(
              child: Text(
                label,
                softWrap: true,
                overflow: TextOverflow.visible,
                style: KernoTypography.caption(color: tokens.textPrimary)
                    .copyWith(fontWeight: FontWeight.w700),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
