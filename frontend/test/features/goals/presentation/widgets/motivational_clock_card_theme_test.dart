import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:frontend/src/core/theme/app_theme.dart';
import 'package:frontend/src/core/theme/kerno_tokens.dart';
import 'package:frontend/src/features/goals/presentation/widgets/motivational_clock_card.dart';
import 'package:google_fonts/google_fonts.dart';

void main() {
  setUpAll(() {
    GoogleFonts.config.allowRuntimeFetching = false;
    MotivationalClockCard.isTesting = true;
  });

  Future<void> pump(WidgetTester tester, ThemeData theme) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: theme,
        home: const Scaffold(
          body: MotivationalClockCard(goal: null, projection: null),
        ),
      ),
    );
  }

  for (final entry in <String, ThemeData Function()>{
    'claro': () => AppTheme.lightTheme,
    'escuro': () => AppTheme.darkTheme,
  }.entries) {
    testWidgets('estado vazio usa tokens Kerno no tema ${entry.key}',
        (tester) async {
      await pump(tester, entry.value());
      final tokens = KernoThemeData.of(
        tester.element(find.byType(MotivationalClockCard)),
      );
      final title = tester.widget<Text>(
        find.text('Tempo Restante para Independência'),
      );
      expect(title.style?.color, tokens.textPrimary);
      final icon = tester.widget<Icon>(find.byIcon(Icons.timer_outlined));
      expect(icon.color, tokens.amber);
    });
  }
}
