import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/theme/app_theme.dart';
import 'package:frontend/src/core/theme/kerno_accessibility.dart';
import 'package:frontend/src/features/cerrado_diagram/domain/entities/cerrado_asset_grade.dart';
import 'package:frontend/src/features/cerrado_diagram/domain/entities/cerrado_macro_class.dart';
import 'package:frontend/src/features/cerrado_diagram/domain/entities/cerrado_preferences.dart';
import 'package:frontend/src/features/cerrado_diagram/domain/entities/cerrado_template.dart';
import 'package:frontend/src/features/cerrado_diagram/domain/repositories/cerrado_diagram_repository.dart';
import 'package:frontend/src/features/cerrado_diagram/presentation/pages/cerrado_diagram_page.dart';
import 'package:frontend/src/features/cerrado_diagram/presentation/providers/cerrado_diagram_provider.dart';
import 'package:frontend/src/features/cerrado_diagram/presentation/widgets/cerrado_quality_card.dart';
import 'package:frontend/src/features/cerrado_diagram/presentation/widgets/cerrado_self_assessment_dialog.dart';
import 'package:frontend/src/features/profile/data/models/user_profile_model.dart';
import 'package:frontend/src/features/profile/data/repositories/profile_repository.dart';
import 'package:frontend/src/features/profile/presentation/providers/profile_provider.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

class _StubCerradoRepo implements CerradoDiagramRepository {
  int getGradesCalls = 0;
  int saveGradesCalls = 0;
  CerradoGradesSnapshot gradesSnapshot = const CerradoGradesSnapshot(
    hasPreferences: true,
    defaultNeutralGrade: 6,
    items: <CerradoAssetGradeItem>[
      CerradoAssetGradeItem(
        ticker: 'WEGE3',
        macroClass: 'ACOES_BR',
        subClass: 'EQUITY_GROWTH',
        qualityGrade: 6,
        riskCeilingPct: 6.0,
        ceilingExempt: false,
        ceilingApplied: false,
        quarantined: false,
        quarantineCorporateEvent: false,
        grossTargetPct: 10.0,
        effectiveTargetPct: 10.0,
      ),
      CerradoAssetGradeItem(
        ticker: 'BOVA11F',
        macroClass: 'ACOES_BR',
        subClass: 'EQUITY_DEFENSIVE',
        qualityGrade: 6,
        riskCeilingPct: null,
        ceilingExempt: true,
        ceilingApplied: false,
        quarantined: false,
        quarantineCorporateEvent: false,
        grossTargetPct: 10.0,
        effectiveTargetPct: 10.0,
      ),
    ],
  );
  bool throwUpgradeOnSave = false;

  @override
  Future<CerradoTemplatesCatalog> getTemplates() async {
    return const CerradoTemplatesCatalog(
      defaultNeutralGrade: 6,
      cvmDisclaimer: 'Aviso CVM.',
      templates: <CerradoTemplate>[
        CerradoTemplate(
          code: 'EQUILIBRADO_CERRADO',
          name: 'Modelo Equilibrado Cerrado',
          description: 'Balanceado',
          targetAcoesBrBps: 3000,
          targetFiisBps: 2500,
          targetRendaFixaBps: 2400,
          targetInternacionalBps: 2000,
          targetCriptoBps: 100,
        ),
      ],
    );
  }

  @override
  Future<CerradoPreferences?> getPreferences() async => const CerradoPreferences(
    id: 1,
    userId: 1,
    targetAcoesBrBps: 3000,
    targetFiisBps: 2500,
    targetRendaFixaBps: 2400,
    targetInternacionalBps: 2000,
    targetCriptoBps: 100,
    grahamMultiplier: 1.30,
    grahamFilterEnabled: true,
  );

