---
title: 'Story 3.5: Gestão Visual de Notas de Qualidade, Slider 48dp, Assistente de 5 Critérios e Quarentena'
type: 'feature'
created: '2026-11-28'
status: 'done'
baseline_commit: '360acd3f05c025952e205f25cf2704a939b54777'
route: 'dispatch'
review_loop_iteration: 0
context:
  - 'docs/bmad/implementation-artifacts/epic-3-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** O usuário já define as metas de Macro Classes na Aba 4 (`Diagrama`), mas ainda não possui API REST (`/api/v1/cerrado/grades`) nem interface visual para atribuir Notas de Qualidade (`1–10`), acionar o Assistente de Autoavaliação de 5 critérios ou visualizar Teto Máximo de Risco, Quarentena de Aporte (`1–4`) e metas efetivas recalculadas.

**Approach:** Implementar `CerradoAssetGradeService` (`backend/common`) e os endpoints `GET/PUT /api/v1/cerrado/grades` em `CerradoController` (`backend/api`, com `@RequirePremium` + `@Transactional` no `PUT` e invalidação de cache IA), e estender `frontend/lib/src/features/cerrado_diagram/` com `CerradoQualityCard` (slider `48x48dp`, badge de quarentena âmbar, modo *read-only* para `FREE`), modal *"Assistente de Autoavaliação"* (5 critérios `0/1/2`) e salvamento em lote.

## Boundaries & Constraints

**Always:**
- Backend `GET /api/v1/cerrado/grades` acessível a todos os usuários autenticados (suporta modo *read-only* `FREE`), unindo `CerradoAssetGradePort` apenas com ativos em custódia ativa (`GetCustodyPositionsUseCase` via `UserRepository` -> `googleSub`; ativos sem nota iniciam em `6`; ativos vendidos fora da custódia são ocultados do `GET` e excluídos do cálculo preservando o registro no banco) e executando `CerradoAllocationEngine` quando `tb_cerrado_preferences` existir.
- Classificação padrão de custódia normaliza sufixo fracionário `F` e aplica precedência por ticker (`CRYPTO_TICKERS`, `INTERNATIONAL_ETF_TICKERS`, `BRAZILIAN_EQUITY_ETF_TICKERS`, `FIXED_INCOME_ETF_TICKERS`, `TESOURO*` -> `RENDA_FIXA` + `TREASURY_IPCA`/`TREASURY_PREFIXED`/`TREASURY_POST_FIXED`) antes do fallback por `assetClass` (`FIIs` -> `FIIS`, `BDRs`/`Ações` -> `ACOES_BR`, `Internacional` -> `INTERNACIONAL`, `Renda Fixa` -> `RENDA_FIXA`, `Criptoativos` -> `CRIPTO`, `Outros` -> `ACOES_BR`/`OUTROS_MANUAL`).
- Isenção de teto (`ceilingExempt = true`, `riskCeilingPct = null`) aplicada a títulos públicos soberanos (`CerradoSubClass.isSovereignTreasury()`) e ETFs de índices amplos (`INTERNATIONAL_ETF_TICKERS`, `BRAZILIAN_EQUITY_ETF_TICKERS`, `FIXED_INCOME_ETF_TICKERS`, excluindo cripto). Para ativos em quarentena (`1–4`) não isentos e sem `customRiskCeiling`, a resposta REST expõe `riskCeilingPct = 0.00`.
- Backend `PUT /api/v1/cerrado/grades` protegido por `@RequirePremium` (`403` `urn:problem-type:upgrade-required` para `FREE`) e `@Transactional`, validando tudo com `CerradoValidationException` (`422`) antes de instanciar `CerradoAssetGrade` (`items` não nulo/vazio, tickers únicos normalizados, `macroClass`/`subClass` válidos com `subClass.belongsTo(macroClass)`, nota `1..10`), resolvendo `id` existente para upsert sem colisão `409`, preservando `customRiskCeiling`/`quarantineCorporateEvent` quando omitidos/`null`, invalidando `AiDiagnosticCacheService.invalidateByUserId(userId)` e registrando log `INFO` com `userId`.
- Frontend exibe slider `1–10` com alvo de toque `>= 48x48dp`, Teto Máximo de Risco instantâneo (`8–10` -> `10%`, `5–7` -> `6%`, `1–4` -> `0%`, ou `Isento`), trilha âmbar + `TriadStatusBadge` (`TriadStatusTone.amber`) *"Em Quarentena de Aporte — Novos Aportes = 0%"* para `1–4`, e modal *"Assistente de Autoavaliação"* com 5 critérios (*Governança*, *Lucro Consistente (5 anos)*, *Endividamento Controlado*, *Vantagem Competitiva*, *Histórico de Proventos*, `0/1/2` cada, soma clamped `[1, 10]`, iniciando neutros em `1` cada, sem auditoria).
- Contas `FREE` pós-trial operam em modo *read-only* preservando notas existentes, com ícone de cadeado e CTA não-destrutivo navegando para `/profile`, sem chamadas `PUT`; `savePreferences()` bem-sucedido recarrega as notas para atualizar `effectiveTargetPct`.
- Usar tokens `KernoThemeData.of(context)` / `KernoSpacing` / `KernoMetricText` (`tabularFigures`) / `ResponsiveMetricRow`, `textScaler` até `2.0x` sem `TextOverflow.ellipsis` em cifras/tickers, e `reset()` limpando notas no `CerradoDiagramProvider`.

