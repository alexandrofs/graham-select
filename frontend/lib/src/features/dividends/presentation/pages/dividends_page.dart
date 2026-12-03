import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../domain/entities/relevant_fact.dart';
import '../providers/dividend_provider.dart';
import '../widgets/dividend_schedule_card.dart';
import '../widgets/dividend_summary_header.dart';
import '../widgets/relevant_fact_card.dart';

class DividendsPage extends StatefulWidget {
  const DividendsPage({super.key});

  @override
  State<DividendsPage> createState() => _DividendsPageState();
}

class _DividendsPageState extends State<DividendsPage> with SingleTickerProviderStateMixin {
  KernoThemeData get t => KernoThemeData.of(context);

  late TabController _tabController;

  @override
  void initState() {
    super.initState();
    _tabController = TabController(length: 2, vsync: this);
    _tabController.addListener(() {
      if (!_tabController.indexIsChanging) {
        context.read<DividendProvider>().setSelectedTab(_tabController.index);
      }
    });

    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<DividendProvider>().loadData();
    });
  }

  @override
  void dispose() {
    _tabController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.transparent,
      body: Consumer<DividendProvider>(
        builder: (context, provider, _) {
          return SingleChildScrollView(
            padding: const EdgeInsets.all(24.0),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                _buildHeader(context, provider),
                const SizedBox(height: 20),
                DividendSummaryHeader(
                  estimatedTotal: provider.totalEstimatedNext30Days,
                  hasShares: provider.schedule.any((d) => (d.userShares ?? 0) > 0),
                ),
                const SizedBox(height: 24),
                _buildTabBar(),
                const SizedBox(height: 16),
                if (provider.isLoading)
                  _buildSkeleton()
                else if (provider.errorMessage != null)
                  _buildErrorState(provider)
                else
                  _buildContent(provider),
              ],
            ),
          );
        },
      ),
    );
  }

  Widget _buildHeader(BuildContext context, DividendProvider provider) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.spaceBetween,
      children: [
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Agenda de Proventos & Fatos Relevantes',
                style: TextStyle(
                  fontSize: 22,
                  fontWeight: FontWeight.bold,
                  color: t.textPrimary,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                'Acompanhe datas COM, pagamentos previstos e comunicados de mercado',
                style: TextStyle(
                  fontSize: 13,
                  color: t.textSecondary,
                ),
              ),
            ],
          ),
        ),
        Row(
          children: [
            FilterChip(
              key: const Key('dividends_only_my_assets_toggle'),
              label: const Text('Meus Ativos'),
              selected: provider.onlyMyAssets,
              onSelected: (_) => provider.toggleOnlyMyAssets(),
              selectedColor: t.brandPrimary.withValues(alpha: 0.25),
              checkmarkColor: t.brandPrimary,
              labelStyle: TextStyle(
                color: provider.onlyMyAssets ? t.brandPrimary : t.textSecondary,
                fontWeight: provider.onlyMyAssets ? FontWeight.bold : FontWeight.normal,
                fontSize: 12,
              ),
            ),
            const SizedBox(width: 8),
            ActionChip(
              key: const Key('dividends_date_range_button'),
              avatar: Icon(
                Icons.calendar_today_rounded,
                size: 14,
                color: provider.startDate != null ? t.brandPrimary : t.textSecondary,
              ),
              label: Text(
                provider.startDate != null && provider.endDate != null
                    ? '${provider.startDate!.day}/${provider.startDate!.month} - ${provider.endDate!.day}/${provider.endDate!.month}'
                    : 'Período',
                style: TextStyle(
                  color: provider.startDate != null ? t.brandPrimary : t.textSecondary,
                  fontSize: 12,
                ),
              ),
              backgroundColor: provider.startDate != null
                  ? t.brandPrimary.withValues(alpha: 0.15)
                  : t.surfaceElevated,
              onPressed: () => _pickDateRange(context, provider),
            ),
            if (provider.startDate != null) ...[
              const SizedBox(width: 4),
              IconButton(
                icon: Icon(Icons.close_rounded, size: 16, color: t.textMuted),
                tooltip: 'Limpar período',
                onPressed: () => provider.clearDateRange(),
              ),
            ],
            const SizedBox(width: 8),
            IconButton(
              key: const Key('dividends_refresh_button'),
              icon: Icon(Icons.refresh_rounded, color: t.textSecondary),
              tooltip: 'Recarregar dados',
              onPressed: () => provider.loadData(),
            ),
          ],
        ),
      ],
    );
  }

  Widget _buildTabBar() {
    return Container(
      decoration: BoxDecoration(
        color: t.surfaceElevated,
        borderRadius: BorderRadius.circular(12),
      ),
      child: TabBar(
        controller: _tabController,
        indicatorColor: t.brandPrimary,
        indicatorSize: TabBarIndicatorSize.tab,
        labelColor: t.textPrimary,
        unselectedLabelColor: t.textMuted,
        tabs: const [
          Tab(
            icon: Icon(Icons.calendar_month_rounded, size: 18),
            text: 'Agenda de Proventos',
          ),
          Tab(
            icon: Icon(Icons.article_outlined, size: 18),
            text: 'Fatos Relevantes',
          ),
        ],
      ),
    );
  }

  Widget _buildContent(DividendProvider provider) {
    if (_tabController.index == 0) {
      if (provider.schedule.isEmpty) {
        return _buildEmptyState('Nenhum provento programado encontrado no momento.');
      }
      return ListView.builder(
        key: const Key('dividends_schedule_list'),
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        itemCount: provider.schedule.length,
        itemBuilder: (context, index) {
          final item = provider.schedule[index];
          return DividendScheduleCard(announcement: item);
        },
      );
    } else {
      if (provider.facts.isEmpty) {
        return _buildEmptyState('Nenhum fato relevante recente encontrado.');
      }
      return ListView.builder(
        key: const Key('relevant_facts_list'),
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        itemCount: provider.facts.length,
        itemBuilder: (context, index) {
          final fact = provider.facts[index];
          return RelevantFactCard(
            fact: fact,
            onOpenUrl: () => _openFactUrl(context, fact),
          );
        },
      );
    }
  }

  Widget _buildSkeleton() {
    return Column(
      key: const Key('dividends_skeleton'),
      children: List.generate(4, (index) {
        return Card(
          margin: const EdgeInsets.only(bottom: 12),
          child: Padding(
            padding: const EdgeInsets.all(16.0),
            child: Row(
              children: [
                Container(
                  width: 60,
                  height: 24,
                  decoration: BoxDecoration(
                    color: t.surfaceSubtle,
                    borderRadius: BorderRadius.circular(4),
                  ),
                ),
                const SizedBox(width: 16),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Container(
                        width: 120,
                        height: 14,
                        color: t.surfaceSubtle,
                      ),
                      const SizedBox(height: 8),
                      Container(
                        width: 200,
                        height: 12,
                        color: t.surfaceSubtle,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        );
      }),
    );
  }

  Widget _buildEmptyState(String message) {
    return Center(
      key: const Key('dividends_empty_state'),
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 48.0),
        child: Column(
          children: [
            Icon(
              Icons.event_busy_rounded,
              size: 48,
              color: t.textMuted,
            ),
            const SizedBox(height: 12),
            Text(
              message,
              style: TextStyle(
                color: t.textMuted,
                fontSize: 14,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildErrorState(DividendProvider provider) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 36.0),
        child: Column(
          children: [
            Icon(Icons.error_outline_rounded, size: 40, color: t.crimson),
            const SizedBox(height: 12),
            Text(
              provider.errorMessage ?? 'Ocorreu um erro ao carregar os dados.',
              style: TextStyle(color: t.textSecondary),
            ),
            const SizedBox(height: 16),
            ElevatedButton.icon(
              onPressed: () => provider.loadData(),
              icon: const Icon(Icons.refresh_rounded, size: 16),
              label: const Text('Tentar novamente'),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _pickDateRange(BuildContext context, DividendProvider provider) async {
    final initialDateRange = provider.startDate != null && provider.endDate != null
        ? DateTimeRange(start: provider.startDate!, end: provider.endDate!)
        : null;

    final picked = await showDateRangePicker(
      context: context,
      firstDate: DateTime(2020),
      lastDate: DateTime(2035),
      initialDateRange: initialDateRange,
      builder: (context, child) {
        return Theme(
          data: Theme.of(context).copyWith(
            colorScheme: ColorScheme.dark(
              primary: t.brandPrimary,
              onPrimary: t.textOnPrimary,
              surface: t.surfaceElevated,
              onSurface: t.textPrimary,
            ),
          ),
          child: child!,
        );
      },
    );

    if (picked != null) {
      provider.setDateRange(picked.start, picked.end);
    }
  }

  void _openFactUrl(BuildContext context, RelevantFact fact) {
    if (fact.sourceUrl == null || fact.sourceUrl!.isEmpty) return;
    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('${fact.ticker} - Documento Oficial'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(fact.title, style: const TextStyle(fontWeight: FontWeight.bold)),
            const SizedBox(height: 12),
            const Text('Link do comunicado oficial na fonte:'),
            const SizedBox(height: 6),
            SelectableText(
              fact.sourceUrl!,
              style: TextStyle(color: t.brandPrimary),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('Fechar'),
          ),
        ],
      ),
    );
  }
}
