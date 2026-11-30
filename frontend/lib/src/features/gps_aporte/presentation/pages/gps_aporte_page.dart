import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../../../core/theme/kerno_accessibility.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../../cerrado_diagram/presentation/widgets/cvm_regulatory_footer.dart';
import '../../../market_quarantine/presentation/widgets/quarantine_alerts_section.dart';
import '../../domain/entities/gps_simulation.dart';
import '../providers/gps_aporte_provider.dart';
import '../widgets/contribution_gps_card.dart';
import '../widgets/gps_formatters.dart';
import '../widgets/input_currency.dart';
import '../widgets/macro_class_summary_card.dart';
import '../widgets/math_transparency_accordion.dart';
import '../widgets/risk_ceiling_saturation_card.dart';
import '../widgets/upgrade_cta_card.dart';

class GpsAportePage extends StatefulWidget {
  const GpsAportePage({super.key});

  @override
  State<GpsAportePage> createState() => _GpsAportePageState();
}

class _GpsAportePageState extends State<GpsAportePage> {
  GpsAporteProvider? _provider;
  int _lastAnnouncement = 0;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final provider = context.read<GpsAporteProvider>();
    if (!identical(provider, _provider)) {
      _provider?.removeListener(_announceIfNeeded);
      _provider = provider;
      _lastAnnouncement = provider.announcementVersion;
      provider.addListener(_announceIfNeeded);
    }
  }

  @override
  void dispose() {
    _provider?.removeListener(_announceIfNeeded);
    super.dispose();
  }

  void _announceIfNeeded() {
    final provider = _provider;
    if (provider == null || !mounted) return;
    if (provider.announcementVersion == _lastAnnouncement) return;
    _lastAnnouncement = provider.announcementVersion;
    final message = provider.announcement;
    if (message == null) return;
    SemanticsService.sendAnnouncement(
      View.of(context),
      message,
      Directionality.of(context),
    );
  }

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Scaffold(
      backgroundColor: tokens.surfaceBase,
      body: SafeArea(
        child: Consumer<GpsAporteProvider>(
          builder: (context, provider, _) {
            return LayoutBuilder(
              builder: (context, constraints) {
                final desktop = constraints.maxWidth >= 900;
                final margin = desktop
                    ? KernoSpacing.screenMarginDesktop
                    : KernoSpacing.screenMarginMobile;
                return SingleChildScrollView(
                  padding: EdgeInsets.all(margin),
                  child: Center(
                    child: ConstrainedBox(
                      constraints: const BoxConstraints(maxWidth: 1100),
                      child: _Content(provider: provider, desktop: desktop),
                    ),
                  ),
                );
              },
            );
          },
        ),
      ),
    );
  }
}

class _Content extends StatelessWidget {
  const _Content({required this.provider, required this.desktop});

  final GpsAporteProvider provider;
  final bool desktop;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final loading = provider.status == GpsAporteStatus.loading;
    final simulation = provider.simulation;
    final showResult =
        provider.status == GpsAporteStatus.loaded && simulation != null;

    final input = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        Text(
          'GPS de Aporte',
          style: KernoTypography.heading1(color: tokens.textPrimary),
        ),
        const SizedBox(height: KernoSpacing.s2),
        Text(
          'Simulação matemática de como distribuir o seu aporte, em cotas inteiras.',
          style: KernoTypography.bodyBase(color: tokens.textSecondary),
        ),
        const SizedBox(height: KernoSpacing.s4),
        InputCurrency(port: provider.amountInput, enabled: !loading),
        const SizedBox(height: KernoSpacing.s3),
        // Slot reservado ao "Usar Saldo Livre do Mês" (sem botão ativo).
        ConstrainedBox(
          constraints: const BoxConstraints(
            minHeight: KernoSpacing.touchTargetMin,
          ),
          child: FilledButton(
            key: const Key('gps_calculate_button'),
            onPressed: provider.canSimulate ? provider.simulate : null,
            child: const Text('Calcular Aporte'),
          ),
        ),
      ],
    );

    final Widget body;
    if (loading) {
      body = const _LoadingState();
    } else if (provider.status == GpsAporteStatus.error) {
      body = _ErrorState(provider: provider);
    } else if (showResult) {
      body = _ResultBody(simulation: simulation, desktop: desktop);
    } else {
      body = const SizedBox.shrink();
    }

    final disclaimer = simulation?.effectiveDisclaimer ?? kGpsDefaultCvmDisclaimer;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        input,
        const SizedBox(height: KernoSpacing.sectionGap),
        const QuarantineAlertsSection(),
        body,
        const SizedBox(height: KernoSpacing.sectionGap),
        CvmRegulatoryFooter(disclaimer: disclaimer),
      ],
    );
  }
}

class _LoadingState extends StatelessWidget {
  const _LoadingState();

  @override
  Widget build(BuildContext context) {
    return Semantics(
      label: 'Calculando aporte',
      child: const Center(
        key: Key('gps_loading'),
        child: Padding(
          padding: EdgeInsets.all(KernoSpacing.s6),
          child: CircularProgressIndicator(),
        ),
      ),
    );
  }
}

class _ErrorState extends StatelessWidget {
  const _ErrorState({required this.provider});

