import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:provider/provider.dart';

import '../../../../core/theme/kerno_accessibility.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../../gps_aporte/presentation/providers/gps_aporte_provider.dart';
import '../../../gps_aporte/presentation/widgets/gps_formatters.dart';
import '../../../portfolio/presentation/providers/portfolio_provider.dart';
import '../../../tags/presentation/providers/tag_provider.dart';
import '../../domain/entities/market_quarantine.dart';
import '../providers/market_quarantine_provider.dart';

/// Alertas de ativos em quarentena de evento corporativo, com a ação
/// "Confirmar posição atual / Retomar cotação". Não renderiza nada sem provider
/// ou sem quarentenas ativas.
class QuarantineAlertsSection extends StatefulWidget {
  const QuarantineAlertsSection({super.key});

  @override
  State<QuarantineAlertsSection> createState() =>
      _QuarantineAlertsSectionState();
}

class _QuarantineAlertsSectionState extends State<QuarantineAlertsSection> {
  MarketQuarantineProvider? _provider;
  int _lastAnnouncement = 0;
  PortfolioStatus? _lastCustodyStatus;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final provider = Provider.of<MarketQuarantineProvider?>(
        context,
        listen: false,
      );
      _provider = provider;
      // Mensagens anteriores à montagem não devem ser anunciadas de novo.
      _lastAnnouncement = provider?.announcementVersion ?? 0;
      provider?.addListener(_announceIfNeeded);
      provider?.load();
    });
  }

  void _announceIfNeeded() {
    final provider = _provider;
    if (!mounted || provider == null) return;
    if (provider.announcementVersion != _lastAnnouncement &&
        provider.announcement != null) {
      _lastAnnouncement = provider.announcementVersion;
      // Carteira e GPS ficam vivos ao mesmo tempo; só a aba visível anuncia.
      if (!TickerMode.valuesOf(context).enabled) return;
      SemanticsService.sendAnnouncement(
        View.of(context),
        provider.announcement!,
        Directionality.of(context),
      );
    }
  }

  /// As abas ficam vivas, então a lista só seria carregada uma vez: acompanha
  /// as recargas da custódia (pull-to-refresh, upload, retomada) para refletir
  /// quarentenas abertas depois.
  void _reloadWhenCustodyReloads(
    MarketQuarantineProvider provider,
    PortfolioStatus? custody,
  ) {
    final previous = _lastCustodyStatus;
    _lastCustodyStatus = custody;
    if (previous == null || custody == null || custody == previous) return;
    if (custody != PortfolioStatus.success) return;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) provider.load();
    });
  }

  @override
  void dispose() {
    _provider?.removeListener(_announceIfNeeded);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final provider = Provider.of<MarketQuarantineProvider?>(context);
    if (provider == null) return const SizedBox.shrink();
    _reloadWhenCustodyReloads(
      provider,
      Provider.of<PortfolioProvider?>(context)?.custodyStatus,
    );
    final hasItems = provider.items.isNotEmpty;
    final hasFeedback = provider.feedback != null;
    final failed = provider.status == MarketQuarantineStatus.error;
    if (!hasItems && !hasFeedback && !failed) return const SizedBox.shrink();

    return Column(
      key: const Key('quarantine_alerts_section'),
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        if (hasFeedback)
          _FeedbackBanner(
            message: provider.feedback!,
            onDismiss: provider.dismissFeedback,
          ),
        if (failed && !hasItems) _LoadErrorBanner(onRetry: provider.load),
        for (final item in provider.items)
          Padding(
            padding: const EdgeInsets.only(bottom: 12),
            child: QuarantineAlertCard(
              quarantine: item,
              resuming: provider.isResuming(item.ticker),
              onResume: () => confirmAndResume(context, provider, item),
            ),
          ),
      ],
    );
  }
}

