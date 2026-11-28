import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_accessibility.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../domain/entities/cerrado_asset_grade.dart';
import 'cerrado_self_assessment_dialog.dart';

/// Cartão de gestão visual das Notas de Qualidade (1–10), Teto Máximo de Risco,
/// Quarentena de Aporte (1–4) e Assistente de Autoavaliação.
class CerradoQualityCard extends StatelessWidget {
  const CerradoQualityCard({
    super.key,
    required this.items,
    required this.hasPreferences,
    required this.isReadOnly,
    required this.isSaving,
    required this.canSave,
    required this.onGradeChanged,
    required this.onSaveGrades,
    required this.onOpenUpgrade,
    this.dirtyTickers = const <String>{},
    this.errorMessage,
    this.saveSuccessMessage,
    this.saveErrorMessage,
  });

  final List<CerradoAssetGradeItem> items;
  final bool hasPreferences;
  final bool isReadOnly;
  final bool isSaving;
  final bool canSave;
  final void Function(String ticker, int grade) onGradeChanged;
  final VoidCallback onSaveGrades;
  final VoidCallback onOpenUpgrade;
  final Set<String> dirtyTickers;
  final String? errorMessage;
  final String? saveSuccessMessage;
  final String? saveErrorMessage;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);

    return Card(
      key: const Key('cerrado_quality_card'),
      child: Padding(
        padding: const EdgeInsets.all(KernoSpacing.cardPaddingMobile),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: <Widget>[
            Text(
              'Notas de Qualidade por Ativo (1–10)',
              style: KernoTypography.heading2(color: tokens.textPrimary),
            ),
            const SizedBox(height: KernoSpacing.s1),
            Text(
              'Ajuste a nota de cada ativo em custódia ou use o Assistente de Autoavaliação para calcular o Teto Máximo de Risco e a meta efetiva.',
              style: KernoTypography.bodyBase(color: tokens.textSecondary),
            ),
            if (isReadOnly) ...<Widget>[
              const SizedBox(height: KernoSpacing.s3),
              _ReadOnlyFreeBanner(onOpenUpgrade: onOpenUpgrade),
            ],
            const SizedBox(height: KernoSpacing.s4),
            if (errorMessage != null) ...<Widget>[
              Align(
                alignment: Alignment.centerLeft,
                child: TriadStatusBadge(
                  label: errorMessage!,
                  icon: Icons.error_outline,
                  tone: TriadStatusTone.crimson,
                ),
              ),
              if (items.isNotEmpty) const SizedBox(height: KernoSpacing.s3),
            ],
            if (items.isEmpty && errorMessage == null) ...<Widget>[
              Container(
                padding: const EdgeInsets.all(KernoSpacing.s4),
                decoration: BoxDecoration(
                  color: tokens.surfaceSubtle,
                  borderRadius: BorderRadius.circular(KernoRadius.md),
                  border: Border.all(color: tokens.borderSubtle),
                ),
                child: Text(
                  'Nenhum ativo em custódia ativa encontrado. Importe ou registre suas operações para atribuir notas de qualidade no Diagrama do Cerrado.',
                  style: KernoTypography.bodyBase(color: tokens.textSecondary),
                ),
              ),
            ] else ...<Widget>[
              for (int i = 0; i < items.length; i++) ...<Widget>[
                _AssetGradeTile(
                  item: items[i],
                  hasPreferences: hasPreferences,
                  isReadOnly: isReadOnly,
                  isSaving: isSaving,
                  isDirty: dirtyTickers.contains(items[i].ticker),
                  onGradeChanged: (grade) => onGradeChanged(items[i].ticker, grade),
                ),
                if (i < items.length - 1) const SizedBox(height: KernoSpacing.s3),
              ],
              if (saveSuccessMessage != null) ...<Widget>[
                const SizedBox(height: KernoSpacing.s4),
                Align(
                  alignment: Alignment.centerLeft,
                  child: TriadStatusBadge(
                    label: saveSuccessMessage!,
                    icon: Icons.check_circle_outline,
                    tone: TriadStatusTone.emerald,
                  ),
                ),
              ],
              if (saveErrorMessage != null) ...<Widget>[
                const SizedBox(height: KernoSpacing.s4),
                Align(
                  alignment: Alignment.centerLeft,
                  child: TriadStatusBadge(
                    label: saveErrorMessage!,
                    icon: Icons.error_outline,
                    tone: TriadStatusTone.crimson,
                  ),
                ),
              ],
              if (!isReadOnly) ...<Widget>[
                const SizedBox(height: KernoSpacing.s4),
                ConstrainedBox(
                  constraints: const BoxConstraints(
                    minHeight: KernoSpacing.touchTargetMin,
                  ),
                  child: FilledButton.icon(
                    key: const Key('save_grades_button'),
                    onPressed: canSave ? onSaveGrades : null,
                    icon: isSaving
                        ? const SizedBox(
                            width: 18,
                            height: 18,
                            child: CircularProgressIndicator(strokeWidth: 2),
                          )
                        : const Icon(Icons.save_outlined),
                    label: Text(isSaving ? 'Salvando Notas...' : 'Salvar Notas'),
                  ),
                ),
              ],
            ],
          ],
        ),
      ),
    );
  }
}