**Never:**
- Alterar migrations Liquibase existentes (`tb_cerrado_asset_grade` já existe) ou `CerradoAllocationEngine`.
- Emitir recomendação editorial de investimento ou auditoria de notas (conformidade CVM).
- Bloquear `GET /api/v1/cerrado/grades` para usuários `FREE`.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Carga inicial com custódia sem notas | `GET /grades` com ativos em custódia (incluindo `BOVA11F`/`TESOURO*`) sem registros | Retorna ativos com `qualityGrade = 6`, `riskCeilingPct = 6.00` (ou `null` se `ceilingExempt`), recalculado se houver `preferences` | Sem `preferences`: `hasPreferences = false`, `effectiveTargetPct = null`; custódia vazia: UI exibe estado vazio orientativo |
| Slider e Quarentena (`1–4` vs `5–7` vs `8–10`) | Ajuste do slider para `3`, `6`, `9` | Atualiza `riskCeilingPct` (`0%` / `6%` / `10%` ou `Isento`); notas `1–4` aplicam trilha âmbar e `TriadStatusBadge` de Quarentena | Modo `FREE` (`ProfileProvider?` seguro) desabilita edição e exibe cadeado + CTA para `/profile` |
| Assistente de 5 Critérios | Usuário pontua `0, 1, 2, 1, 2` (ou `0, 0, 0, 0, 0`) | Soma `6` (ou `1` no clamp mínimo) e aplica ao ativo ao confirmar | Cancelar mantém nota anterior intacta |
| Salvamento válido (`PUT`) | `PUT /grades` (usuário `PRO`/`TRIAL`) com `items` válidos (novos ou existentes) | Faz upsert via `id` existente, preserva campos opcionais omitidos, invalida cache IA e retorna `effectiveTargetPct` recalculado | `items` vazio, ticker duplicado, enum inválido ou nota fora `1..10` -> `422` (`ProblemDetail`); erro de rede mantém rascunho local |
| Salvamento bloqueado (`FREE`) | `PUT /grades` chamado por conta `FREE` | API retorna `403` (`urn:problem-type:upgrade-required`) | UI não dispara `PUT` em `FREE`; `CerradoUpgradeRequiredException` comuta para *read-only* |

</frozen-after-approval>

## Code Map

