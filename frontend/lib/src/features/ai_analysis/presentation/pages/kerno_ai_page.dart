import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';

import '../../../../core/security/privacy_provider.dart';
import '../../../../core/theme/kerno_accessibility.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../../cerrado_diagram/presentation/widgets/cvm_regulatory_footer.dart';
import '../../domain/entities/kerno_ai_diagnostic.dart';
import '../providers/kerno_ai_provider.dart';
import '../widgets/kerno_ai_diagnostic_card.dart';
import '../widgets/kerno_ai_feedback_bar.dart';
import '../widgets/kerno_ai_first_use_dialog.dart';
import '../widgets/kerno_ai_paywall_card.dart';

/// Aba 3 do Kerno (`/kerno-ai`): diagnóstico de carteira em 4 cartões híbridos
/// (badges locais em `R$` + narrativa percentual da IA), aviso LGPD de primeiro
/// uso, feedback 👍/👎 (`SM-5`) e degradação graciosa (fallback, Free, cota).
class KernoAiPage extends StatefulWidget {
  const KernoAiPage({super.key});

  static const String fallbackBannerText =
      'Diagnóstico quantitativo carregado instantaneamente pelo motor '
      'determinístico. A síntese narrativa por IA está temporariamente '
      'indisponível — sua cota diária não foi consumida.';

  @override
  State<KernoAiPage> createState() => _KernoAiPageState();
}

class _KernoAiPageState extends State<KernoAiPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final provider = Provider.of<KernoAiProvider?>(context, listen: false);
      if (provider != null && provider.status == KernoAiStatus.initial) {
        provider.load();
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final provider = context.watch<KernoAiProvider?>();
    final privacy = context.watch<PrivacyProvider?>();

    return SingleChildScrollView(
      padding: const EdgeInsets.all(KernoSpacing.screenMarginMobile),
      child: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 720),
          child: provider == null
              ? const _KernoAiIntroCard()
              : _KernoAiContent(provider: provider, privacy: privacy),
        ),
      ),
    );
  }
}

class _KernoAiContent extends StatelessWidget {
  const _KernoAiContent({required this.provider, required this.privacy});

  final KernoAiProvider provider;
  final PrivacyProvider? privacy;

