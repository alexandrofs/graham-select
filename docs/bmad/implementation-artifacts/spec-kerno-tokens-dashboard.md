---
title: 'Migrar Dashboard e relógio de metas para tokens Kerno'
type: 'refactor'
created: '2026-12-02'
status: 'done'
route: 'oneshot'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problema:** O Dashboard usa hex fixos (e a Lente Analítica, `AppTheme.primaryColor` legado) (`0xFF10B981`, `0xFFF59E0B`, `Colors.redAccent/amber/white`). O `MotivationalClockCard` usa `kNavyBlue` (texto escuro) sobre card escuro: no modo escuro o título "Tempo Restante para Independência" fica ilegível e no claro o relógio fica com fundo escuro fixo.

**Abordagem:** Fatia 1 da migração (decisão A: fatiar por área). Trocar cores de `dashboard_page.dart`, `analytical_lens_tabs.dart` e `motivational_clock_card.dart` por `KernoThemeData.of(context)`, sem mudar layout, textos, chaves ou lógica. Demais telas ficam para fatias seguintes.

</frozen-after-approval>

## Implementation Notes

Mapeamento: verde → `tokens.emerald`/`emeraldSurface`/`emeraldBorder`; âmbar → `amber*`; erro → `crimson*`; primário → `brandPrimary`; texto → `textPrimary`; card escuro fixo → `surfaceSubtle`. Não remover `AppTheme.*` legadas (usadas por outras telas).

Mudança visual intencional: no tema claro, verde/âmbar passam a `0xFF065F46`/`0xFF92400E` (tokens WCAG AA) em vez de `0xFF10B981`/`0xFFF59E0B`; no escuro, `0xFF6EE7B7`/`0xFFFBBF24`. Sem story ID: commit `chore`.

**File List:** `frontend/lib/src/features/dashboard/presentation/pages/dashboard_page.dart`, `frontend/lib/src/features/tags/presentation/widgets/analytical_lens_tabs.dart`, `frontend/lib/src/features/goals/presentation/widgets/motivational_clock_card.dart`, `frontend/test/features/goals/presentation/widgets/motivational_clock_card_theme_test.dart`.

**Verificação:** `flutter analyze` sem issues; `flutter test` 554 passaram + 2 novos.

**Próximas fatias:** Proventos/Evolução, Impostos, Tags (`tag_management_page`, `asset_tag_selector_sheet`, `tag_provider`), Admin e demais (≈ 45 arquivos).

## Review Triage Log

- Testes só cobrem estado vazio do relógio — medium; deferido (cobertura de card populado e dashboard exige providers pesados).
- Sem testes de tokens em dashboard/lens — medium; deferido junto ao anterior.
- Mudança de cor não é só refatoração — real; registrado nas notas, intencional.
- Alphas de `textPrimary` para bordas/trilhas — low; preserva o visual anterior, fora de escopo.
- Spec incompleta (status, File List, fatias) — corrigido.
- Ordem de imports / nome `t` vs `tokens` — low; rejeitado.
- Testes existentes com cores antigas — false; suíte completa passou.
- Cards sem valueColor / filhos do dashboard — fora da fatia; coberto pelas próximas fatias.