class _ReadOnlyFreeBanner extends StatelessWidget {
  const _ReadOnlyFreeBanner({required this.onOpenUpgrade});

  final VoidCallback onOpenUpgrade;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);

    return Container(
      key: const Key('cerrado_grades_readonly_banner'),
      padding: const EdgeInsets.all(KernoSpacing.s3),
      decoration: BoxDecoration(
        color: tokens.surfaceSubtle,
        borderRadius: BorderRadius.circular(KernoRadius.md),
        border: Border.all(color: tokens.borderStrong),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: <Widget>[
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              Icon(Icons.lock_outline, color: tokens.textSecondary, size: 20),
              const SizedBox(width: KernoSpacing.s2),
              Expanded(
                child: Text(
                  'Modo somente leitura (Plano Gratuito): suas notas existentes permanecem preservadas. Assine o plano Pro para editar e recalcular metas.',
                  style: KernoTypography.bodyBase(color: tokens.textPrimary),
                ),
              ),
            ],
          ),
          const SizedBox(height: KernoSpacing.s3),
          Align(
            alignment: Alignment.centerLeft,
            child: ConstrainedBox(
              constraints: const BoxConstraints(
                minHeight: KernoSpacing.touchTargetMin,
              ),
              child: OutlinedButton.icon(
                key: const Key('cerrado_grades_upgrade_cta'),
                onPressed: onOpenUpgrade,
                icon: const Icon(Icons.workspace_premium_outlined),
                label: const Text('Gerenciar Plano'),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _AssetGradeTile extends StatelessWidget {
  const _AssetGradeTile({
    required this.item,
    required this.hasPreferences,
    required this.isReadOnly,
    required this.isSaving,
    required this.isDirty,
    required this.onGradeChanged,
  });

  final CerradoAssetGradeItem item;
  final bool hasPreferences;
  final bool isReadOnly;
  final bool isSaving;
  final bool isDirty;
  final ValueChanged<int> onGradeChanged;

  bool get _isQuarantined =>
      item.quarantined || item.qualityGrade <= 4 || item.quarantineCorporateEvent;

  String _riskCeilingLabel() {
    if (item.ceilingExempt) {
      return 'Isento';
    }
    if (_isQuarantined) {
      return '0%';
    }
    if (item.riskCeilingPct != null) {
      final value = item.riskCeilingPct!;
      return value == value.roundToDouble()
          ? '${value.toInt()}%'
          : '${value.toStringAsFixed(2).replaceAll('.', ',')}%';
    }
    return item.qualityGrade >= 8 ? '10%' : '6%';
  }

  String _effectiveTargetLabel() {
    if (isDirty) {
      return 'Recalcular ao salvar';
    }
    if (!hasPreferences || item.effectiveTargetPct == null) {
      return 'Defina as metas acima';
    }
    return '${item.effectiveTargetPct!.toStringAsFixed(2).replaceAll('.', ',')}%';
  }

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final quarantined = _isQuarantined;
    final activeTrackColor = quarantined ? tokens.amber : tokens.brandPrimary;

    return Container(
      key: Key('grade_card_${item.ticker}'),
      padding: const EdgeInsets.all(KernoSpacing.s3),
      decoration: BoxDecoration(
        color: quarantined ? tokens.amberSurface : tokens.surfaceSubtle,
        borderRadius: BorderRadius.circular(KernoRadius.md),
        border: Border.all(
          color: quarantined ? tokens.amberBorder : tokens.borderSubtle,
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: <Widget>[
          ResponsiveMetricRow(
            leading: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: <Widget>[
                KernoMetricText(
                  item.ticker,
                  style: KernoTypography.heading2(color: tokens.textPrimary),
                ),
                const SizedBox(height: KernoSpacing.s1),
                Text(
                  item.macroClassLabel,
                  style: KernoTypography.caption(color: tokens.textSecondary),
                ),
              ],
            ),
            trailing: KernoMetricText(
              'Nota ${item.qualityGrade}/10',
              key: Key('grade_value_${item.ticker}'),
              style: KernoTypography.metricCard(
                color: quarantined ? tokens.amber : tokens.brandPrimary,
              ),
            ),
          ),
          const SizedBox(height: KernoSpacing.s2),
          ResponsiveMetricRow(
            leading: KernoMetricText(
              'Teto Máximo de Risco: ${_riskCeilingLabel()}',
              key: Key('risk_ceiling_${item.ticker}'),
              style: KernoTypography.bodyBase(color: tokens.textSecondary),
            ),
            trailing: KernoMetricText(
              'Meta efetiva: ${_effectiveTargetLabel()}',
              key: Key('effective_target_${item.ticker}'),
              style: KernoTypography.bodyBase(color: tokens.textPrimary).copyWith(
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
          if (quarantined) ...<Widget>[
            const SizedBox(height: KernoSpacing.s2),
            const Align(
              alignment: Alignment.centerLeft,
              child: TriadStatusBadge(
                label: 'Em Quarentena de Aporte — Novos Aportes = 0%',
                icon: Icons.warning_amber_rounded,
                tone: TriadStatusTone.amber,
              ),
            ),
          ],
          const SizedBox(height: KernoSpacing.s2),
          SliderTheme(
            data: SliderTheme.of(context).copyWith(
              activeTrackColor: activeTrackColor,
              inactiveTrackColor:
                  quarantined ? tokens.amberBorder : tokens.borderSubtle,
              thumbColor: activeTrackColor,
              overlayColor: activeTrackColor.withValues(alpha: 0.16),
              thumbShape: const RoundSliderThumbShape(enabledThumbRadius: 12),
              overlayShape: const RoundSliderOverlayShape(overlayRadius: 24),
              trackHeight: 6,
            ),
            child: ConstrainedBox(
              constraints: const BoxConstraints(
                minHeight: KernoSpacing.touchTargetMin,
                minWidth: KernoSpacing.touchTargetMin,
              ),
              child: Semantics(
                label: 'Nota de qualidade de ${item.ticker}',
                value: '${item.qualityGrade} de 10',
                child: Slider(
                  key: Key('grade_slider_${item.ticker}'),
                  value: item.qualityGrade.toDouble(),
                  min: 1,
                  max: 10,
                  divisions: 9,
                  label: '${item.qualityGrade}',
                  onChanged: (isReadOnly || isSaving)
                      ? null
                      : (value) => onGradeChanged(value.round()),
                ),
              ),
            ),
          ),
          const SizedBox(height: KernoSpacing.s1),
          Align(
            alignment: Alignment.centerLeft,
            child: ConstrainedBox(
              constraints: const BoxConstraints(
                minHeight: KernoSpacing.touchTargetMin,
              ),
              child: OutlinedButton.icon(
                key: Key('assistant_button_${item.ticker}'),
                onPressed: (isReadOnly || isSaving)
                    ? null
                    : () async {
                        final selected =
                            await CerradoSelfAssessmentDialog.show(
                              context,
                              ticker: item.ticker,
                            );
                        if (selected != null) {
                          onGradeChanged(selected);
                        }
                      },
                icon: const Icon(Icons.checklist_rtl_outlined),
                label: const Text('Assistente de Autoavaliação'),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
