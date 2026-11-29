import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_tokens.dart';
import '../../domain/entities/kerno_ai_diagnostic.dart';

/// Barra de avaliação 👍/👎 (`SM-5`) sem comentário obrigatório, com área de
/// toque mínima de 48x48dp e estado selecionado exposto à acessibilidade.
class KernoAiFeedbackBar extends StatelessWidget {
  const KernoAiFeedbackBar({
    super.key,
    required this.selected,
    required this.onRate,
    this.isSubmitting = false,
    this.errorMessage,
  });

  final KernoAiFeedbackRating? selected;
  final ValueChanged<KernoAiFeedbackRating> onRate;
  final bool isSubmitting;
  final String? errorMessage;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final question = selected == null
        ? 'Este diagnóstico foi útil?'
        : 'Obrigado pela avaliação!';

    return Container(
      padding: const EdgeInsets.symmetric(
        horizontal: KernoSpacing.s3,
        vertical: KernoSpacing.s2,
      ),
      decoration: BoxDecoration(
        color: tokens.surfaceElevated,
        borderRadius: BorderRadius.circular(KernoRadius.md),
        border: Border.all(color: tokens.borderSubtle),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Wrap(
            alignment: WrapAlignment.spaceBetween,
            crossAxisAlignment: WrapCrossAlignment.center,
            spacing: KernoSpacing.s3,
            runSpacing: KernoSpacing.s2,
            children: <Widget>[
              Text(
                question,
                softWrap: true,
                style: KernoTypography.caption(color: tokens.textPrimary)
                    .copyWith(fontWeight: FontWeight.w600),
              ),
              Row(
                mainAxisSize: MainAxisSize.min,
                children: <Widget>[
                  _ThumbButton(
                    key: const Key('kerno_ai_feedback_useful'),
                    emoji: '👍',
                    semanticsLabel: 'Diagnóstico útil',
                    isSelected: selected == KernoAiFeedbackRating.useful,
                    enabled: !isSubmitting,
                    onTap: () => onRate(KernoAiFeedbackRating.useful),
                  ),
                  const SizedBox(width: KernoSpacing.s2),
                  _ThumbButton(
                    key: const Key('kerno_ai_feedback_not_useful'),
                    emoji: '👎',
                    semanticsLabel: 'Diagnóstico não útil',
                    isSelected: selected == KernoAiFeedbackRating.notUseful,
                    enabled: !isSubmitting,
                    onTap: () => onRate(KernoAiFeedbackRating.notUseful),
                  ),
                ],
              ),
            ],
          ),
          if (errorMessage != null) ...<Widget>[
            const SizedBox(height: KernoSpacing.s2),
            Text(
              errorMessage!,
              softWrap: true,
              style: KernoTypography.caption(color: tokens.crimson),
            ),
          ],
        ],
      ),
    );
  }
}

class _ThumbButton extends StatelessWidget {
  const _ThumbButton({
    super.key,
    required this.emoji,
    required this.semanticsLabel,
    required this.isSelected,
    required this.enabled,
    required this.onTap,
  });

  final String emoji;
  final String semanticsLabel;
  final bool isSelected;
  final bool enabled;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Semantics(
      button: true,
      selected: isSelected,
      enabled: enabled,
      label: semanticsLabel,
      excludeSemantics: true,
      child: ConstrainedBox(
        constraints: const BoxConstraints(
          minWidth: KernoSpacing.touchTargetMin,
          minHeight: KernoSpacing.touchTargetMin,
        ),
        child: Material(
          color: isSelected ? tokens.brandAccentSoft : tokens.surfaceSubtle,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(KernoRadius.md),
            side: BorderSide(
              color: isSelected ? tokens.brandPrimary : tokens.borderSubtle,
              width: isSelected ? 2.0 : 1.0,
            ),
          ),
          child: InkWell(
            borderRadius: BorderRadius.circular(KernoRadius.md),
            onTap: enabled ? onTap : null,
            child: Center(
              widthFactor: 1.0,
              heightFactor: 1.0,
              child: Padding(
                padding: const EdgeInsets.all(KernoSpacing.s3),
                child: Text(emoji, style: const TextStyle(fontSize: 16.0)),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
