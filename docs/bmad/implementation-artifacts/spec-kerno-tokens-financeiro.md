---
title: 'Migrar Ranking, Upload, Ingestão e Portfólio (parcial) para tokens Kerno'
type: 'refactor'
created: '2026-12-03'
status: 'done'
route: 'oneshot'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problema:** Ranking, Upload, Histórico de ingestão e dois widgets de Portfólio usam `AppTheme.*` legado e cores fixas.

**Abordagem:** Fatia 6 (decisão A). Trocar por `KernoThemeData` (alias `kt`) nos arquivos em que a troca mecânica compila sem edição manual.

</frozen-after-approval>

## Implementation Notes

**Fora desta fatia (exigem edição manual: paletas `static const`, helpers sem `BuildContext`, widgets com `context` em default de parâmetro):** `goals_page`, `goal_health_checklist_card`, `goal_projection_chart`, `goal_summary_card`, `what_if_simulator_card`, `asset_allocation_donut_chart`, `financial_data_table`, `macro_class_distribution_card`, `reasoning_box`, `ingestion_history_table`, `allocation_strategy_page`.

**File List:** `frontend/lib/src/features/ingestion/presentation/pages/history_page.dart`, `.../portfolio/presentation/widgets/b3_ingestion_crud_sheet.dart`, `.../portfolio/presentation/widgets/manual_operation_entry.dart`, `.../ranking/presentation/pages/graham_recommendations_page.dart`, `.../ranking/presentation/pages/ranking_page.dart`, `.../upload/presentation/pages/upload_page.dart`.

**Verificação:** `flutter analyze` sem issues; `flutter test` 554 passaram.
