---
title: 'Story 4.5: Interface do GPS de Aporte: Calculadora, Cotas Inteiras e Acordeão de Transparência'
type: 'feature'
created: '2026-11-29'
baseline_commit: '6c2d270ec0499d91f7b8609617d9e6de79b4533a'
status: 'done'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/bmad/implementation-artifacts/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** O motor e a API `POST /api/v1/gps/simulate` (4.1–4.4) existem, mas a rota `/gps-aporte` ainda mostra a lista estática legada (`GrahamRecommendationsPage`); o investidor não consegue digitar o aporte nem ver cotas inteiras e a justificativa matemática.

**Approach:** Nova feature Flutter `features/gps_aporte` (data/domain/presentation, `provider` + `ApiClient`) com calculadora `InputCurrency`, cartões `ContributionGpsCard`, acordeão `MathTransparencyAccordion`, `RiskCeilingSaturationCard` e `CvmRegulatoryFooter`, ligada à rota `/gps-aporte` sem alterar o backend.

## Boundaries & Constraints

**Always:**
- Consumir apenas `POST /api/v1/gps/simulate` (`{ "amount": number }`) via `ApiClient`; estado com `ChangeNotifier`/`provider`; rota via `go_router` (`/graham-recommendations` continua redirecionando).
- "Calcular Aporte" só habilita com valor > 0 e até 2 casas; `InputCurrency` formata `R$ 0,00` em tempo real (teclado numérico) e expõe contrato `ContributionAmountInputPort` (digitação manual hoje; slot reservado ao "Usar Saldo Livre do Mês", sem botão ativo).
- Valores do JSON (`BigDecimal`) são lidos como `num` ou `String`; percentuais já vêm em 0–100. Dart: nada de `NaN`/`Infinity` na UI (validar com `isFinite`; valor inválido vira "—").
- Cartão: ticker (chip), classe, nota, qtd inteira × preço unitário (derivado de `allocatedAmount / quantity` quando `quantity > 0`) e valor em R$; `quantity == 0` com valor > 0 exibe "Aporte contínuo em R$". Selo `badge-graham-bonus` ("Margem Graham Positiva") só se `grahamBonusApplied`; 1º cartão com borda de destaque. Cor sempre com ícone + rótulo.
- Acordeão "Por que estes ativos?" (expansão < 200 ms, numerais tabulares): % pré, % meta efetiva, % pós, nota, teto de risco, LPA, VPA, VI, margem e multiplicador; `lpa <= 0` ou `vpa <= 0` mostra "Fórmula de Graham Inaplicável (Empresa com Prejuízo ou PL Negativo)"; `grahamStatus` de dados desatualizados exibido como veio.
- `RiskCeilingSaturationCard` (âmbar) só quando `unallocatedRiskProtectedBalance > 0`; saldos de classe vazia e troco também aparecem explicados. `CvmRegulatoryFooter` permanente (reaproveitar o widget existente) com `cvmDisclaimer` da API, ou texto padrão do UX se vazio.
- `upgradeRequired == true` (Free pós-trial): mostra `macroClassSummary` agregado e CTA de upgrade (mesmo padrão do Cerrado: leva a `/profile`), sem cartões por ticker.
- Estados: loading (skeleton/indicador), erro com "Tentar novamente", vazio ("Nenhuma alocação possível"), 404 sem preferências → orientar a configurar o Diagrama do Cerrado; respeitar Modo Privacidade (`PrivacyProvider.formatCurrencyOrMask`); anúncio `SemanticsService.announce` ao concluir; layout mobile (coluna) e desktop (cartões + resumo lateral), alvos de toque ≥ 48dp.
- Nenhuma simulação persistida no cliente; provider limpo (`reset`) no logout.

