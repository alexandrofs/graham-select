---
title: 'Migrar Tags para tokens Kerno'
type: 'refactor'
created: '2026-12-03'
status: 'done'
route: 'oneshot'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problema:** A área de Tags usa `AppTheme.*` legado e cores fixas, ilegíveis no tema claro.

**Abordagem:** Fatia 4 (decisão A). Trocar por `KernoThemeData`/`KernoColors` sem mudar layout, textos ou lógica.

</frozen-after-approval>

## Implementation Notes

Fallback de `TagProvider.parseColor` passa a `KernoColors.brandPrimary` (teste atualizado). `analytical_lens_tabs.dart` fica fora: já migrado no PR #186. Sem revisão por subagente (troca mecânica).

**File List:** `frontend/lib/src/features/tags/presentation/pages/tag_management_page.dart`, `.../widgets/asset_tag_selector_sheet.dart`, `.../providers/tag_provider.dart`, `frontend/test/features/tags/tag_provider_test.dart`.

**Verificação:** `flutter analyze` sem issues; `flutter test` 554 passaram.
