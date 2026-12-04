import 'package:flutter/material.dart';
import '../../../../core/theme/kerno_tokens.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import '../../../goals/domain/entities/goal_projection.dart';
import '../../../goals/domain/services/time_to_goal_calculator.dart';
import '../../../goals/presentation/providers/goals_provider.dart';
import '../../../goals/presentation/widgets/goal_health_checklist_card.dart';
import '../../../goals/presentation/widgets/motivational_clock_card.dart';
import '../../../profile/presentation/providers/profile_provider.dart';
import '../../../portfolio/presentation/widgets/b3_ingestion_crud_sheet.dart';
import '../../../portfolio/presentation/providers/portfolio_provider.dart';
import '../../../portfolio/presentation/widgets/portfolio_kpi_card.dart';
import '../../../portfolio/presentation/widgets/financial_data_table.dart';
import '../../../portfolio/presentation/widgets/asset_allocation_donut_chart.dart';
import '../../../portfolio/presentation/widgets/wealth_hero_card.dart';
import '../../../portfolio/presentation/widgets/macro_class_distribution_card.dart';
import '../../../portfolio/presentation/widgets/portfolio_onboarding_card.dart';
import '../../../market_quarantine/presentation/widgets/quarantine_alerts_section.dart';
import '../../../tags/presentation/providers/tag_provider.dart';
import '../../../tags/presentation/widgets/analytical_lens_tabs.dart';
import '../../../tags/presentation/widgets/dashboard_tag_filter_bar.dart';

class DashboardPage extends StatefulWidget {
  const DashboardPage({super.key});

  @override
  State<DashboardPage> createState() => _DashboardPageState();
}

