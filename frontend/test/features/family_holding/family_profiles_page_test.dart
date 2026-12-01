import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:frontend/src/core/theme/app_theme.dart';
import 'package:frontend/src/features/family_holding/data/datasources/family_profile_remote_datasource.dart';
import 'package:frontend/src/features/family_holding/domain/entities/family_profile_entity.dart';
import 'package:frontend/src/features/family_holding/domain/repositories/family_profile_repository.dart';
import 'package:frontend/src/features/family_holding/presentation/pages/family_profiles_page.dart';
import 'package:frontend/src/features/family_holding/presentation/providers/family_profile_provider.dart';

class MockFamilyRepo implements FamilyProfileRepository {
  List<FamilyProfileEntity> items = [];
  bool throwPremium = false;

  @override
  Future<List<FamilyProfileEntity>> fetchProfiles() async {
    if (throwPremium) {
      throw const PremiumRequiredException('Exclusivo Premium');
    }
    return items;
  }

  @override
  Future<FamilyProfileEntity> linkProfile({
    required String cpf,
    required String name,
    String? relationship,
    bool isMinor = false,
    bool legalGuardianConsent = false,
  }) async {
    final created = FamilyProfileEntity(
      id: 'new-id',
      name: name,
      cpfMasked: '***.982.247-**',
      relationship: relationship,
      active: true,
      isMinor: isMinor,
      legalGuardianConsent: legalGuardianConsent,
    );
    items = [...items, created];
    return created;
  }

  @override
  Future<void> unlinkProfile(String profileId) async {
    items = items.where((e) => e.id != profileId).toList();
  }
}

void main() {
  Widget wrapWithProvider(FamilyProfileProvider provider) {
    return MaterialApp(
      theme: AppTheme.darkTheme,
      home: ChangeNotifierProvider<FamilyProfileProvider>.value(
        value: provider,
        child: const FamilyProfilesPage(),
      ),
    );
  }

  testWidgets('exibe estado vazio e permite vincular e desvincular CPF', (tester) async {
    final repo = MockFamilyRepo();
    final provider = FamilyProfileProvider(repository: repo);

    await tester.pumpWidget(wrapWithProvider(provider));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('family_profiles_empty_state')), findsOneWidget);

    await tester.tap(find.byKey(const Key('family_profile_add_button')));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('family_profile_name_input')), 'Maria Silva');
    await tester.enterText(find.byKey(const Key('family_profile_cpf_input')), '52998224725');
    await tester.enterText(find.byKey(const Key('family_profile_relationship_input')), 'Cônjuge');
    await tester.tap(find.byKey(const Key('family_profile_save_button')));
    await tester.pumpAndSettle();

    expect(find.text('Maria Silva'), findsOneWidget);
    expect(find.byKey(const Key('family_profile_delete_button_new-id')), findsOneWidget);

    await tester.tap(find.byKey(const Key('family_profile_delete_button_new-id')));
    await tester.pumpAndSettle();

    // Confirmação irreversível: cancelar não apaga nada.
    expect(find.byKey(const Key('family_profile_unlink_confirm_dialog')), findsOneWidget);
    expect(find.textContaining('irreversível'), findsOneWidget);
    await tester.tap(find.byKey(const Key('family_profile_unlink_cancel_button')));
    await tester.pumpAndSettle();
    expect(find.text('Maria Silva'), findsOneWidget);
    expect(repo.items, hasLength(1));

    await tester.tap(find.byKey(const Key('family_profile_delete_button_new-id')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('family_profile_unlink_confirm_button')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('family_profiles_empty_state')), findsOneWidget);
    expect(repo.items, isEmpty);
  });

  testWidgets('exibe banner Premium quando usuário é FREE (403)', (tester) async {
    final repo = MockFamilyRepo()..throwPremium = true;
    final provider = FamilyProfileProvider(repository: repo);

    await tester.pumpWidget(wrapWithProvider(provider));
    await tester.pumpAndSettle();

    expect(find.text('Recurso Exclusivo Premium'), findsOneWidget);
    expect(find.text('Pausado no Free — Upgrade Pro'), findsOneWidget);
    expect(find.byKey(const Key('family_profile_add_button')), findsNothing);
  });

  testWidgets('exige consentimento LGPD Art. 14 ao vincular dependente menor', (tester) async {
    final repo = MockFamilyRepo();
    final provider = FamilyProfileProvider(repository: repo);

    await tester.pumpWidget(wrapWithProvider(provider));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('family_profile_add_button')));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('family_profile_name_input')), 'Lucas Silva');
    await tester.enterText(find.byKey(const Key('family_profile_cpf_input')), '52998224725');
    await tester.tap(find.byKey(const Key('family_profile_is_minor_checkbox')));
    await tester.pumpAndSettle();

    // Tenta salvar sem marcar o consentimento LGPD Art. 14
    await tester.tap(find.byKey(const Key('family_profile_save_button')));
    await tester.pumpAndSettle();

    expect(
      find.text('Consentimento de representação legal é obrigatório para menores (LGPD Art. 14).'),
      findsOneWidget,
    );
    expect(repo.items, isEmpty);

    // Marca o consentimento e salva com sucesso
    await tester.tap(find.byKey(const Key('family_profile_lgpd_consent_checkbox')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('family_profile_save_button')));
    await tester.pumpAndSettle();

    expect(repo.items, hasLength(1));
    expect(repo.items.first.isMinor, isTrue);
    expect(repo.items.first.legalGuardianConsent, isTrue);
    expect(find.textContaining('Menor (LGPD Art. 14)'), findsOneWidget);
  });
}

