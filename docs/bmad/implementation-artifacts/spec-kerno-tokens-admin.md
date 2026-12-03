---
title: 'Migrar Admin para tokens Kerno'
type: 'refactor'
created: '2026-12-03'
status: 'done'
route: 'oneshot'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problema:** As telas Admin (dashboard, DLQ, tickers, gráficos, formulário) usam `AppTheme.*` legado e cores fixas, ilegíveis no tema claro.

**Abordagem:** Fatia 5 (decisão A). Trocar por `KernoThemeData` (alias local `kt`, pois `t` é variável nessas telas) sem mudar layout, textos ou lógica.

</frozen-after-approval>

## Implementation Notes

Helpers sem `BuildContext` (`_buildBox`, `_buildPlaceholderBox`) recebem `kt` por parâmetro. **Fora do escopo (cores categóricas de status/gráfico sem token equivalente):** teal `0xFF0D9488`, azul `0xFF3B82F6`, ciano `0xFF06B6D4`, cinza `0xFF94A3B8`/`Colors.grey`, rosa `0xFFFCA5A5` em `admin_dashboard_page`, `admin_dlq_page`, `admin_tickers_page`, `admin_metric_charts`. Sem revisão por subagente (troca mecânica).

**File List:** `frontend/lib/src/features/admin/presentation/pages/admin_dashboard_page.dart`, `.../pages/admin_dlq_page.dart`, `.../pages/admin_tickers_page.dart`, `.../widgets/admin_metric_charts.dart`, `.../widgets/admin_ticker_form_dialog.dart`.

**Verificação:** `flutter analyze` sem issues; `flutter test` 554 passaram.