class _DashboardPageState extends State<DashboardPage>
    with TagLensSyncMixin<DashboardPage> {
  /// Largura máxima do conteúdo no Dashboard Patrimonial Web (DESIGN.md → Layout).
  static const double _maxContentWidth = 1200;

  bool _initialAccountLoaded = false;

  /// Zero-Blank-Screen: carteira carregada, sem posições e sem filtro de tag.
  static bool _shouldShowOnboarding(PortfolioProvider provider, bool hasTag) {
    return !hasTag &&
        provider.status == PortfolioStatus.success &&
        provider.custodyStatus == PortfolioStatus.success &&
        provider.rawCustodyPositions.isEmpty;
  }

  @override
  Future<void> onLensChanged(String? tagId) async {
    if (!mounted) return;
    final portfolioProvider = context.read<PortfolioProvider>();
    final goalsProvider = Provider.of<GoalsProvider?>(context, listen: false);
    final isInitialLoad = !_initialAccountLoaded;
    _initialAccountLoaded = true;

    if (isInitialLoad) {
      context.read<ProfileProvider>().fetchProfile();
    }
    portfolioProvider.loadCustodyPositions(tagId: tagId);
    await Future.wait([
      portfolioProvider.loadSummary(tagId: tagId),
      if (tagId != null && portfolioProvider.globalSummary == null)
        portfolioProvider.refreshGlobalSummary(),
      if (isInitialLoad && goalsProvider != null) goalsProvider.loadGoal(),
    ]);
    if (!mounted) return;
    final goalSummary =
        portfolioProvider.globalSummary ?? portfolioProvider.summary;
    if (isInitialLoad &&
        goalsProvider != null &&
        goalsProvider.currentGoal != null &&
        goalSummary != null) {
      goalsProvider.recalculateLocalProjection(
        currentEquity: goalSummary.totalEquity,
        grossYieldPercentage: goalSummary.grossYieldPercentage,
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final goalsProvider = Provider.of<GoalsProvider?>(context);
    final tagProvider = Provider.of<TagProvider?>(context);
    return Scaffold(
      backgroundColor: Colors.transparent,
      body: SingleChildScrollView(
        padding: EdgeInsets.symmetric(
          horizontal: MediaQuery.sizeOf(context).width < 600
              ? KernoSpacing.screenMarginMobile
              : KernoSpacing.screenMarginDesktop,
          vertical: KernoSpacing.s6,
        ),
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: _maxContentWidth),
            child: Consumer<PortfolioProvider>(
              builder: (context, provider, child) {
                final currentGoal = goalsProvider?.currentGoal;
                final goalSummary = provider.globalSummary ?? provider.summary;
                GoalProjection? effectiveProjection = goalsProvider?.projection;
                if (currentGoal != null && effectiveProjection == null) {
                  effectiveProjection = TimeToGoalCalculator.calculate(
                    goalType: currentGoal.goalType,
                    targetValue: currentGoal.targetValue,
                    currentEquity: goalSummary?.totalEquity ?? 0.0,
                    monthlyContribution: currentGoal.monthlyContribution,
                    annualYieldPercentage:
                        goalSummary?.grossYieldPercentage ?? 0.0,
                  );
                }

                final activeTag = tagProvider?.selectedFilterTag;
                final effectiveUntaggedTickers = tagProvider == null
                    ? provider.untaggedTickers
                    : provider.untaggedTickers
                          .where((t) => tagProvider.tagsForTicker(t).isEmpty)
                          .toList();
                final untaggedCount = provider.untaggedTickers.isNotEmpty
                    ? effectiveUntaggedTickers.length
                    : provider.untaggedAssetsCount;

                return Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    LayoutBuilder(
                      builder: (context, constraints) {
                        // Em telas estreitas (mobile) o botão não cabe ao lado do título:
                        // empilha para evitar overflow e texto quebrado letra a letra.
                        final isNarrow = constraints.maxWidth < 600;
                        final titleBlock = Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'Bem-vindo ao seu Dashboard',
                              style: Theme.of(context).textTheme.headlineMedium
                                  ?.copyWith(fontWeight: FontWeight.bold),
                            ),
                            const SizedBox(height: 8),
                            Text(
                              'Acompanhe seu patrimônio e a prioridade matemática de aporte do seu Diagrama.',
                              style: Theme.of(context).textTheme.bodyLarge
                                  ?.copyWith(
                                    color: KernoThemeData.of(
                                      context,
                                    ).textSecondary,
                                  ),
                            ),
                          ],
                        );
                        final updateButton = FilledButton.icon(
                          style: FilledButton.styleFrom(
                            minimumSize: const Size(48, 48),
                          ),
                          onPressed: () => B3IngestionCrudSheet.show(context),
                          icon: const Icon(Icons.add_chart),
                          label: const Text('Atualizar Carteira / + Ativo'),
                        );
                        if (isNarrow) {
                          return Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              titleBlock,
                              const SizedBox(height: 16),
                              Wrap(
                                spacing: 12,
                                runSpacing: 12,
                                crossAxisAlignment: WrapCrossAlignment.center,
                                children: [
                                  if (provider.isReceivingLiveUpdates)
                                    const LiveUpdatesBadge(),
                                  updateButton,
                                ],
                              ),
                            ],
                          );
                        }
                        return Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Expanded(child: titleBlock),
                            if (provider.isReceivingLiveUpdates)
                              const Padding(
                                padding: EdgeInsets.only(left: 16.0),
                                child: LiveUpdatesBadge(),
                              ),
                            const SizedBox(width: 12),
                            updateButton,
                          ],
                        );
                      },
                    ),
                    if (provider.isOfflineCache &&
                        provider.lastSyncedAt != null) ...[
                      const SizedBox(height: 12),
                      _OfflineCacheBanner(lastSyncedAt: provider.lastSyncedAt!),
                    ],
                    if (tagProvider != null) ...[
                      const SizedBox(height: 20),
                      const DashboardTagFilterBar(),
                      if (activeTag != null) ...[
                        const SizedBox(height: 12),
                        const ActiveTagLensBadge(),
                      ],
                      if (activeTag != null && untaggedCount > 0) ...[
                        const SizedBox(height: 12),
                        _UntaggedAssetsBanner(
                          count: untaggedCount,
                          onAssociatePressed: () {
                            if (effectiveUntaggedTickers.isEmpty) return;
                            UntaggedAssetsQuickSheet.show(
                              context,
                              untaggedTickers: effectiveUntaggedTickers,
                              tagProvider: tagProvider,
                              onTagsUpdated: () async {
                                final activeTagId =
                                    tagProvider.selectedFilterTagId;
                                await provider.refreshGlobalSummary();
                                await Future.wait([
                                  provider.loadSummary(tagId: activeTagId),
                                  provider.loadCustodyPositions(
                                    tagId: activeTagId,
                                  ),
                                ]);
                              },
                            );
                          },
                        ),
                      ],
                    ],
                    const SizedBox(height: 24),
                    const QuarantineAlertsSection(),
                    if (provider.status != PortfolioStatus.error) ...[
                      WealthHeroCard(
                        summary: provider.summary,
                        isLoading: provider.status == PortfolioStatus.loading,
                        priceUpdatedAt: provider.custodyMetaPriceUpdatedAt,
                        hasCachePrice: provider.rawCustodyPositions.any(
                          (pos) => pos.priceSource == 'CACHE',
                        ),
                        isOfflineCache: provider.isOfflineCache,
                        activeTagName: activeTag?.name,
                      ),
                      const SizedBox(height: 20),
                    ],
                    if (_shouldShowOnboarding(provider, activeTag != null)) ...[
                      const PortfolioOnboardingCard(),
                      const SizedBox(height: 20),
                    ],
                    AnimatedSwitcher(
                      duration: const Duration(milliseconds: 250),
                      child: _buildKpiSection(context, provider, tagProvider),
                    ),
                    if (provider.rawCustodyPositions.isNotEmpty) ...[
                      const SizedBox(height: 24),
                      MacroClassDistributionCard(
                        positions: provider.rawCustodyPositions,
                      ),
                    ],
                    if (goalsProvider != null) ...[
                      const SizedBox(height: 32),
                      MotivationalClockCard(
                        goal: currentGoal,
                        projection: effectiveProjection,
                      ),
                      if (currentGoal != null) ...[
                        const SizedBox(height: 24),
                        GoalHealthChecklistCard(
                          goal: currentGoal,
                          currentEquity: goalSummary?.totalEquity ?? 0.0,
                          annualYieldPercentage:
                              goalSummary?.grossYieldPercentage ?? 0.0,
                        ),
                      ],
                    ],
                    const SizedBox(height: 32),
                    AnimatedSwitcher(
                      duration: const Duration(milliseconds: 250),
                      child: AssetAllocationDonutChart(
                        key: ValueKey(
                          'donut_${provider.activeTagId}_${provider.custodyStatus}_${provider.rawCustodyPositions.length}_${provider.rawCustodyPositions.fold<double>(0, (sum, p) => sum + p.marketValue)}',
                        ),
                      ),
                    ),
                    const SizedBox(height: 32),
                    AnimatedSwitcher(
                      duration: const Duration(milliseconds: 250),
                      child: FinancialDataTable(
                        key: ValueKey(
                          'table_${provider.activeTagId}_${provider.custodyStatus}_${provider.rawCustodyPositions.length}',
                        ),
                      ),
                    ),
                  ],
                );
              },
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildKpiSection(
    BuildContext context,
    PortfolioProvider provider,
    TagProvider? tagProvider,
  ) {
    final tokens = KernoThemeData.of(context);
    if (provider.status == PortfolioStatus.error) {
      return Container(
        key: const ValueKey('error'),
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
          color: tokens.crimsonSurface,
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: tokens.crimsonBorder),
        ),
        child: Row(
          children: [
            Icon(Icons.error_outline, color: tokens.crimson),
            const SizedBox(width: 12),
            Expanded(
              child: Text(
                'Erro ao carregar resumo: ${provider.errorMessage ?? "Erro desconhecido"}',
                style: TextStyle(color: tokens.crimson),
              ),
            ),
            TextButton(
              onPressed: () =>
                  provider.loadSummary(tagId: tagProvider?.selectedFilterTagId),
              child: const Text('Tentar novamente'),
            ),
          ],
        ),
      );
    }

    final summary = provider.summary;
    final isLoading = provider.status == PortfolioStatus.loading;

    return GridView.count(
      key: ValueKey(
        summary != null
            ? 'kpi_${provider.activeTagId}_${summary.totalEquity}_${summary.grossYieldPercentage}_${summary.accumulatedDividends}'
            : 'loading_${provider.activeTagId}',
      ),
      crossAxisCount: MediaQuery.of(context).size.width > 1200
          ? 4
          : (MediaQuery.of(context).size.width > 800 ? 2 : 1),
      crossAxisSpacing: 16,
      mainAxisSpacing: 16,
      shrinkWrap: true,
      physics: const NeverScrollableScrollPhysics(),
      // Altura fixa escalada pelo textScaler (sem truncar valores em R$).
      mainAxisExtent:
          136 * MediaQuery.textScalerOf(context).scale(1).clamp(1.0, 2.0),
      children: [
        PortfolioKpiCard(
          title: 'Patrimônio Total',
          value: summary?.totalEquity ?? 0,
          isLoading: isLoading,
        ),
        PortfolioKpiCard(
          title: 'Rendimento Bruto',
          value: summary?.grossYieldPercentage ?? 0,
          isPercentage: true,
          isCurrency: false,
          isLoading: isLoading,
        ),
        PortfolioKpiCard(
          title: 'Dividendos Acumulados',
          value: summary?.accumulatedDividends ?? 0,
          isLoading: isLoading,
        ),
        PortfolioKpiCard(
          title: 'Projeção Mensal',
          value: summary?.monthlyProjection ?? 0,
          isLoading: isLoading,
        ),
      ],
    );
  }
}