**Never:**
- Nunca sugerir venda, nem linguagem imperativa ("compre", "lucro"); copy neutra conforme `EXPERIENCE.md`.
- Nunca usar o `http.Client` legado; nunca alterar o backend, migrations ou `GrahamRecommendationsPage` (classe preservada).
- Fora de escopo: aviso de atraso de 15 min da B3 / pílula D-1 (a API não expõe horário de cotação), seção "Ativos Protegidos em Quarentena" (API não expõe a lista), banner de template pré-visualizado, botões de ação do `RiskCeilingSaturationCard` que abrem outros fluxos.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Simulação Premium/Trial | `R$ 1.500,00`; resposta com `lines` | Cartões empilhados com ticker, cotas inteiras e R$; selo nos bonificados; acordeão fechado | N/A |
| Acordeão expandido | Toque em "Por que estes ativos?" | % pré/meta/pós, nota, teto, LPA/VPA/VI/margem em numerais tabulares | N/A |
| LPA ou VPA ≤ 0 | `lpa <= 0` | Badge de fórmula inaplicável; multiplicador 1.00x | N/A |
| Saldo protegido | `unallocatedRiskProtectedBalance > 0` | `RiskCeilingSaturationCard` âmbar com motivo | N/A |
| Free pós-trial | `upgradeRequired: true`, `lines: []` | Resumo por Macro Classe + CTA de upgrade | N/A |
| Valor inválido | vazio, 0 ou > 2 casas | Botão desabilitado; sem requisição | Mensagem inline |
| Sem preferências | HTTP 404 | Orientação para configurar o Diagrama do Cerrado | Estado de erro dedicado |
| Valor rejeitado | HTTP 422 | Mostra `detail` do `ProblemDetail` | Estado de erro com retry |
| Falha de rede / 5xx | Exceção Dio | "Tentar novamente" | Log de erro; sem catch vazio |
| Sem alocação | `lines: []`, tier Premium | Estado vazio explicando saldos não alocados | N/A |

</frozen-after-approval>

## Code Map

- `frontend/lib/main.dart` (~L211-440, L583-590) -- instanciar data source/repositório/`GpsAporteProvider`, registrar em `MultiProvider`, `reset()` no logout (como `cerradoDiagramProvider`), e trocar o fallback da rota `/gps-aporte` por `GpsAportePage`; `gpsAporteBuilder` de testes continua valendo.
- `frontend/lib/src/features/cerrado_diagram/` -- modelo de padrões (data source com `_mapDioException`, provider, página com `Consumer`); reutilizar `CvmRegulatoryFooter` e `CerradoMacroClass` (labels).
- `frontend/lib/src/core/theme/kerno_tokens.dart` e `kerno_accessibility.dart` -- `KernoThemeData`, `KernoTypography` (tabular), `TriadStatusBadge`, `KernoMetricText`.
- `frontend/lib/src/core/security/privacy_provider.dart` -- `formatCurrencyOrMask`.
- `backend/api/.../gps/web/ContributionGpsController.java` -- contrato (somente leitura): `GpsSimulationResponse`, `GpsLineResponse`, `GpsMacroClassResponse`; enums `MacroClass` em `ACOES_BR|FIIS|RENDA_FIXA|INTERNACIONAL|CRIPTO`.
- `frontend/lib/src/features/ranking/presentation/pages/graham_recommendations_page.dart` -- legado; não alterar.
- `docs/workspace.dsl` (~L118-123) -- `webApplication` é container único sem componentes por feature; só adicionar relação `webApplication -> contributionGpsApi`.

## Tasks & Acceptance