/// Pede confirmação e, se aceita, retoma a cotação do ativo.
Future<void> confirmAndResume(
  BuildContext context,
  MarketQuarantineProvider provider,
  MarketQuarantine quarantine,
) async {
  // Capturados antes de qualquer `await`: a retomada vale mesmo se a tela for desmontada.
  final portfolio = Provider.of<PortfolioProvider?>(context, listen: false);
  final tagId = Provider.of<TagProvider?>(
    context,
    listen: false,
  )?.selectedFilterTagId;
  final gps = Provider.of<GpsAporteProvider?>(context, listen: false);
  final confirmed = await showDialog<bool>(
    context: context,
    builder: (dialogContext) => AlertDialog(
      title: Text('Retomar cotação de ${quarantine.ticker}?'),
      content: Text(
        'A cotação recebida (${gpsMoney(dialogContext, quarantine.anomalousPrice)}) '
        'passará a valer para o patrimônio e o ativo volta a ser considerado na '
        'simulação do GPS de Aporte. Confirme apenas se a sua posição atual está '
        'correta.',
      ),
      actions: <Widget>[
        TextButton(
          onPressed: () => Navigator.of(dialogContext).pop(false),
          child: const Text('Cancelar'),
        ),
        FilledButton(
          key: const Key('quarantine_confirm_resume'),
          onPressed: () => Navigator.of(dialogContext).pop(true),
          child: const Text('Confirmar posição atual'),
        ),
      ],
    ),
  );
  if (confirmed != true) return;
  final changed = await provider.resume(quarantine.ticker);
  if (!changed) return;
  // A cotação voltou a valer: descarta o resultado do GPS e recarrega a carteira.
  gps?.invalidateSimulation();
  if (portfolio == null) return;
  await portfolio.refreshGlobalSummary();
  await Future.wait(<Future<void>>[
    portfolio.loadSummary(tagId: tagId),
    portfolio.loadCustodyPositions(tagId: tagId),
  ]);
}

class QuarantineAlertCard extends StatelessWidget {
  const QuarantineAlertCard({
    super.key,
    required this.quarantine,
    required this.resuming,
    required this.onResume,
  });

  final MarketQuarantine quarantine;
  final bool resuming;
  final VoidCallback onResume;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final frozen = gpsMoney(context, quarantine.frozenPrice);
    final variation = gpsFormatPercent(quarantine.variationPercent);
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: tokens.amberSurface,
        border: Border.all(color: tokens.amberBorder),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Wrap(
            spacing: 8,
            runSpacing: 8,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: <Widget>[
              Text(
                quarantine.ticker,
                style: const TextStyle(
                  fontWeight: FontWeight.bold,
                  fontSize: 16,
                ),
              ),
              const TriadStatusBadge(
                label: 'Cotação em verificação de evento corporativo',
                icon: Icons.hourglass_top_rounded,
                tone: TriadStatusTone.amber,
              ),
            ],
          ),
          const SizedBox(height: 8),
          Text(
            'Variação detectada: $variation. Saldo exibido com a cotação '
            'congelada em $frozen. Este ativo fica fora da simulação do GPS de '
            'Aporte até a verificação.',
            style: TextStyle(color: tokens.textSecondary, fontSize: 14),
          ),
          const SizedBox(height: 12),
          ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 48, minWidth: 48),
            child: OutlinedButton.icon(
              key: Key('quarantine_resume_${quarantine.ticker}'),
              onPressed: resuming ? null : onResume,
              icon: resuming
                  ? const SizedBox(
                      width: 16,
                      height: 16,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.check_circle_outline_rounded),
              label: const Text('Confirmar posição atual / Retomar cotação'),
            ),
          ),
        ],
      ),
    );
  }
}

class _FeedbackBanner extends StatelessWidget {
  const _FeedbackBanner({required this.message, required this.onDismiss});

  final String message;
  final VoidCallback onDismiss;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Semantics(
      liveRegion: true,
      container: true,
      child: Container(
        margin: const EdgeInsets.only(bottom: 12),
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        decoration: BoxDecoration(
          color: tokens.crimsonSurface,
          border: Border.all(color: tokens.crimsonBorder),
          borderRadius: BorderRadius.circular(8),
        ),
        child: Row(
          children: <Widget>[
            Icon(Icons.error_outline_rounded, color: tokens.crimson),
            const SizedBox(width: 8),
            Expanded(
              child: Text(message, key: const Key('quarantine_feedback')),
            ),
            IconButton(
              tooltip: 'Fechar aviso',
              onPressed: onDismiss,
              icon: const Icon(Icons.close_rounded),
            ),
          ],
        ),
      ),
    );
  }
}

class _LoadErrorBanner extends StatelessWidget {
  const _LoadErrorBanner({required this.onRetry});

  final Future<void> Function() onRetry;

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: Row(
        children: <Widget>[
          Expanded(
            child: Text(
              'Não foi possível verificar ativos em quarentena.',
              style: TextStyle(color: tokens.textSecondary),
            ),
          ),
          TextButton(
            key: const Key('quarantine_retry'),
            onPressed: onRetry,
            child: const Text('Tentar novamente'),
          ),
        ],
      ),
    );
  }
}