  @override
  Widget build(BuildContext context) {
    final diagnostic = provider.diagnostic;
    final children = <Widget>[
      _Header(provider: provider),
      const SizedBox(height: KernoSpacing.s4),
    ];

    if (provider.needsFirstUseNotice) {
      children
        ..add(KernoAiFirstUseDialog(onAcknowledge: provider.acknowledgeFirstUse))
        ..add(const SizedBox(height: KernoSpacing.s4));
    }

    if (provider.isQuotaExhausted && provider.quotaMessage != null) {
      children
        ..add(_InfoBanner(
          key: const Key('kerno_ai_quota_banner'),
          icon: Icons.hourglass_bottom,
          tone: TriadStatusTone.amber,
          text: diagnostic != null
              ? '${provider.quotaMessage} Exibindo o último diagnóstico disponível.'
              : provider.quotaMessage!,
        ))
        ..add(const SizedBox(height: KernoSpacing.s3));
    }

    if (provider.errorMessage != null && diagnostic != null) {
      children
        ..add(_InfoBanner(
          icon: Icons.info_outline,
          tone: TriadStatusTone.amber,
          text: provider.errorMessage!,
        ))
        ..add(const SizedBox(height: KernoSpacing.s3));
    }

    if (provider.isBusy) {
      children.add(_LoadingCard(isGenerating: provider.status == KernoAiStatus.generating));
    } else if (diagnostic != null) {
      children.addAll(_buildDiagnostic(context, diagnostic));
    } else if (provider.status == KernoAiStatus.error) {
      children.add(_ErrorCard(
        message: provider.errorMessage ?? 'Não foi possível carregar o Kerno AI.',
        onRetry: provider.load,
      ));
    } else if (provider.status == KernoAiStatus.empty || provider.status == KernoAiStatus.initial) {
      children.add(_EmptyStateCard(provider: provider));
    }

    children
      ..add(const SizedBox(height: KernoSpacing.s4))
      ..add(CvmRegulatoryFooter(disclaimer: _footerText(diagnostic)));

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: children,
    );
  }

  List<Widget> _buildDiagnostic(BuildContext context, KernoAiDiagnostic diagnostic) {
    final metrics = diagnostic.localMetrics;
    final assetsLabel = '${metrics.assetCount} ${metrics.assetCount == 1 ? 'ativo' : 'ativos'}';
    final netWorthVisible = _formatBrl(metrics.totalNetWorthBrl);
    final quarantineVisible = _formatBrl(metrics.quarantineValueBrl);
    final netWorth = _currency(netWorthVisible);
    final quarantine = _currency(quarantineVisible);
    final grade = metrics.weightedAverageGrade == null
        ? '—'
        : '${metrics.weightedAverageGrade!.toStringAsFixed(1).replaceAll('.', ',')}/10';

    final widgets = <Widget>[];

    if (diagnostic.isFreeTier) {
      widgets
        ..add(const _InfoBanner(
          key: Key('kerno_ai_free_banner'),
          icon: Icons.bolt,
          tone: TriadStatusTone.brand,
          text: 'Resumo Executivo calculado pelo motor determinístico local '
              '(0 tokens LLM). Liberado no plano Free.',
        ))
        ..add(const SizedBox(height: KernoSpacing.s3));
    } else if (diagnostic.isFallback) {
      widgets
        ..add(const _InfoBanner(
          key: Key('kerno_ai_fallback_banner'),
          icon: Icons.bolt,
          tone: TriadStatusTone.amber,
          text: KernoAiPage.fallbackBannerText,
        ))
        ..add(const SizedBox(height: KernoSpacing.s3));
    }

    widgets.add(KernoAiDiagnosticCard(
      key: const Key('kerno_ai_card_resumo'),
      title: diagnostic.isFallback
          ? '1. Resumo Executivo (Motor Determinístico)'
          : '1. Resumo Executivo',
      badgeIcon: Icons.account_balance_wallet_outlined,
      badgeLabel: '${netWorth.label} · $assetsLabel',
      badgeSemanticsLabel: '${netWorth.semantics}, $assetsLabel',
      body: diagnostic.blocks.resumoExecutivo,
    ));
    widgets.add(const SizedBox(height: KernoSpacing.s3));

    if (diagnostic.isFreeTier) {
      widgets.add(KernoAiPaywallCard(
        onUpgrade: () => GoRouter.maybeOf(context)?.go('/profile'),
      ));
    } else {
      widgets
        ..add(KernoAiDiagnosticCard(
          key: const Key('kerno_ai_card_pontos_fortes'),
          title: '2. Pontos Fortes',
          badgeIcon: Icons.grade_outlined,
          badgeLabel: 'Nota Média Pond.: $grade',
          body: diagnostic.blocks.pontosFortes ?? '—',
        ))
        ..add(const SizedBox(height: KernoSpacing.s3))
        ..add(KernoAiDiagnosticCard(
          key: const Key('kerno_ai_card_alertas'),
          title: '3. Alertas de Risco e Concentração',
          badgeIcon: Icons.warning_amber_outlined,
          badgeLabel: 'Quarentena: ${quarantine.label}',
          badgeSemanticsLabel: 'Quarentena: ${quarantine.semantics}',
          body: diagnostic.blocks.alertasDeRiscoEConcentracao ?? '—',
        ))
        ..add(const SizedBox(height: KernoSpacing.s3))
        ..add(KernoAiDiagnosticCard(
          key: const Key('kerno_ai_card_racional'),
          title: '4. Racional do Plano de Aporte',
          badgeIcon: Icons.explore_outlined,
          badgeLabel: metrics.zeroSales ? 'GPS: Zero Vendas' : 'GPS de Aporte',
          body: diagnostic.blocks.racionalDoPlanoDeAporte ?? '—',
        ));

      if (diagnostic.canReceiveFeedback) {
        widgets
          ..add(const SizedBox(height: KernoSpacing.s3))
          ..add(KernoAiFeedbackBar(
            selected: diagnostic.feedbackRating,
            isSubmitting: provider.isSubmittingFeedback,
            errorMessage: provider.feedbackErrorMessage,
            onRate: provider.submitFeedback,
          ));
      }
    }

    if (provider.canGenerate) {
      widgets
        ..add(const SizedBox(height: KernoSpacing.s3))
        ..add(Align(
          alignment: Alignment.centerLeft,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: KernoSpacing.touchTargetMin),
            child: OutlinedButton.icon(
              key: const Key('kerno_ai_regenerate'),
              onPressed: provider.generate,
              icon: const Icon(Icons.refresh),
              label: const Text('Gerar novo diagnóstico'),
            ),
          ),
        ));
    }
    return widgets;
  }

  ({String label, String semantics}) _currency(String visible) {
    final p = privacy;
    if (p == null) {
      return (label: visible, semantics: visible);
    }
    return (
      label: p.formatCurrencyOrMask(() => visible),
      semantics: p.semanticsForCurrency(visibleLabel: visible),
    );
  }

  static String _formatBrl(double value) {
    final safe = value.isFinite && value > 0 ? value : 0.0;
    return NumberFormat.currency(locale: 'pt_BR', symbol: r'R$').format(safe);
  }

  static String _footerText(KernoAiDiagnostic? diagnostic) {
    final generatedAt = diagnostic?.generatedAt?.toLocal();
    final stamp = generatedAt == null
        ? ''
        : 'Snapshot ${_two(generatedAt.day)}/${_two(generatedAt.month)}/${generatedAt.year} '
            '${_two(generatedAt.hour)}:${_two(generatedAt.minute)} — ';
    final origin = diagnostic == null || diagnostic.isFallback
        ? 'Indicadores quantitativos calculados localmente em aritmética decimal estrita '
            'sobre as metas do próprio investidor.'
        : 'Síntese gerada por IA (Google Gemini) após anonimização integral pelo '
            'Sanitizador LGPD de IA.';
    return '$stamp(CVM 19/20 & LGPD) $origin Finalidade estritamente informativa e '
        'educacional baseada nos parâmetros do usuário; não constitui recomendação de '
        'investimento, relatório CNPI nem consultoria CVM.';
  }

  static String _two(int value) => value.toString().padLeft(2, '0');
}