  final GpsAporteProvider provider;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final noPrefs = provider.errorKind == GpsAporteErrorKind.noPreferences;
    return Card(
      key: Key(noPrefs ? 'gps_no_preferences' : 'gps_error'),
      margin: EdgeInsets.zero,
      child: Padding(
        padding: const EdgeInsets.all(KernoSpacing.cardPaddingMobile),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: <Widget>[
            Align(
              alignment: Alignment.centerLeft,
              child: TriadStatusBadge(
                label: noPrefs ? 'Diagrama não configurado' : 'Falha na simulação',
                icon: noPrefs ? Icons.tune : Icons.error_outline,
                tone: noPrefs ? TriadStatusTone.amber : TriadStatusTone.crimson,
              ),
            ),
            const SizedBox(height: KernoSpacing.s3),
            Text(
              provider.errorMessage ?? 'Não foi possível simular o aporte.',
              style: KernoTypography.bodyBase(color: tokens.textPrimary),
            ),
            const SizedBox(height: KernoSpacing.s4),
            ConstrainedBox(
              constraints: const BoxConstraints(
                minHeight: KernoSpacing.touchTargetMin,
              ),
              child: noPrefs
                  ? FilledButton.icon(
                      onPressed: () =>
                          GoRouter.maybeOf(context)?.go('/allocation-strategy'),
                      icon: const Icon(Icons.tune),
                      label: const Text('Configurar Diagrama do Cerrado'),
                    )
                  : FilledButton.icon(
                      onPressed: provider.canSimulate ? provider.simulate : null,
                      icon: const Icon(Icons.refresh),
                      label: const Text('Tentar novamente'),
                    ),
            ),
          ],
        ),
      ),
    );
  }
}

class _ResultBody extends StatelessWidget {
  const _ResultBody({required this.simulation, required this.desktop});

  final GpsSimulation simulation;
  final bool desktop;

  @override
  Widget build(BuildContext context) {
    if (simulation.upgradeRequired) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: <Widget>[
          MacroClassSummaryCard(simulation: simulation),
          const SizedBox(height: KernoSpacing.s4),
          UpgradeCtaCard(
            onUpgrade: () => GoRouter.maybeOf(context)?.go('/profile'),
          ),
        ],
      );
    }

    final saturation = RiskCeilingSaturationCard(simulation: simulation);
    final hasSaturation = saturation.hasContent;

    if (simulation.isEmptyAllocation) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: <Widget>[
          const _EmptyState(),
          if (hasSaturation) ...<Widget>[
            const SizedBox(height: KernoSpacing.s4),
            saturation,
          ],
        ],
      );
    }

    final lines = simulation.lines;
    final cards = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        for (var i = 0; i < lines.length; i++) ...<Widget>[
          if (i > 0) const SizedBox(height: KernoSpacing.s3),
          ContributionGpsCard(line: lines[i], highlighted: i == 0),
        ],
        const SizedBox(height: KernoSpacing.s4),
        MathTransparencyAccordion(lines: lines),
      ],
    );

    final side = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        _TotalsCard(simulation: simulation),
        if (simulation.macroClassSummary.isNotEmpty) ...<Widget>[
          const SizedBox(height: KernoSpacing.s4),
          MacroClassSummaryCard(simulation: simulation),
        ],
        if (hasSaturation) ...<Widget>[
          const SizedBox(height: KernoSpacing.s4),
          saturation,
        ],
      ],
    );

    if (desktop) {
      return Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Expanded(flex: 3, child: cards),
          const SizedBox(width: KernoSpacing.s6),
          Expanded(flex: 2, child: side),
        ],
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        _TotalsCard(simulation: simulation),
        const SizedBox(height: KernoSpacing.s4),
        cards,
        if (hasSaturation) ...<Widget>[
          const SizedBox(height: KernoSpacing.s4),
          saturation,
        ],
        if (simulation.macroClassSummary.isNotEmpty) ...<Widget>[
          const SizedBox(height: KernoSpacing.s4),
          MacroClassSummaryCard(simulation: simulation),
        ],
      ],
    );
  }
}

class _TotalsCard extends StatelessWidget {
  const _TotalsCard({required this.simulation});

  final GpsSimulation simulation;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Card(
      key: const Key('gps_totals_card'),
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
              'Total alocado',
              style: KernoTypography.bodySm(color: tokens.textSecondary),
            ),
            Text(
              gpsMoney(context, simulation.totalAllocatedAmount),
              style: KernoTypography.metricCard(color: tokens.textPrimary),
            ),
            Text(
              'de ${gpsMoney(context, simulation.contributionAmount)} informados',
              style: KernoTypography.bodySm(color: tokens.textSecondary),
            ),
          ],
        ),
      ),
    );
  }
}

class _EmptyState extends StatelessWidget {
  const _EmptyState();

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Card(
      key: const Key('gps_empty'),
      margin: EdgeInsets.zero,
      child: Padding(
        padding: const EdgeInsets.all(KernoSpacing.cardPaddingMobile),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            const TriadStatusBadge(
              label: 'Nenhuma alocação possível',
              icon: Icons.info_outline,
              tone: TriadStatusTone.brand,
            ),
            const SizedBox(height: KernoSpacing.s3),
            Text(
              'Nenhuma alocação possível para este valor. Os saldos não '
              'alocados e seus motivos aparecem abaixo, quando houver.',
              style: KernoTypography.bodyBase(color: tokens.textPrimary),
            ),
          ],
        ),
      ),
    );
  }
}