- `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/application/repository/CerradoAssetGradePort.java` -- Port existente de persistência (`findAllByUserId`, `findByUserIdAndTicker`, `save`).
- `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/domain/service/CerradoAllocationEngine.java` -- Motor puro existente (`calculate(preferences, assets)`). Não alterar.
- `backend/common/src/main/java/afsdigital/grahamselect/common/portfolio/application/usecase/GetCustodyPositionsUseCase.java` -- Expor helper público de ETFs amplos/cripto normalizando sufixo `F` (`PortfolioTagFilterSupport.stripFractionalSuffix`).
- `backend/api/src/main/java/afsdigital/grahamselect/api/cerrado/web/CerradoController.java` -- Adicionar `GET /api/v1/cerrado/grades` e `PUT /api/v1/cerrado/grades` (`@RequirePremium`, `@Transactional`).
- `backend/api/src/main/java/afsdigital/grahamselect/api/cerrado/infrastructure/spring/CerradoConfiguration.java` -- Registrar bean `CerradoAssetGradeService`.
- `frontend/lib/src/features/profile/data/models/user_profile_model.dart` -- Centralizar `effectivePlan` / `isFreePlan` alinhados a `CommercialPlanBadge`.
- `frontend/lib/src/features/cerrado_diagram/` -- Estender `domain/`, `data/`, `CerradoDiagramProvider` e `CerradoDiagramPage` com `CerradoQualityCard` e `CerradoSelfAssessmentDialog`.
- `frontend/lib/src/core/theme/kerno_accessibility.dart` -- Reutilizar `KernoMetricText`, `ResponsiveMetricRow` e `TriadStatusBadge`.

## Tasks & Acceptance

**Execution:**
- [x] `backend/common/src/main/java/afsdigital/grahamselect/common/portfolio/application/usecase/GetCustodyPositionsUseCase.java` e `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/` -- Expor classificação/isenção de ETFs amplos normalizando sufixo `F`, criar `CerradoAssetGradeService`, `CerradoGradesSnapshot` e `CerradoAssetGradeUpdateCommand` (validação `422` via `CerradoValidationException`, resolução de `googleSub` via `UserRepository`, `ZoneOffset.UTC`, upsert por `id` existente e preservação de campos opcionais) -- Centraliza regra de carga/merge e recálculo determinístico.
- [x] `backend/api/src/main/java/afsdigital/grahamselect/api/cerrado/` e `docs/workspace.dsl` -- Adicionar DTOs (`String` para `macroClass`/`subClass` evitando `400` de Jackson), endpoints `GET`/`PUT /api/v1/cerrado/grades` em `CerradoController` (`@RequirePremium` e `@Transactional` no `PUT`, log `INFO`), wiring em `CerradoConfiguration` e atualizar `docs/workspace.dsl` -- Expõe API REST aderente ao contrato, tier e arquitetura.
- [x] `backend/api/src/test/java/afsdigital/grahamselect/api/cerrado/CerradoGradesIT.java` e `backend/common/src/test/...` -- Cobrir `CerradoAssetGradeService` (merge custódia, sufixo `F`, `TESOURO*`, `422` duplicado/`items` vazio/`1..10`, ativos vendidos) e `CerradoGradesIT` (`GET` liberado `FREE`, `PUT` `403` `FREE`, `PUT` `200` + upsert + `422` + isolamento multi-tenant) -- Garante cobertura completa da matriz I/O no backend.
- [x] `frontend/lib/src/features/profile/` e `frontend/lib/src/features/cerrado_diagram/` (domain & data) -- Adicionar `effectivePlan`/`isFreePlan` em `UserProfile` (reutilizado em `CommercialPlanBadge`), entidades `CerradoAssetGradeItem`/`CerradoGradesSnapshot`, modelos JSON, `CerradoUpgradeRequiredException` (`403`) e `getGrades()`/`saveGrades()` em `CerradoDiagramRemoteDataSource` e `CerradoDiagramRepository` -- Integra camada de dados com `/api/v1/cerrado/grades`.
- [x] `frontend/lib/src/features/cerrado_diagram/presentation/` -- Estender `CerradoDiagramProvider` (carga/edição local/salvamento em lote/refresh pós-`savePreferences()`/`reset()` com `_loadGeneration`) e criar `CerradoQualityCard` (slider `48x48dp`, teto instantâneo, trilha âmbar + `TriadStatusBadge`, modo *read-only* `FREE` com `ProfileProvider?` e CTA `/profile`) e `CerradoSelfAssessmentDialog` (5 critérios `0/1/2` iniciando em `1`, clamp `1..10`) integrados na `CerradoDiagramPage` -- Entrega UX acessível e responsiva.
- [x] `frontend/test/` -- Atualizar os 3 stubs de `CerradoDiagramRepository` (`main_shell_navigation_test.dart`, `cerrado_diagram_page_test.dart`, `cerrado_diagram_provider_test.dart`) e adicionar testes unitários/widget (`CerradoDiagramRemoteDataSource`, `CerradoDiagramProvider`, `UserProfile`, `CerradoQualityCard`, `CerradoSelfAssessmentDialog`, `CerradoDiagramPage` com `textScaler: 2.0`, `48dp`, Light/Dark e `FREE` read-only) -- Verifica regressão zero e conformidade WCAG.