class _Header extends StatelessWidget {
  const _Header({required this.provider});

  final KernoAiProvider provider;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final diagnostic = provider.diagnostic;
    final usage = diagnostic?.usage;
    final badges = <Widget>[];

    if (usage != null) {
      badges.add(TriadStatusBadge(
        label: 'Cota: ${usage.dailyCallsUsed}/${usage.dailyLimit} hoje · Cache 24h',
        icon: Icons.data_usage,
        tone: TriadStatusTone.brand,
      ));
    }
    if (provider.isQuotaExhausted) {
      badges.add(const TriadStatusBadge(
        key: Key('kerno_ai_quota_badge'),
        label: 'Cota esgotada',
        icon: Icons.block,
        tone: TriadStatusTone.amber,
      ));
    }
    if (diagnostic != null && diagnostic.isFallback) {
      badges.add(const TriadStatusBadge(
        label: 'Modo Determinístico',
        icon: Icons.bolt,
        tone: TriadStatusTone.amber,
      ));
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: <Widget>[
        Semantics(
          header: true,
          child: Text(
            'Kerno AI · Diagnóstico',
            softWrap: true,
            style: KernoTypography.heading2(color: tokens.textPrimary),
          ),
        ),
        if (badges.isNotEmpty) ...<Widget>[
          const SizedBox(height: KernoSpacing.s2),
          Wrap(
            spacing: KernoSpacing.s2,
            runSpacing: KernoSpacing.s2,
            children: badges,
          ),
        ],
      ],
    );
  }
}

class _InfoBanner extends StatelessWidget {
  const _InfoBanner({
    super.key,
    required this.icon,
    required this.tone,
    required this.text,
  });