class _UntaggedAssetsBanner extends StatelessWidget {
  const _UntaggedAssetsBanner({
    required this.count,
    required this.onAssociatePressed,
  });

  final int count;
  final VoidCallback onAssociatePressed;

  @override
  Widget build(BuildContext context) {
    final message = count == 1
        ? '1 ativo sem tag não está sendo exibido'
        : '$count ativos sem tag não estão sendo exibidos';

    final tokens = KernoThemeData.of(context);
    return Container(
      key: const Key('untagged_assets_banner'),
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      decoration: BoxDecoration(
        color: tokens.amberSurface,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: tokens.amberBorder),
      ),
      child: Row(
        children: [
          Icon(Icons.info_outline_rounded, size: 18, color: tokens.amber),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              message,
              style: TextStyle(
                fontFamily: 'Inter',
                fontSize: 13,
                color: tokens.textPrimary,
              ),
            ),
          ),
          TextButton(
            key: const Key('associate_untagged_assets_button'),
            style: TextButton.styleFrom(
              minimumSize: const Size(48, 40),
              foregroundColor: tokens.amber,
            ),
            onPressed: onAssociatePressed,
            child: const Text(
              'Associar agora',
              style: TextStyle(fontWeight: FontWeight.w600),
            ),
          ),
        ],
      ),
    );
  }
}