**Acceptance Criteria:**
- Given usuário autenticado na Aba 4 (`Diagrama`) com ativos em custódia, when carrega em `textScaler` `1.0x` ou `2.0x` (Light/Dark), then todos os sliders respeitam `>= 48x48dp`, nenhum número/ticker sofre `TextOverflow.ellipsis` e notas `1–4` exibem trilha âmbar + badge *"Em Quarentena de Aporte — Novos Aportes = 0%"*.
- Given usuário `PRO`/`TRIAL` que ajusta notas via slider ou Assistente de 5 Critérios e clica em Salvar Notas, when `PUT /api/v1/cerrado/grades` conclui com `200`, then as notas e metas efetivas recalculadas persistem após recarregar a página.

## Implementation Notes

## Spec Change Log

## Review Triage Log

| Layer | Location | Claim | Verdict | Route / Disposition | Evidence |
|---|---|---|---|---|---|
| edge-case-hunter | `CerradoAssetGradeService.java:397-412` | `customRiskCeiling` prevalece sobre `quarantined` no REST | `medium` | `patch` | `asset.customRiskCeiling() != null` é checado antes de `if (quarantined)`, retornando teto != `0.00` em quarentena. |
| edge-case-hunter | `cerrado_diagram_provider.dart:164` | `savePreferences()` sobrescreve rascunho local de notas via `_reloadGradesOnly` | `medium` | `patch` | `_reloadGradesOnly` roda mesmo com `hasUnsavedGradeChanges == true`. |
| edge-case-hunter | `cerrado_quality_card.dart:63-69` | `errorMessage != null && items.isEmpty` oculta erro de recarga se houver itens antigos | `medium` | `patch` | Confirmado em `cerrado_quality_card.dart:54`; remover `&& items.isEmpty` para exibir erro. |
| edge-case-hunter | `cerrado_diagram_provider.dart:164` | `savePreferences()`/`_reloadGradesOnly()` pode sobrescrever `saveGrades()` concorrente | `medium` | `patch` | Falta `_gradesGeneration` incrementado em `saveGrades`/`load`/`reset`. |
| blind-hunter | `CerradoAssetGradeService.java` | Precedência de quarentena sobre `customRiskCeiling` no REST | `medium` | `patch` | Mesma causa raiz do item 1 do `edge-case-hunter`. |
| blind-hunter | `CerradoAssetGradeService.java` | `saveGrades` não valida existência do `userId` antes do loop de `save` | `low` | `patch` | Checagem prévia via `userRepository.findById(userId)` evita mutação antes de `getGrades`. |
| blind-hunter | `CerradoAssetGradeService.java` | Ativos fora de custódia aceitos e loop de `save` | `false` | Rejected | `CerradoController.saveGrades` é `@Transactional` e `CerradoAssetGradePort` (Story 3.1) só expõe `save` unitário. |
| blind-hunter | `CerradoAssetGradeService.java` | `parseMacroClass`/`parseSubClass` descarta causa ao lançar `CerradoValidationException` | `false` | Rejected | `GlobalExceptionHandler` trata `CerradoValidationException` como `422` de validação de entrada. |
| blind-hunter | `cerrado_diagram_provider.dart` | `_isSaving = false` sem `_safeNotify()` antes de `_reloadGradesOnly` e sobrescrita local | `medium` | `patch` | Notificar imediatamente ao concluir `savePreferences` e guardar `_reloadGradesOnly` com `!hasUnsavedGradeChanges`. |
| blind-hunter | `cerrado_quality_card.dart` | Ocultação de `errorMessage` com itens carregados | `medium` | `patch` | Mesma causa raiz do item 3 do `edge-case-hunter`. |
| blind-hunter | `cerrado_quality_card.dart` | `effectiveTargetPct` antigo exibido junto a badge de quarentena após edição local | `low` | `patch` | Exibir `'Recalcular ao salvar'` quando houver alteração local pendente no ativo. |
| blind-hunter | `cerrado_diagram_provider.dart` | `hasUnsavedGradeChanges` não bloqueia `canSaveGrades` | `false` | Rejected | Alinhado à Story 3.4: botão Salvar permanece habilitado em estado válido carregado; getter é usado na guarda de `savePreferences`. |
| blind-hunter | `cerrado_self_assessment_dialog.dart` | `ChoiceChip` `0/1/2` sem `Semantics` associando ao título do critério | `low` | `patch` | Adicionar `Semantics(label: '${criterion.title}: $score pontos')` ao redor do `ChoiceChip`. |
| blind-hunter | `cerrado_diagram_page.dart` | `profileProvider?.profile?.isFreePlan ?? false` assume `false` se perfil nulo | `false` | Rejected | Fallback necessário para testes isolados; `403` no `PUT` já comuta via `CerradoUpgradeRequiredException`. |
| blind-hunter | `cerrado_quality_and_assistant_test.dart` | Falta interação com `Slider` e fluxo completo `PRO`/`TRIAL` no widget test | `medium` | `patch` | Coberto junto ao item 3 do `verification-gap`. |
| blind-hunter | `CerradoGradesIT.java` | Cenários `422` extras e ocultação de vendidos no IT | `false` | Rejected | Regras já cobertas em `CerradoAssetGradeServiceTest` e mapeamento `422` provado em `CerradoGradesIT.shouldReturn422OnInvalidPayload`. |
| blind-hunter | `sprint-status.yaml` | `sprint-status.yaml` em `in-progress` vs `spec` em `in-review` | `false` | Rejected | O workflow sincroniza `sprint-status.yaml` para `done` apenas na conclusão (`step-05`). |
| verification-gap | `cerrado_diagram_remote_data_source_test.dart` | `saveGrades` `200` (payload `toUpdateItemPayload` e parsing) sem teste | `medium` | `patch` | Pré-verificado pelo `verification-gap`; adicionar teste `200` de `saveGrades`. |
| verification-gap | `cerrado_quality_and_assistant_test.dart` | Caminho de sucesso (`200`) de `CerradoDiagramProvider.saveGrades` sem teste | `medium` | `patch` | Pré-verificado pelo `verification-gap`; adicionar asserções de sucesso antes do teste `403`. |
| verification-gap | `cerrado_quality_and_assistant_test.dart` | Fluxo interativo `PRO`/`TRIAL` (`assistant_button` + `save_grades_button`) sem teste de widget | `medium` | `patch` | Pré-verificado pelo `verification-gap`; adicionar teste de widget completo em `CerradoDiagramPage`. |

## Design Notes

Contratos JSON (`/api/v1/cerrado/grades`):
- `GET /api/v1/cerrado/grades` -> `{ hasPreferences: bool, defaultNeutralGrade: int, items: [{ ticker, macroClass, subClass, qualityGrade, riskCeilingPct, ceilingExempt, ceilingApplied, quarantined, quarantineCorporateEvent, grossTargetPct, effectiveTargetPct, updatedAt }] }`
- `PUT /api/v1/cerrado/grades` -> Request `{ items: [{ ticker, macroClass, subClass, qualityGrade, customRiskCeiling?, quarantineCorporateEvent? }] }` -> Response `200` igual ao `GET` (protegido por `@RequirePremium`).

## Verification

**Commands:**
- `mvn clean test` (em `backend/`) -- expected: zero falhas.
- `mvn test -pl api -Dtest=CerradoGradesIT,CerradoPreferencesIT` (em `backend/`) -- expected: todos os ITs aprovados.
- `flutter analyze` e `flutter test` (em `frontend/`) -- expected: zero issues e 100% dos testes aprovados.
