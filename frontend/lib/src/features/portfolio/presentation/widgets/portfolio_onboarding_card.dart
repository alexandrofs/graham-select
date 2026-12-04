import 'package:flutter/material.dart';
import '../../../../core/theme/kerno_tokens.dart';
import 'b3_ingestion_crud_sheet.dart';

/// Card de boas-vindas "Zero-Blank-Screen" exibido na Aba Carteira quando o
/// usuário ainda não possui posições (EXPERIENCE.md → State Patterns).
///
/// Oferece dois CTAs lado a lado que abrem o `B3IngestionCrudSheet`:
/// importação de planilha B3 (aba 0) e cadastro manual (aba 1).
class PortfolioOnboardingCard extends StatelessWidget {
  const PortfolioOnboardingCard({super.key});

  @override
  Widget build(BuildContext context) {
    final tokens = KernoThemeData.of(context);

    return Container(
      key: const Key('portfolio_onboarding_card'),
      width: double.infinity,
      padding: const EdgeInsets.all(KernoSpacing.cardPaddingDesktop),
      decoration: BoxDecoration(
        color: tokens.surfaceElevated,
        borderRadius: BorderRadius.circular(KernoRadius.xl),
        border: Border.all(color: tokens.borderSubtle),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Text(
            'Comece pelo seu patrimônio',
            style: KernoTypography.heading3(color: tokens.textPrimary),
          ),
          const SizedBox(height: KernoSpacing.s2),
          Text(
            'Importe sua planilha da B3 ou cadastre um ativo manualmente '
            'para ver seu patrimônio consolidado.',
            style: KernoTypography.bodyBase(color: tokens.textSecondary),
          ),
          const SizedBox(height: KernoSpacing.s4),
          Wrap(
            spacing: KernoSpacing.s3,
            runSpacing: KernoSpacing.s3,
            children: <Widget>[
              FilledButton.icon(
                key: const Key('onboarding_import_b3_button'),
                style: FilledButton.styleFrom(
                  minimumSize: const Size(48, KernoSpacing.touchTargetMin),
                ),
                onPressed: () => B3IngestionCrudSheet.show(context),
                icon: const Icon(Icons.upload_file_rounded),
                label: const Text('Importar Planilha da B3'),
              ),
              OutlinedButton.icon(
                key: const Key('onboarding_manual_asset_button'),
                style: OutlinedButton.styleFrom(
                  minimumSize: const Size(48, KernoSpacing.touchTargetMin),
                ),
                onPressed: () =>
                    B3IngestionCrudSheet.show(context, initialTabIndex: 1),
                icon: const Icon(Icons.edit_note_rounded),
                label: const Text('Cadastrar Ativo Manualmente'),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