class LiveUpdatesBadge extends StatefulWidget {
  const LiveUpdatesBadge({super.key});

  @override
  State<LiveUpdatesBadge> createState() => _LiveUpdatesBadgeState();
}

class _LiveUpdatesBadgeState extends State<LiveUpdatesBadge>
    with SingleTickerProviderStateMixin {
  late AnimationController _controller;
  late Animation<double> _animation;

  @override
  void initState() {
    super.initState();
    _controller = AnimationController(
      vsync: this,
      duration: const Duration(seconds: 1),
    )..repeat(reverse: true);

    _animation = Tween<double>(
      begin: 0.3,
      end: 1.0,
    ).animate(CurvedAnimation(parent: _controller, curve: Curves.easeInOut));
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: tokens.emeraldSurface,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: tokens.emeraldBorder),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          AnimatedBuilder(
            animation: _animation,
            builder: (context, child) {
              return Opacity(
                opacity: _animation.value,
                child: Container(
                  width: 8,
                  height: 8,
                  decoration: BoxDecoration(
                    color: tokens.emerald,
                    shape: BoxShape.circle,
                  ),
                ),
              );
            },
          ),
          const SizedBox(width: 6),
          Text(
            'Ao vivo',
            style: TextStyle(
              color: tokens.emerald,
              fontSize: 12,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}

class _OfflineCacheBanner extends StatelessWidget {
  final DateTime lastSyncedAt;

  const _OfflineCacheBanner({required this.lastSyncedAt});

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);
    final formatted = DateFormat(
      'dd/MM/yyyy HH:mm',
    ).format(lastSyncedAt.toLocal());
    return Container(
      key: const Key('offline_cache_banner'),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      decoration: BoxDecoration(
        color: tokens.amberSurface,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: tokens.amberBorder),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(Icons.cloud_off_rounded, size: 16, color: tokens.amber),
          const SizedBox(width: 8),
          Flexible(
            child: Text(
              'Modo offline · Última sincronização em $formatted',
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                color: tokens.amber,
                fontWeight: FontWeight.w500,
              ),
            ),
          ),
        ],
      ),
    );
  }
}