  @override
  Future<CerradoPreferences> savePreferences({
    required Map<CerradoMacroClass, int> targetsBps,
    double? grahamMultiplier,
    bool? grahamFilterEnabled,
  }) async {
    return CerradoPreferences(
      id: 1,
      userId: 1,
      targetAcoesBrBps: targetsBps[CerradoMacroClass.acoesBr] ?? 0,
      targetFiisBps: targetsBps[CerradoMacroClass.fiis] ?? 0,
      targetRendaFixaBps: targetsBps[CerradoMacroClass.rendaFixa] ?? 0,
      targetInternacionalBps: targetsBps[CerradoMacroClass.internacional] ?? 0,
      targetCriptoBps: targetsBps[CerradoMacroClass.cripto] ?? 0,
      grahamMultiplier: grahamMultiplier ?? 1.30,
      grahamFilterEnabled: grahamFilterEnabled ?? true,
    );
  }

  @override
  Future<CerradoGradesSnapshot> getGrades() async {
    getGradesCalls++;
    return gradesSnapshot;
  }

  @override
  Future<CerradoGradesSnapshot> saveGrades(List<CerradoAssetGradeItem> items) async {
    saveGradesCalls++;
    if (throwUpgradeOnSave) {
      throw const CerradoUpgradeRequiredException();
    }
    gradesSnapshot = CerradoGradesSnapshot(
      hasPreferences: gradesSnapshot.hasPreferences,
      defaultNeutralGrade: gradesSnapshot.defaultNeutralGrade,
      items: items,
    );
    return gradesSnapshot;
  }
}

class _FakeProfileRepository extends Fake implements ProfileRepository {
  _FakeProfileRepository(this._profile);
  final UserProfile _profile;

  @override
  Future<UserProfile> getProfile() async => _profile;
}

