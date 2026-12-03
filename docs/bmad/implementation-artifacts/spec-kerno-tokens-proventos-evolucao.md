---
title: 'Migrar Proventos e Evolução para tokens Kerno'
type: 'refactor'
created: '2026-12-02'
status: 'done'
route: 'oneshot'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problema:** Proventos e Evolução usam `AppTheme.*` legado e `Colors.white*`/`redAccent`/`amber`/`cyan`/`purpleAccent` fixos, assumindo fundo escuro; no tema claro ficam ilegíveis.

**Abordagem:** Fatia 2 (decisão A). Trocar por `KernoThemeData` sem mudar layout, textos ou lógica.

</frozen-after-approval>

## Implementation Notes

Mapeamento: `white`→`textPrimary` (`textOnPrimary` sobre `brandPrimary`), `white70`→`textSecondary`, `white60/54/38`→`textMuted`, `white` com alpha em borda→`borderSubtle`, em fundo→`surfaceSubtle`, `surfaceColor`→`surfaceElevated`, `accentColor`→`emerald`, `redAccent`→`crimson`. Tipos de provento: JCP `amber`, Rendimento `brandPrimary`, Bonificação/Desdobramento `textSecondary` (sem token roxo). Sem testes novos nem revisão por subagente (refatoração mecânica; suíte completa cobre as páginas).

**File List:** `frontend/lib/src/features/dividends/presentation/pages/dividends_page.dart`, `.../widgets/dividend_schedule_card.dart`, `.../widgets/dividend_summary_header.dart`, `.../widgets/relevant_fact_card.dart`, `frontend/lib/src/features/portfolio/presentation/pages/evolution_page.dart`.

**Verificação:** `flutter analyze` sem issues; `flutter test` 554 passaram.

**Próximas fatias:** Impostos, Tags, Admin e demais.