  final IconData icon;
  final TriadStatusTone tone;
  final String text;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final (Color foreground, Color background, Color border) = switch (tone) {
      TriadStatusTone.amber => (tokens.amber, tokens.amberSurface, tokens.amberBorder),
      TriadStatusTone.crimson => (tokens.crimson, tokens.crimsonSurface, tokens.crimsonBorder),
      TriadStatusTone.emerald => (tokens.emerald, tokens.emeraldSurface, tokens.emeraldBorder),
      TriadStatusTone.founder => (
          tokens.founderGold,
          tokens.founderGoldSurface,
          tokens.founderGoldBorder,
        ),
      TriadStatusTone.brand => (tokens.brandPrimary, tokens.brandAccentSoft, tokens.brandPrimary),
    };
    return Semantics(
      liveRegion: true,
      child: Container(
        padding: const EdgeInsets.all(KernoSpacing.s3),
        decoration: BoxDecoration(
          color: background,
          borderRadius: BorderRadius.circular(KernoRadius.md),
          border: Border.all(color: border),
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Icon(icon, size: 18.0, color: foreground),
            const SizedBox(width: KernoSpacing.s2),
            Expanded(
              child: Text(
                text,
                softWrap: true,
                style: KernoTypography.caption(color: tokens.textPrimary),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _LoadingCard extends StatelessWidget {
  const _LoadingCard({required this.isGenerating});

  final bool isGenerating;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Semantics(
      liveRegion: true,
      child: Container(
        key: const Key('kerno_ai_loading'),
        padding: const EdgeInsets.all(KernoSpacing.s6),
        decoration: BoxDecoration(
          color: tokens.surfaceElevated,
          borderRadius: BorderRadius.circular(KernoRadius.lg),
          border: Border.all(color: tokens.borderSubtle),
        ),
        child: Column(
          children: <Widget>[
            const SizedBox(
              width: 28,
              height: 28,
              child: CircularProgressIndicator(strokeWidth: 3),
            ),
            const SizedBox(height: KernoSpacing.s3),
            Text(
              isGenerating
                  ? 'Gerando diagnóstico (até 15s). Se a IA não responder a tempo, '
                      'exibiremos o painel determinístico local.'
                  : 'Carregando diagnóstico…',
              softWrap: true,
              textAlign: TextAlign.center,
              style: KernoTypography.bodySm(color: tokens.textSecondary),
            ),
          ],
        ),
      ),
    );
  }
}

class _EmptyStateCard extends StatelessWidget {
  const _EmptyStateCard({required this.provider});

  final KernoAiProvider provider;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Container(
      key: const Key('kerno_ai_empty_state'),
      padding: const EdgeInsets.all(KernoSpacing.s4),
      decoration: BoxDecoration(
        color: tokens.surfaceElevated,
        borderRadius: BorderRadius.circular(KernoRadius.lg),
        border: Border.all(color: tokens.borderSubtle),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Text(
            'Diagnóstico de Carteira',
            softWrap: true,
            style: KernoTypography.heading3(color: tokens.textPrimary),
          ),
          const SizedBox(height: KernoSpacing.s2),
          Text(
            'Gere uma análise em 4 blocos (Resumo Executivo, Pontos Fortes, '
            'Alertas de Risco e Concentração e Racional do Plano de Aporte) '
            'a partir das suas metas e notas do Diagrama do Cerrado.',
            softWrap: true,
            style: KernoTypography.bodySm(color: tokens.textSecondary),
          ),
          if (!provider.firstUseAcknowledged) ...<Widget>[
            const SizedBox(height: KernoSpacing.s2),
            Text(
              'Confirme o aviso de privacidade acima para habilitar a geração.',
              softWrap: true,
              style: KernoTypography.caption(color: tokens.textSecondary),
            ),
          ],
          const SizedBox(height: KernoSpacing.s4),
          ConstrainedBox(
            constraints: const BoxConstraints(minHeight: KernoSpacing.touchTargetMin),
            child: FilledButton.icon(
              key: const Key('kerno_ai_generate'),
              onPressed: provider.canGenerate ? provider.generate : null,
              icon: const Icon(Icons.auto_awesome),
              label: const Text('Gerar Diagnóstico'),
            ),
          ),
        ],
      ),
    );
  }
}

class _ErrorCard extends StatelessWidget {
  const _ErrorCard({required this.message, required this.onRetry});

  final String message;
  final Future<void> Function() onRetry;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Container(
      key: const Key('kerno_ai_error_state'),
      padding: const EdgeInsets.all(KernoSpacing.s4),
      decoration: BoxDecoration(
        color: tokens.surfaceElevated,
        borderRadius: BorderRadius.circular(KernoRadius.lg),
        border: Border.all(color: tokens.amberBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Text(
            message,
            softWrap: true,
            style: KernoTypography.bodySm(color: tokens.textPrimary),
          ),
          const SizedBox(height: KernoSpacing.s3),
          ConstrainedBox(
            constraints: const BoxConstraints(minHeight: KernoSpacing.touchTargetMin),
            child: OutlinedButton.icon(
              onPressed: onRetry,
              icon: const Icon(Icons.refresh),
              label: const Text('Tentar novamente'),
            ),
          ),
        ],
      ),
    );
  }
}

class _KernoAiIntroCard extends StatelessWidget {
  const _KernoAiIntroCard();

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Container(
      padding: const EdgeInsets.all(KernoSpacing.cardPaddingDesktop),
      decoration: BoxDecoration(
        color: tokens.surfaceElevated,
        borderRadius: BorderRadius.circular(KernoRadius.lg),
        border: Border.all(color: tokens.borderSubtle),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          const TriadStatusBadge(
            label: 'Kerno AI',
            icon: Icons.auto_awesome_outlined,
            tone: TriadStatusTone.brand,
          ),
          const SizedBox(height: KernoSpacing.s4),
          Text(
            'Diagnóstico de Carteira',
            style: KernoTypography.heading2(color: tokens.textPrimary),
          ),
          const SizedBox(height: KernoSpacing.s3),
          Text(
            'Análise em 4 blocos da sua carteira com base nas suas metas e notas '
            'do Diagrama do Cerrado, processada de forma anonimizada.',
            style: KernoTypography.bodyBase(color: tokens.textSecondary),
          ),
        ],
      ),
    );
  }
}
