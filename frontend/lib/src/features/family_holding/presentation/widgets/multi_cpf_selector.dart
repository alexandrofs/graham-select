import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../../core/theme/kerno_tokens.dart';
import '../../../portfolio/presentation/providers/portfolio_provider.dart';
import '../../../profile/data/models/user_profile_model.dart';
import '../providers/family_profile_provider.dart';

/// Seletor global Multi-CPF exibido no `_TopBar` para contas Pro/Founder,
/// ou badge `"Pausado no Free — Upgrade Pro"` para contas Free.
class MultiCpfSelector extends StatelessWidget {
  final UserProfile? profile;

  const MultiCpfSelector({super.key, required this.profile});

  @override
  Widget build(BuildContext context) {
    if (profile == null) {
      return const SizedBox.shrink();
    }

    final tokens = KernoThemeData.of(context);
    if (profile!.effectivePlan == 'FREE') {
      return InkWell(
        key: const Key('multi_cpf_free_upgrade_badge'),
        borderRadius: BorderRadius.circular(KernoRadius.full),
        onTap: () => context.go('/profile'),
        child: Container(
          padding: const EdgeInsets.symmetric(
            horizontal: KernoSpacing.s3,
            vertical: KernoSpacing.s1,
          ),
          decoration: BoxDecoration(
            color: tokens.amberSurface,
            borderRadius: BorderRadius.circular(KernoRadius.full),
            border: Border.all(color: tokens.amber.withValues(alpha: 0.5)),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(Icons.lock_outline, size: 14, color: tokens.amber),
              const SizedBox(width: KernoSpacing.s1),
              Flexible(
                child: Text(
                  'Pausado no Free — Upgrade Pro',
                  softWrap: true,
                  style: KernoTypography.caption(color: tokens.amber).copyWith(
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
            ],
          ),
        ),
      );
    }

    final familyProvider = Provider.of<FamilyProfileProvider?>(context);
    if (familyProvider == null || familyProvider.profiles.isEmpty) {
      return const SizedBox.shrink();
    }

    final selectedProfile = familyProvider.selectedProfile;
    final label = selectedProfile?.name ?? 'Todos os CPFs';

    return Semantics(
      button: true,
      label: 'Filtro Multi-CPF: $label',
      child: PopupMenuButton<String?>(
        key: const Key('multi_cpf_selector'),
        tooltip: 'Selecionar CPF da Holding Familiar',
        initialValue: familyProvider.selectedProfileId,
        onSelected: (String? value) {
          familyProvider.selectProfile(value);
          final portfolioProvider =
              Provider.of<PortfolioProvider?>(context, listen: false);
          portfolioProvider?.setActiveProfileId(value);
        },
        itemBuilder: (BuildContext context) => <PopupMenuEntry<String?>>[
          PopupMenuItem<String?>(
            value: null,
            child: Row(
              children: [
                Icon(
                  Icons.groups_outlined,
                  size: 18,
                  color: familyProvider.selectedProfileId == null
                      ? tokens.brandPrimary
                      : tokens.textSecondary,
                ),
                const SizedBox(width: KernoSpacing.s2),
                const Text('Todos os CPFs'),
              ],
            ),
          ),
          const PopupMenuDivider(),
          ...familyProvider.profiles.map(
            (p) => PopupMenuItem<String?>(
              value: p.id,
              child: Row(
                children: [
                  Icon(
                    Icons.person_outline,
                    size: 18,
                    color: familyProvider.selectedProfileId == p.id
                        ? tokens.brandPrimary
                        : tokens.textSecondary,
                  ),
                  const SizedBox(width: KernoSpacing.s2),
                  Flexible(
                    child: Text(
                      '${p.name} (${p.cpfMasked})',
                      overflow: TextOverflow.ellipsis,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
        child: Container(
          constraints: const BoxConstraints(minHeight: 36),
          padding: const EdgeInsets.symmetric(
            horizontal: KernoSpacing.s3,
            vertical: KernoSpacing.s1,
          ),
          decoration: BoxDecoration(
            color: tokens.surfaceSubtle,
            borderRadius: BorderRadius.circular(KernoRadius.full),
            border: Border.all(
              color: selectedProfile != null
                  ? tokens.brandPrimary
                  : tokens.borderSubtle,
            ),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                Icons.family_restroom,
                size: 16,
                color: selectedProfile != null
                    ? tokens.brandPrimary
                    : tokens.textSecondary,
              ),
              const SizedBox(width: KernoSpacing.s1),
              Flexible(
                child: Text(
                  label,
                  softWrap: true,
                  style: KernoTypography.bodySm(color: tokens.textPrimary)
                      .copyWith(fontWeight: FontWeight.w600),
                ),
              ),
              const SizedBox(width: KernoSpacing.s1),
              Icon(
                Icons.keyboard_arrow_down,
                size: 16,
                color: tokens.textSecondary,
              ),
            ],
          ),
        ),
      ),
    );
  }
}
