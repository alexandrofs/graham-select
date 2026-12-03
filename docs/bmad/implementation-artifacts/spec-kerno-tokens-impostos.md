---
title: 'Migrar Impostos para tokens Kerno'
type: 'refactor'
created: '2026-12-02'
status: 'done'
route: 'oneshot'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problema:** A área de Impostos usa `AppTheme.*` legado e `Colors.white*`/`red*`/`amber*`/`orange*`/`blueGrey` fixos, ilegíveis no tema claro.

**Abordagem:** Fatia 3 (decisão A). Trocar por `KernoThemeData` sem mudar layout, textos ou lógica.

</frozen-after-approval>

## Implementation Notes

Mapeamento como nas fatias 1–2; preenchimentos translúcidos viram `*Surface`/`*Border`; laranja→`amber`; azul→`brandPrimary`/`brandAccentSoft`; snackbars de exportação usam `*Surface` com texto `emerald`/`crimson`. Sem testes novos nem revisão por subagente (troca mecânica).

**File List:** `frontend/lib/src/features/tax/presentation/pages/tax_declaration_page.dart`, `.../widgets/monthly_summary_card.dart`, `.../widgets/monthly_tax_card.dart`, `.../widgets/tax_item_card.dart`, `.../widgets/tax_summary_card.dart`.

**Verificação:** `flutter analyze` sem issues; `flutter test` 554 passaram.

**Próximas fatias:** Tags, Admin e demais.
