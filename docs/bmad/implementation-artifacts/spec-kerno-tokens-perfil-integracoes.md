---
title: 'Migrar Perfil, Open Finance, Notificações, Família e Founders para tokens Kerno'
type: 'refactor'
created: '2026-12-03'
status: 'done'
route: 'oneshot'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problema:** Perfil, Open Finance, Notificações, Perfis familiares e selo Founder usam `AppTheme.*` legado e cores fixas.

**Abordagem:** Fatia 7 (decisão A). Trocar por `KernoThemeData` (alias `kt`) sem mudar layout, textos ou lógica.

</frozen-after-approval>

## Implementation Notes

Selo Founder usa `founderGoldBorder` (não `amber`) para preservar o dourado do design. **Fora desta fatia:** `tier_comparison_card.dart` (edição manual necessária). Sem revisão por subagente (troca mecânica).

**File List:** `frontend/lib/src/features/profile/presentation/pages/investor_profile_page.dart`, `.../profile_page.dart`, `.../profile/presentation/widgets/tier_badge.dart`, `.../open_finance/presentation/widgets/open_finance_connection_card.dart`, `.../open_finance_institution_dialog.dart`, `.../open_finance_tab.dart`, `.../notifications/presentation/pages/web_push_notifications_page.dart`, `.../whatsapp_notifications_page.dart`, `.../family_holding/presentation/pages/family_profiles_page.dart`, `.../founders/presentation/widgets/commercial_plan_badge.dart`.

**Verificação:** `flutter analyze` sem issues; `flutter test` 554 passaram.
