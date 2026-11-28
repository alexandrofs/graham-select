import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/theme/app_theme.dart';
import 'package:frontend/src/features/family_holding/domain/entities/family_profile_entity.dart';
import 'package:frontend/src/features/family_holding/domain/repositories/family_profile_repository.dart';
import 'package:frontend/src/features/family_holding/presentation/providers/family_profile_provider.dart';
import 'package:frontend/src/features/family_holding/presentation/widgets/multi_cpf_selector.dart';
import 'package:frontend/src/features/portfolio/domain/entities/custody_position.dart';
import 'package:frontend/src/features/portfolio/domain/entities/monthly_evolution.dart';
import 'package:frontend/src/features/portfolio/domain/entities/portfolio_summary.dart';
import 'package:frontend/src/features/portfolio/domain/entities/trade.dart';
import 'package:frontend/src/features/portfolio/domain/repositories/portfolio_repository.dart';
import 'package:frontend/src/features/portfolio/presentation/providers/portfolio_provider.dart';
import 'package:frontend/src/features/profile/data/models/user_profile_model.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

class _StubFamilyRepo implements FamilyProfileRepository {
  final List<FamilyProfileEntity> profiles;

  _StubFamilyRepo(this.profiles);

  @override
  Future<List<FamilyProfileEntity>> fetchProfiles() async => profiles;

  @override
  Future<FamilyProfileEntity> linkProfile({
    required String cpf,
    required String name,
    String? relationship,
    bool isMinor = false,
    bool legalGuardianConsent = false,
  }) async =>
      throw UnimplementedError();

  @override
  Future<void> unlinkProfile(String profileId) async {}
}

class _StubPortfolioRepo implements PortfolioRepository {
  final List<String?> summaryProfileCalls = [];
  final List<String?> custodyProfileCalls = [];
  final List<String?> evolutionProfileCalls = [];

  @override
  Future<PortfolioSummary> getSummary({String? tagId, String? profileId}) async {
    summaryProfileCalls.add(profileId);
    return PortfolioSummary(
      totalEquity: 1000.0,
      grossYieldPercentage: 5.0,
      accumulatedDividends: 50.0,
      monthlyProjection: 10.0,
    );
  }

  @override
  Future<({
    List<CustodyPosition> positions,
    DateTime? metaPriceUpdatedAt,
    int untaggedAssetsCount,
    List<String> untaggedTickers,
  })> getCustodyPositions({String? tagId, String? profileId}) async {
    custodyProfileCalls.add(profileId);
    return (
      positions: const <CustodyPosition>[],
      metaPriceUpdatedAt: null,
      untaggedAssetsCount: 0,
      untaggedTickers: const <String>[],
    );
  }

  @override
  Future<PortfolioEvolution> getPortfolioEvolution({
    String? tagId,
    String? profileId,
  }) async {
    evolutionProfileCalls.add(profileId);
    return const PortfolioEvolution(monthlyData: <MonthlyEvolution>[]);
  }

  @override
  Future<List<Trade>> getManualTrades() async => const [];

  @override
  Future<Trade> createManualTrade({
    required String ticker,
    required String side,
    required DateTime tradeDate,
    required double quantity,
    required double price,
    required String broker,
    String? assetClass,
    String? profileId,
  }) async =>
      throw UnimplementedError();

  @override
  Future<Trade> updateManualTrade({
    required String id,
    required String ticker,
    required String side,
    required DateTime tradeDate,
    required double quantity,
    required double price,
    required String broker,
    String? assetClass,
    String? profileId,
  }) async =>
      throw UnimplementedError();

  @override
  Future<void> deleteManualTrade(String id) async {}
}

void main() {
  testWidgets('exibe badge "Pausado no Free — Upgrade Pro" para conta Free',
      (tester) async {
    final freeProfile = UserProfile(
      id: 1,
      email: 'free@kerno.afsdigital.com.br',
      fullName: 'Free User',
      tier: 'FREE',
      commercialPlan: 'FREE',
    );

    final router = GoRouter(
      initialLocation: '/',
      routes: [
        GoRoute(
          path: '/',
          builder: (_, _) => Scaffold(
            body: MultiCpfSelector(profile: freeProfile),
          ),
        ),
        GoRoute(
          path: '/profile',
          builder: (_, _) => const Scaffold(body: Text('Profile Route')),
        ),
      ],
    );

    await tester.pumpWidget(
      MaterialApp.router(
        theme: AppTheme.lightTheme,
        routerConfig: router,
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('multi_cpf_free_upgrade_badge')), findsOneWidget);
    expect(find.text('Pausado no Free — Upgrade Pro'), findsOneWidget);

    await tester.tap(find.byKey(const Key('multi_cpf_free_upgrade_badge')));
    await tester.pumpAndSettle();

    expect(find.text('Profile Route'), findsOneWidget);
  });

  testWidgets(
      'MultiCpfSelector alterna profileId ativo e recarrega PortfolioProvider',
      (tester) async {
    final proProfile = UserProfile(
      id: 2,
      email: 'pro@kerno.afsdigital.com.br',
      fullName: 'Pro User',
      tier: 'PREMIUM',
      commercialPlan: 'FOUNDER_LIFETIME',
    );

    final familyRepo = _StubFamilyRepo([
      const FamilyProfileEntity(
        id: 'dep-1',
        name: 'Maria Silva',
        cpfMasked: '***.982.247-**',
        relationship: 'Cônjuge',
        active: true,
      ),
    ]);
    final familyProvider = FamilyProfileProvider(repository: familyRepo);
    await familyProvider.fetchProfiles();

    final portfolioRepo = _StubPortfolioRepo();
    final portfolioProvider = PortfolioProvider(portfolioRepo);

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider<FamilyProfileProvider>.value(
            value: familyProvider,
          ),
          ChangeNotifierProvider<PortfolioProvider>.value(
            value: portfolioProvider,
          ),
        ],
        child: MaterialApp(
          theme: AppTheme.lightTheme,
          home: Scaffold(
            body: MultiCpfSelector(profile: proProfile),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('multi_cpf_selector')), findsOneWidget);
    expect(find.text('Todos os CPFs'), findsOneWidget);

    await tester.tap(find.byKey(const Key('multi_cpf_selector')));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Maria Silva (***.982.247-**)'));
    await tester.pumpAndSettle();

    expect(familyProvider.selectedProfileId, 'dep-1');
    expect(portfolioProvider.activeProfileId, 'dep-1');
    expect(portfolioRepo.summaryProfileCalls, contains('dep-1'));
    expect(portfolioRepo.custodyProfileCalls, contains('dep-1'));
    expect(portfolioRepo.evolutionProfileCalls, contains('dep-1'));
  });
}
