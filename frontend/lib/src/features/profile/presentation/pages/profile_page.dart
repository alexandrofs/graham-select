import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/material.dart';
import '../../../../core/theme/kerno_tokens.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import 'package:frontend/src/core/theme/app_theme.dart';
import 'package:frontend/src/features/auth/data/auth_repository.dart';
import 'package:frontend/src/features/portfolio/presentation/providers/portfolio_provider.dart';
import 'package:frontend/src/features/profile/presentation/providers/profile_provider.dart';
import 'package:frontend/src/features/tags/presentation/providers/tag_provider.dart';
import 'package:frontend/src/features/profile/presentation/widgets/tier_badge.dart';
import 'package:frontend/src/features/profile/presentation/widgets/tier_comparison_card.dart';

class ProfilePage extends StatefulWidget {
  const ProfilePage({super.key});

  @override
  State<ProfilePage> createState() => _ProfilePageState();
}

class _ProfilePageState extends State<ProfilePage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ProfileProvider>().fetchProfile();
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.transparent,
      body: Consumer<ProfileProvider>(
        builder: (context, provider, child) {
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Padding(
                padding: const EdgeInsets.all(24.0),
                child: Text(
                  'Meu Perfil',
                  style: Theme.of(context).textTheme.headlineMedium?.copyWith(
                        fontWeight: FontWeight.bold,
                      ),
                ),
              ),
              Expanded(
                child: _buildStateContent(context, provider),
              ),
            ],
          );
        },
      ),
    );
  }

  Widget _buildStateContent(BuildContext context, ProfileProvider provider) {
    switch (provider.state) {
      case ProfileState.loading:
        return _buildLoadingState();
      case ProfileState.error:
        return _buildErrorState(provider.errorMessage);
      case ProfileState.success:
        return _buildContent(context, provider);
      case ProfileState.idle:
        return const SizedBox.shrink();
    }
  }

  Widget _buildLoadingState() {
    return const Center(
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          CircularProgressIndicator(),
          SizedBox(height: 16),
          Text('Carregando seu perfil...'),
        ],
      ),
    );
  }

  Widget _buildErrorState(String? error) {
    final tokens = KernoThemeData.of(context);
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24.0),
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            const Icon(Icons.error_outline, size: 60, color: Colors.red),
            const SizedBox(height: 16),
            Text(
              'Ocorreu um erro ao carregar seu perfil',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 8),
            Text(
              error ?? 'Erro desconhecido',
              textAlign: TextAlign.center,
              style: TextStyle(color: tokens.textSecondary),
            ),
            const SizedBox(height: 24),
            ElevatedButton.icon(
              onPressed: () => context.read<ProfileProvider>().fetchProfile(),
              icon: const Icon(Icons.refresh),
              label: const Text('Tentar Novamente'),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildContent(BuildContext context, ProfileProvider provider) {
    final tokens = KernoThemeData.of(context);
    final profile = provider.profile!;
    final isTrial =
        profile.tier.toUpperCase() == 'TRIAL' ||
        profile.commercialPlan?.toUpperCase() == 'PRO_TRIAL';

    return SingleChildScrollView(
      padding: const EdgeInsets.all(24.0),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // Header com Info do Usuário
          Row(
            children: [
              CircleAvatar(
                radius: 40,
                backgroundColor: AppTheme.primaryColor.withValues(alpha: 0.2),
                child: Text(
                  profile.fullName.isNotEmpty ? profile.fullName[0].toUpperCase() : 'U',
                  style: TextStyle(fontSize: 32, fontWeight: FontWeight.bold, color: tokens.textPrimary),
                ),
              ),
              const SizedBox(width: 20),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      profile.fullName,
                      style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.bold),
                    ),
                    Text(
                      profile.email,
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(color: tokens.textSecondary),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 32),

          // Card de Assinatura Atual
          Card(
            color: tokens.surfaceElevated,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(16),
              side: BorderSide(color: tokens.borderSubtle),
            ),
            child: Padding(
              padding: const EdgeInsets.all(20.0),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      const Text(
                        'Nível de Assinatura',
                        style: TextStyle(fontSize: 16, fontWeight: FontWeight.w500),
                      ),
                      TierBadge(
                        tier: (profile.commercialPlan?.isNotEmpty ?? false)
                            ? profile.commercialPlan!
                            : profile.tier,
                      ),
                    ],
                  ),
                  if (isTrial) ...[
                    const SizedBox(height: 20),
                    Container(
                      padding: const EdgeInsets.all(16),
                      decoration: BoxDecoration(
                        color: const Color(0xFFD97706).withValues(alpha: 0.1),
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: const Color(0xFFD97706).withValues(alpha: 0.3)),
                      ),
                      child: Row(
                        children: [
                          const Icon(Icons.timer_outlined, color: Color(0xFFD97706)),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  'Trial Expira em ${profile.daysRemaining ?? 0} dias',
                                  style: const TextStyle(fontWeight: FontWeight.bold, color: Color(0xFFD97706)),
                                ),
                                Text(
                                  'Aproveite todos os recursos Premium.',
                                  style: TextStyle(fontSize: 12, color: tokens.textSecondary),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ),
          const SizedBox(height: 40),

          // Comparação de Tiers
          const TierComparisonCard(),

          const SizedBox(height: 24),

          Card(
            color: tokens.surfaceElevated,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(16),
              side: BorderSide(color: tokens.borderSubtle),
            ),
            child: ListTile(
              key: const Key('profile_family_holding_button'),
              contentPadding: const EdgeInsets.symmetric(horizontal: 20, vertical: 12),
              leading: CircleAvatar(
                backgroundColor: AppTheme.primaryColor.withValues(alpha: 0.2),
                child: const Icon(Icons.family_restroom, color: AppTheme.primaryColor),
              ),
              title: const Text(
                'Holding Familiar (Multi-CPF)',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
              subtitle: Text(
                'Vincule CPFs de dependentes para importar extratos e consolidar a carteira da família.',
                style: TextStyle(color: tokens.textSecondary, fontSize: 13),
              ),
              trailing: const Icon(Icons.chevron_right),
              onTap: () => context.push('/family-profiles'),
            ),
          ),

          const SizedBox(height: 16),

          Card(
            color: tokens.surfaceElevated,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(16),
              side: BorderSide(color: tokens.borderSubtle),
            ),
            child: ListTile(
              key: const Key('profile_tags_management_button'),
              contentPadding: const EdgeInsets.symmetric(horizontal: 20, vertical: 12),
              leading: CircleAvatar(
                backgroundColor: AppTheme.primaryColor.withValues(alpha: 0.2),
                child: const Icon(Icons.label_outline, color: AppTheme.primaryColor),
              ),
              title: const Text(
                'Tags da Carteira',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
              subtitle: Text(
                'Crie e organize tags personalizadas para agrupar e filtrar seus ativos.',
                style: TextStyle(color: tokens.textSecondary, fontSize: 13),
              ),
              trailing: const Icon(Icons.chevron_right),
              onTap: () => context.push('/tags'),
            ),
          ),

          const SizedBox(height: 16),

          Card(
            color: tokens.surfaceElevated,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(16),
              side: BorderSide(color: tokens.borderSubtle),
            ),
            child: ListTile(
              key: const Key('profile_whatsapp_notifications_button'),
              contentPadding: const EdgeInsets.symmetric(horizontal: 20, vertical: 12),
              leading: CircleAvatar(
                backgroundColor: AppTheme.primaryColor.withValues(alpha: 0.2),
                child: const Icon(Icons.notifications_active_outlined, color: AppTheme.primaryColor),
              ),
              title: const Text(
                'Alertas via WhatsApp',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
              subtitle: Text(
                'Configure gatilhos de proventos, rebalanceamento e marcos de meta no seu WhatsApp.',
                style: TextStyle(color: tokens.textSecondary, fontSize: 13),
              ),
              trailing: const Icon(Icons.chevron_right),
              onTap: () => context.push('/notifications/whatsapp'),
            ),
          ),

          // Web Push só existe no navegador; no app nativo não é suportado.
          if (kIsWeb) ...[
            const SizedBox(height: 16),

            Card(
              color: tokens.surfaceElevated,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(16),
                side: BorderSide(color: tokens.borderSubtle),
              ),
              child: ListTile(
                key: const Key('profile_web_push_notifications_button'),
                contentPadding: const EdgeInsets.symmetric(horizontal: 20, vertical: 12),
                leading: CircleAvatar(
                  backgroundColor: AppTheme.primaryColor.withValues(alpha: 0.2),
                  child: const Icon(Icons.mark_chat_unread_outlined, color: AppTheme.primaryColor),
                ),
                title: const Text(
                  'Alertas Web Push (Graham)',
                  style: TextStyle(fontWeight: FontWeight.bold),
                ),
                subtitle: Text(
                  'Receba notificações no navegador quando um ativo entrar na Zona de Compra de Graham.',
                  style: TextStyle(color: tokens.textSecondary, fontSize: 13),
                ),
                trailing: const Icon(Icons.chevron_right),
                onTap: () => context.push('/notifications/web-push'),
              ),
            ),
          ],

          const SizedBox(height: 40),
          // Botão de Sair
          SizedBox(
            width: double.infinity,
            child: OutlinedButton.icon(
              key: const Key('profile_logout_button'),
              onPressed: () async {
                final authRepository = Provider.of<AuthRepository?>(context, listen: false);
                final portfolioProvider = Provider.of<PortfolioProvider?>(context, listen: false);
                final profileProvider = Provider.of<ProfileProvider?>(context, listen: false);
                final tagProvider = Provider.of<TagProvider?>(context, listen: false);

                await authRepository?.signOut();
                portfolioProvider?.reset();
                profileProvider?.reset();
                tagProvider?.reset();

                if (!context.mounted) return;
                context.go('/login');
              },
              icon: const Icon(Icons.logout, color: Colors.redAccent),
              label: const Text('Sair da Conta', style: TextStyle(color: Colors.redAccent)),
              style: OutlinedButton.styleFrom(
                side: const BorderSide(color: Colors.redAccent),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