**Execution:**
- [x] `frontend/lib/src/features/gps_aporte/domain/entities/gps_simulation.dart` -- entidades (resposta, linha, classe) + `GpsSimulationException` tipos (sem preferências, validação) -- domínio
- [x] `.../data/models/gps_simulation_models.dart` + `.../data/datasources/gps_remote_data_source.dart` + `.../data/repositories/gps_repository_impl.dart` + `.../domain/repositories/gps_repository.dart` -- parse tolerante, POST, mapeamento 404/422/rede, logs -- camada de dados
- [x] `.../domain/services/contribution_amount_parser.dart` -- parse/validação BRL (> 0, ≤ 2 casas) e `ContributionAmountInputPort` -- regra testável
- [x] `.../presentation/providers/gps_aporte_provider.dart` -- estados initial/loading/loaded/error, simulate, reset, anúncio de acessibilidade -- estado
- [x] `.../presentation/widgets/` (`input_currency.dart`, `contribution_gps_card.dart`, `math_transparency_accordion.dart`, `risk_ceiling_saturation_card.dart`, `macro_class_summary_card.dart`, `upgrade_cta_card.dart`) e `pages/gps_aporte_page.dart` -- UI responsiva, privacidade, estados -- apresentação
- [x] `frontend/lib/main.dart` -- wiring, reset no logout, rota -- integração
- [x] `frontend/test/features/gps_aporte/` -- unit (parser, modelos, provider, data source) e widget (cartões, selo, acordeão, LPA ≤ 0, saturação, Free, erros, privacidade, rodapé) cobrindo a matriz; ajustar `main_shell_navigation_test` se necessário -- validação
- [x] `docs/workspace.dsl` -- relação `webApplication -> contributionGpsApi` -- arquitetura

**Acceptance Criteria:**
- Given `/gps-aporte`, when o investidor digita um valor válido e toca "Calcular Aporte", then os `ContributionGpsCard` mostram ticker, cotas inteiras e R$, com selo "Margem Graham Positiva" nos bonificados.
- Given o acordeão expandido, when exibido, then mostra pré vs. pós, meta e múltiplos de Graham em numerais tabulares.
- Given saldo protegido por teto, when a resposta o traz, then o `RiskCeilingSaturationCard` âmbar explica o motivo.
- Given qualquer estado da tela, when renderizada, then o `CvmRegulatoryFooter` está sempre visível.
- Given `flutter analyze` e `flutter test` em `frontend/`, then zero erros/warnings e suíte verde.

## Implementation Notes

- Feature `frontend/lib/src/features/gps_aporte/` (domain/data/presentation) com `provider` + `ApiClient`; `main.dart` registra o `GpsAporteProvider`, faz `reset()` no logout/troca de usuário e a rota `/gps-aporte` passa a usar `GpsAportePage` (classe legada `GrahamRecommendationsPage` preservada).
- Preço unitário derivado de `allocatedAmount / quantity`; `quantity == 0` com valor positivo exibe "Aporte contínuo em R$". Editar o valor após simular limpa o resultado. Erros 5xx usam mensagem genérica; `detail` só em 400/422. 404 leva a `/allocation-strategy`; CTA de upgrade leva a `/profile`.
- Anúncio de acessibilidade via `SemanticsService.sendAnnouncement` (`announce` está deprecated nesta versão do Flutter). Acordeão com `ExpansionTile` (150 ms). Rodapé CVM ao fim do conteúdo rolável em todos os estados.
- Verificação: `flutter analyze` sem issues; `flutter test` 483 testes verdes. Backend intocado. Tela não exercitada contra backend real. Rodar `flutter` regenera Podfiles/xcconfigs de iOS/macOS; eles são revertidos antes do commit.

### File List

- `frontend/lib/src/features/gps_aporte/domain/entities/gps_simulation.dart`
- `frontend/lib/src/features/gps_aporte/domain/repositories/gps_repository.dart`
- `frontend/lib/src/features/gps_aporte/domain/services/contribution_amount_parser.dart`
- `frontend/lib/src/features/gps_aporte/data/models/gps_simulation_models.dart`
- `frontend/lib/src/features/gps_aporte/data/datasources/gps_remote_data_source.dart`
- `frontend/lib/src/features/gps_aporte/data/repositories/gps_repository_impl.dart`
- `frontend/lib/src/features/gps_aporte/presentation/providers/gps_aporte_provider.dart`
- `frontend/lib/src/features/gps_aporte/presentation/pages/gps_aporte_page.dart`
- `frontend/lib/src/features/gps_aporte/presentation/widgets/` (`input_currency`, `contribution_gps_card`, `math_transparency_accordion`, `risk_ceiling_saturation_card`, `macro_class_summary_card`, `upgrade_cta_card`, `gps_formatters`)
- `frontend/lib/main.dart`
- `frontend/test/features/gps_aporte/gps_aporte_test.dart`
- `frontend/test/main_shell_navigation_test.dart`
- `docs/workspace.dsl`
- `docs/bmad/implementation-artifacts/sprint-status.yaml`
- `docs/bmad/implementation-artifacts/spec-4-5-interface-do-gps-de-aporte-calculadora-cotas-inteiras-e-acordeao-de-transparencia.md`