void main() {
  test('UserProfile.effectivePlan e isFreePlan resolvem FREE corretamente pós-trial', () {
    final postTrialFree = UserProfile(
      id: 1,
      email: 'a@b.com',
      fullName: 'User',
      tier: 'FREE',
      commercialPlan: 'PRO_TRIAL',
    );
    expect(postTrialFree.effectivePlan, 'FREE');
    expect(postTrialFree.isFreePlan, isTrue);

    final trialPro = UserProfile(
      id: 2,
      email: 'a@b.com',
      fullName: 'User',
      tier: 'TRIAL',
      commercialPlan: 'PRO_TRIAL',
    );
    expect(trialPro.effectivePlan, 'PRO_TRIAL');
    expect(trialPro.isFreePlan, isFalse);

    final founder = UserProfile(
      id: 3,
      email: 'a@b.com',
      fullName: 'User',
      tier: 'PREMIUM',
    );
    expect(founder.effectivePlan, 'FOUNDER_LIFETIME');
    expect(founder.isFreePlan, isFalse);
  });

  test('CerradoDiagramProvider atualiza nota local, recarrega notas após savePreferences, trata 403 e limpa no reset', () async {
    final repo = _StubCerradoRepo();
    final provider = CerradoDiagramProvider(repository: repo);

    await provider.load();
    expect(repo.getGradesCalls, 1);
    expect(provider.gradeItems, hasLength(2));

    provider.updateAssetGrade('WEGE3', 3);
    expect(provider.gradeItems.first.qualityGrade, 3);
    expect(provider.gradeItems.first.quarantined, isTrue);
    expect(provider.gradeItems.first.riskCeilingPct, 0.0);

    provider.updateAssetGrade('WEGE3', 9);
    expect(provider.gradeItems.first.quarantined, isFalse);
    expect(provider.gradeItems.first.riskCeilingPct, 10.0);
    expect(provider.dirtyGradeTickers, contains('WEGE3'));

    // savePreferences com rascunho não salvo não deve sobrescrever edições locais
    await provider.savePreferences();
    expect(repo.getGradesCalls, 1);
    expect(provider.gradeItems.first.qualityGrade, 9);

    // saveGrades 200 sucesso persiste e limpa dirtyGradeTickers
    final saveSuccess = await provider.saveGrades();
    expect(saveSuccess, isTrue);
    expect(repo.saveGradesCalls, 1);
    expect(provider.dirtyGradeTickers, isEmpty);
    expect(provider.gradesSaveSuccessMessage, isNotNull);

    // savePreferences sem rascunho pendente recarrega notas
    await provider.savePreferences();
    expect(repo.getGradesCalls, 2);

    repo.throwUpgradeOnSave = true;
    final savedOk = await provider.saveGrades();
    expect(savedOk, isFalse);
    expect(provider.gradesReadOnlyUpgradeRequired, isTrue);

    provider.reset();
    expect(provider.gradeItems, isEmpty);
    expect(provider.gradesSnapshot, isNull);
    expect(provider.gradesReadOnlyUpgradeRequired, isFalse);
  });

  testWidgets('CerradoSelfAssessmentDialog inicia neutro em 5, faz clamp [1, 10] e aplica nota', (tester) async {
    int? appliedGrade;

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.lightTheme,
        home: Builder(
          builder: (context) => Scaffold(
            body: Center(
              child: FilledButton(
                onPressed: () async {
                  appliedGrade = await CerradoSelfAssessmentDialog.show(
                    context,
                    ticker: 'WEGE3',
                  );
                },
                child: const Text('Abrir'),
              ),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('Abrir'));
    await tester.pumpAndSettle();

    expect(find.text('Assistente de Autoavaliação'), findsOneWidget);
    expect(find.text('5 / 10'), findsOneWidget);

    for (final id in const [
      'governance',
      'consistent_profit',
      'controlled_debt',
      'competitive_advantage',
      'dividend_history',
    ]) {
      await tester.ensureVisible(find.byKey(Key('criterion_${id}_0')));
      await tester.tap(find.byKey(Key('criterion_${id}_0')));
      await tester.pump();
    }

    expect(find.text('1 / 10'), findsOneWidget);

    await tester.tap(find.text('Aplicar Nota'));
    await tester.pumpAndSettle();

    expect(appliedGrade, 1);
  });

  testWidgets('CerradoQualityCard exibe slider >= 48x48dp, badge de quarentena âmbar e sem ellipsis em 2.0x Light/Dark', (tester) async {
    int updatedGrade = 3;
    for (final theme in <ThemeData>[AppTheme.lightTheme, AppTheme.darkTheme]) {
      await tester.pumpWidget(
        MaterialApp(
          theme: theme,
          home: MediaQuery(
            data: const MediaQueryData(
              size: Size(400, 900),
              textScaler: TextScaler.linear(2.0),
            ),
            child: Scaffold(
              body: SingleChildScrollView(
                child: CerradoQualityCard(
                  items: const <CerradoAssetGradeItem>[
                    CerradoAssetGradeItem(
                      ticker: 'WEGE3',
                      macroClass: 'ACOES_BR',
                      subClass: 'EQUITY_GROWTH',
                      qualityGrade: 3,
                      riskCeilingPct: 0.0,
                      ceilingExempt: false,
                      ceilingApplied: false,
                      quarantined: true,
                      quarantineCorporateEvent: false,
                      grossTargetPct: 0.0,
                      effectiveTargetPct: 0.0,
                    ),
                  ],
                  hasPreferences: true,
                  isReadOnly: false,
                  isSaving: false,
                  canSave: true,
                  onGradeChanged: (_, g) => updatedGrade = g,
                  onSaveGrades: () {},
                  onOpenUpgrade: () {},
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      final sliderSize = tester.getSize(find.byKey(const Key('grade_slider_WEGE3')));
      expect(sliderSize.height, greaterThanOrEqualTo(48.0));
      expect(sliderSize.width, greaterThanOrEqualTo(48.0));
      expect(
        find.text('Em Quarentena de Aporte — Novos Aportes = 0%'),
        findsOneWidget,
      );
      expect(find.byType(TriadStatusBadge), findsOneWidget);
      expect(updatedGrade, 3);
    }
  });

  testWidgets('CerradoDiagramPage em modo FREE exibe cadeado, CTA para /profile e não dispara PUT', (tester) async {
    final repo = _StubCerradoRepo();
    final provider = CerradoDiagramProvider(repository: repo);
    final profileProvider = ProfileProvider(
      _FakeProfileRepository(
        UserProfile(
          id: 1,
          email: 'free@kerno.test',
          fullName: 'Free User',
          tier: 'FREE',
          commercialPlan: 'PRO_TRIAL',
        ),
      ),
    );
    await profileProvider.fetchProfile();

    final router = GoRouter(
      initialLocation: '/allocation-strategy',
      routes: <RouteBase>[
        GoRoute(
          path: '/allocation-strategy',
          builder: (context, state) => const CerradoDiagramPage(),
        ),
        GoRoute(
          path: '/profile',
          builder: (context, state) =>
              const Scaffold(body: Text('Perfil Screen')),
        ),
      ],
    );

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider<CerradoDiagramProvider>.value(value: provider),
          ChangeNotifierProvider<ProfileProvider>.value(value: profileProvider),
        ],
        child: MaterialApp.router(
          theme: AppTheme.lightTheme,
          routerConfig: router,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('cerrado_grades_readonly_banner')), findsOneWidget);
    expect(find.byKey(const Key('save_grades_button')), findsNothing);
    expect(repo.saveGradesCalls, 0);

    await tester.ensureVisible(find.byKey(const Key('cerrado_grades_upgrade_cta')));
    await tester.tap(find.byKey(const Key('cerrado_grades_upgrade_cta')));
    await tester.pumpAndSettle();

    expect(find.text('Perfil Screen'), findsOneWidget);
  });

  testWidgets('CerradoDiagramPage em modo PRO/TRIAL permite Assistente, slider e salvar notas (200)', (tester) async {
    final repo = _StubCerradoRepo();
    final provider = CerradoDiagramProvider(repository: repo);
    final profileProvider = ProfileProvider(
      _FakeProfileRepository(
        UserProfile(
          id: 2,
          email: 'pro@kerno.test',
          fullName: 'Pro User',
          tier: 'TRIAL',
          commercialPlan: 'PRO_TRIAL',
        ),
      ),
    );
    await profileProvider.fetchProfile();

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider<CerradoDiagramProvider>.value(value: provider),
          ChangeNotifierProvider<ProfileProvider>.value(value: profileProvider),
        ],
        child: MaterialApp(
          theme: AppTheme.lightTheme,
          home: const CerradoDiagramPage(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // Abre Assistente de Autoavaliação para WEGE3 e aplica nota 1 (quarentena)
    await tester.ensureVisible(find.byKey(const Key('assistant_button_WEGE3')));
    await tester.tap(find.byKey(const Key('assistant_button_WEGE3')));
    await tester.pumpAndSettle();

    for (final id in const [
      'governance',
      'consistent_profit',
      'controlled_debt',
      'competitive_advantage',
      'dividend_history',
    ]) {
      await tester.ensureVisible(find.byKey(Key('criterion_${id}_0')));
      await tester.tap(find.byKey(Key('criterion_${id}_0')));
      await tester.pump();
    }
    await tester.tap(find.text('Aplicar Nota'));
    await tester.pumpAndSettle();

    expect(find.text('Meta efetiva: Recalcular ao salvar'), findsOneWidget);
    expect(
      find.text('Em Quarentena de Aporte — Novos Aportes = 0%'),
      findsOneWidget,
    );

    // Interage com o Slider (arrasta para direita) e salva notas
    final sliderFinder = find.byKey(const Key('grade_slider_WEGE3'));
    await tester.ensureVisible(sliderFinder);
    await tester.drag(sliderFinder, const Offset(120, 0));
    await tester.pumpAndSettle();

    await tester.ensureVisible(find.byKey(const Key('save_grades_button')));
    await tester.tap(find.byKey(const Key('save_grades_button')));
    await tester.pumpAndSettle();

    expect(repo.saveGradesCalls, 1);
    expect(find.text('Notas de qualidade salvas com sucesso.'), findsOneWidget);
  });
}
