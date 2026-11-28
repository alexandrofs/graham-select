import 'package:flutter/material.dart';

import '../../../../core/theme/kerno_accessibility.dart';
import '../../../../core/theme/kerno_tokens.dart';

/// Critério objetivo do Assistente de Autoavaliação (0, 1 ou 2 pontos).
class _AssessmentCriterion {
  const _AssessmentCriterion({
    required this.id,
    required this.title,
    required this.subtitle,
  });

  final String id;
  final String title;
  final String subtitle;
}

const List<_AssessmentCriterion> _criteria = <_AssessmentCriterion>[
  _AssessmentCriterion(
    id: 'governance',
    title: 'Governança',
    subtitle: 'Alinhamento com minoritários, transparência e histórico de gestão.',
  ),
  _AssessmentCriterion(
    id: 'consistent_profit',
    title: 'Lucro Consistente (5 anos)',
    subtitle: 'Capacidade recorrente de geração de resultado operacional positivo.',
  ),
  _AssessmentCriterion(
    id: 'controlled_debt',
    title: 'Endividamento Controlado',
    subtitle: 'Alavancagem financeira saudável frente à geração de caixa.',
  ),
  _AssessmentCriterion(
    id: 'competitive_advantage',
    title: 'Vantagem Competitiva',
    subtitle: 'Diferencial de mercado, escala, marca ou barreiras de entrada.',
  ),
  _AssessmentCriterion(
    id: 'dividend_history',
    title: 'Histórico de Proventos',
    subtitle: 'Disciplina na distribuição de lucros ou reinvestimento eficiente.',
  ),
];

/// Modal de autoavaliação objetiva em 5 critérios (0/1/2 cada, soma clamped 1..10).
class CerradoSelfAssessmentDialog extends StatefulWidget {
  const CerradoSelfAssessmentDialog({
    super.key,
    required this.ticker,
  });

  final String ticker;

  static Future<int?> show(
    BuildContext context, {
    required String ticker,
  }) {
    return showDialog<int>(
      context: context,
      builder: (_) => CerradoSelfAssessmentDialog(ticker: ticker),
    );
  }

  @override
  State<CerradoSelfAssessmentDialog> createState() =>
      _CerradoSelfAssessmentDialogState();
}

class _CerradoSelfAssessmentDialogState
    extends State<CerradoSelfAssessmentDialog> {
  final Map<String, int> _scores = <String, int>{
    for (final c in _criteria) c.id: 1,
  };

  int get _rawSum => _scores.values.fold<int>(0, (sum, value) => sum + value);
  int get _clampedGrade => _rawSum.clamp(1, 10);

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);

    return AlertDialog(
      backgroundColor: tokens.surfaceElevated,
      title: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: <Widget>[
          Text(
            'Assistente de Autoavaliação',
            style: KernoTypography.heading2(color: tokens.textPrimary),
          ),
          const SizedBox(height: KernoSpacing.s1),
          KernoMetricText(
            widget.ticker,
            style: KernoTypography.bodyBase(color: tokens.brandPrimary).copyWith(
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
      content: SizedBox(
        width: 520,
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: <Widget>[
              Text(
                'Atribua 0, 1 ou 2 pontos em cada critério conforme sua análise própria (sem auditoria da plataforma).',
                style: KernoTypography.caption(color: tokens.textSecondary),
              ),
              const SizedBox(height: KernoSpacing.s4),
              for (final criterion in _criteria) ...<Widget>[
                _CriterionRow(
                  criterion: criterion,
                  selectedScore: _scores[criterion.id] ?? 1,
                  onChanged: (score) {
                    setState(() {
                      _scores[criterion.id] = score;
                    });
                  },
                ),
                const SizedBox(height: KernoSpacing.s3),
              ],
              Container(
                padding: const EdgeInsets.all(KernoSpacing.s3),
                decoration: BoxDecoration(
                  color: tokens.surfaceSubtle,
                  borderRadius: BorderRadius.circular(KernoRadius.md),
                  border: Border.all(color: tokens.borderSubtle),
                ),
                child: ResponsiveMetricRow(
                  leading: Text(
                    'Nota calculada (1–10)',
                    style: KernoTypography.bodyBase(
                      color: tokens.textPrimary,
                    ).copyWith(fontWeight: FontWeight.w600),
                  ),
                  trailing: KernoMetricText(
                    '$_clampedGrade / 10',
                    key: const Key('self_assessment_calculated_grade'),
                    style: KernoTypography.metricCard(
                      color: _clampedGrade <= 4
                          ? tokens.amber
                          : tokens.brandPrimary,
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
      actions: <Widget>[
        ConstrainedBox(
          constraints: const BoxConstraints(
            minHeight: KernoSpacing.touchTargetMin,
          ),
          child: TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: const Text('Cancelar'),
          ),
        ),
        ConstrainedBox(
          constraints: const BoxConstraints(
            minHeight: KernoSpacing.touchTargetMin,
          ),
          child: FilledButton(
            onPressed: () => Navigator.of(context).pop(_clampedGrade),
            child: const Text('Aplicar Nota'),
          ),
        ),
      ],
    );
  }
}

class _CriterionRow extends StatelessWidget {
  const _CriterionRow({
    required this.criterion,
    required this.selectedScore,
    required this.onChanged,
  });

  final _AssessmentCriterion criterion;
  final int selectedScore;
  final ValueChanged<int> onChanged;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        Text(
          criterion.title,
          style: KernoTypography.bodyBase(color: tokens.textPrimary).copyWith(
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: KernoSpacing.s1),
        Text(
          criterion.subtitle,
          style: KernoTypography.caption(color: tokens.textMuted),
        ),
        const SizedBox(height: KernoSpacing.s2),
        Wrap(
          spacing: KernoSpacing.s2,
          runSpacing: KernoSpacing.s2,
          children: <Widget>[
            for (final score in const <int>[0, 1, 2])
              ConstrainedBox(
                constraints: const BoxConstraints(
                  minWidth: KernoSpacing.touchTargetMin,
                  minHeight: KernoSpacing.touchTargetMin,
                ),
                child: Semantics(
                  label: '${criterion.title}: $score pontos',
                  child: ChoiceChip(
                    key: Key('criterion_${criterion.id}_$score'),
                    label: KernoMetricText(
                      '$score',
                      style: KernoTypography.bodyBase(
                        color: selectedScore == score
                            ? tokens.brandPrimary
                            : tokens.textPrimary,
                      ),
                    ),
                    selected: selectedScore == score,
                    onSelected: (_) => onChanged(score),
                  ),
                ),
              ),
          ],
        ),
      ],
    );
  }
}