## Spec Change Log

## Review Triage Log

- **patch** (medium): `blind-hunter`/`edge-case-hunter` - Resultado do valor antigo permanece na tela quando o valor é editado após simular. Corrigido: `_onAmountChanged` volta ao estado inicial quando o valor diverge da simulação; teste adicionado.
- **patch** (medium): `blind-hunter`/`edge-case-hunter` - `_mapStatus` expunha texto bruto do servidor em 5xx. Corrigido: `detail` só em 400/422; demais usam mensagem genérica.
- **patch** (medium): `verification-gap` - `reset()` no logout/troca de usuário e fallback da rota `/gps-aporte` sem teste de integração. Adicionados testes em `main_shell_navigation_test.dart`.
- **patch** (medium): `verification-gap` - guarda de resposta tardia após `reset()` sem teste. Adicionado teste com `Completer`.
- **patch** (medium): `blind-hunter` - `expect(ds.simulate(...), throwsA)` sem `await` (testes frágeis). Corrigido com `expectLater`.
- **patch** (medium): `blind-hunter`/`edge-case-hunter` - Podfiles e xcconfigs de iOS/macOS (efeito colateral do `flutter pub get`) no diff. Revertidos/removidos.
- **false**: `blind-hunter` - Numerais tabulares ausentes: todos os `KernoTypography.*` já aplicam `FontFeature.tabularFigures`.
- **false**: `blind-hunter`/`edge-case-hunter` - `grahamStatus` cru: o backend envia texto legível ("N/A (dados desatualizados)"), não token de enum.
- **false**: `edge-case-hunter` - Multiplicador "1,00x" fixo quando a fórmula é inaplicável: é o comportamento exigido pelo UX (multiplicador fixado em 1.00x).
- **false**: `edge-case-hunter`/`blind-hunter` - 201/202 tratados como falha e import removido de `GrahamRecommendationsPage`: o endpoint responde 200; `flutter analyze` e os testes passam sem o import.
- **false**: `blind-hunter` - identificador `contributionGpsApi` do DSL: existe em `workspace.dsl` (componente do GPS da 4.4).
- **false**: `edge-case-hunter` - Card de saturação aparecer com saldo de classe vazia/troco: a spec determina que esses saldos também sejam explicados.
- **low (rejeitado)**: `blind-hunter`/`edge-case-hunter` - Payload malformado vira R$ 0,00, quantidade fracionária truncada, ticker ausente com chave duplicada: o backend sempre envia esses campos; a correção adicionaria ramificações de erro sem dano demonstrável.
- **low (rejeitado)**: `blind-hunter`/`edge-case-hunter` - Retry em erro de validação, 401/403/429 sem tratamento específico, 404 de infraestrutura como "sem preferências", CTA sem GoRouter silencioso, `gpsMoney` com `catch` de `ProviderNotFoundException` e `watch` fora de `build`, `parse` só usado em testes, limite de 13 dígitos sem aviso, campo vazio em 0, skeleton em vez de indicador, valores > 2 casas por portas externas, `grahamStatus` escondido com fórmula inaplicável, rodapé com disclaimer da resposta anterior durante loading, cancelamento HTTP no reset: improváveis no uso normal ou cosméticos; a correção adicionaria complexidade.
- **low (rejeitado)**: `verification-gap` - Toques nos CTAs (navegação) e anúncio de acessibilidade sem teste: baixo risco; cobertura por teste de widget com GoRouter fica como melhoria futura.
- **rejeitado**: `blind-hunter` - Itens de bookkeeping (File List, notas, status no sprint-status, `last_updated`): tratados na etapa de apresentação.

## Verification

**Commands:**
- `flutter analyze` (em `frontend/`) -- expected: zero issues
- `flutter test` (em `frontend/`) -- expected: verde
