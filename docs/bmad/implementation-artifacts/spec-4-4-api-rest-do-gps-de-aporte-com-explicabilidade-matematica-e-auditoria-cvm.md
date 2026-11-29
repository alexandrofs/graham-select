---
title: 'Story 4.4: API REST do GPS de Aporte com Explicabilidade Matemática e Auditoria CVM'
type: 'feature'
created: '2026-11-29'
status: 'done'
baseline_commit: '83480bdc668861328b4e3cb8b7941bed4602f738'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/bmad/implementation-artifacts/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** O motor `ContributionGpsSimulator` (4.1–4.3) não é acessível ao investidor: falta endpoint que monte metas efetivas, custódia, cotações e fundamentos de Graham e devolva a simulação com todos os números de explicabilidade.

**Approach:** Expor `POST /api/v1/gps/simulate` (autenticado) orquestrando preferências do Cerrado, notas, custódia, quarentena e LPA/VPA, respondendo em < 1s (P95, 100 ativos) com métricas por ativo, saldos protegidos e disclaimer CVM; Free pós-trial recebe apenas agregação por Macro Classe.

## Boundaries & Constraints

**Always:**
- Usuário via `Authentication.getName()` (`users.id`); custódia via `googleSub` do usuário. Log `INFO` na entrada do endpoint (sem PII/valores sensíveis além de userId e contagens); `ERROR` com stack trace em falhas; zero `catch` vazio.
- `BigDecimal` / `HALF_EVEN` (escala 4 intermediária, 2 nas saídas monetárias); sem `float`/`double`. Motor continua stateless: nenhuma simulação é persistida.
- Multiplicador de Graham vem de `CerradoPreferences.grahamMultiplier`. LPA/VPA vêm do último `company_intrinsic_value` por ticker, em consulta única em lote (sem N+1). Fundamentos com idade > `ValuationCompletedEvent.STALE_DATA_THRESHOLD_DAYS` são ignorados: sem bônus e `grahamStatus` "N/A (dados desatualizados)".
- Ativo cuja cotação na custódia veio de fallback (preço médio, sem cotação de mercado) é excluído da alocação; o valor permanece como saldo não alocado. O sinal de fallback é exposto no DTO da custódia sem quebrar consumidores atuais.
- A custódia usada pelo GPS não pode fazer consulta por ticker (N+1): busca de empresas em lote, ou comprovação no IT de que o P95 se mantém < 1s.
- O caso de uso calcula o `macroClassSummary` (valor atual, alocado, % pré/pós, meta), incluindo classes sem linha.
- `cvmDisclaimer` usa constante própria `GPS_CVM_DISCLAIMER` (simulação matemática automatizada, não recomendação; Resoluções CVM 19/20), presente nos dois tiers.
- `quotedOnExchange = true` para ACOES_BR, FIIS e INTERNACIONAL (exceto tickers `TESOURO*`); Renda Fixa e Cripto alocam valor fracionário.
- Cada linha traz: % atual pré-aporte, % meta efetiva, % projetada pós-aporte, quantidade inteira, valor alocado, nota, teto de risco, LPA, VPA, VI, % margem. Resposta traz também saldo protegido por teto, saldo de classe vazia, troco e `cvmDisclaimer` (simulação matemática automatizada, sem recomendação).
- Tier efetivo via `SubscriptionTierService.resolveEffectiveTier`: `FREE` recebe somente `macroClassSummary` (alocado, % pré/pós, meta) com `upgradeRequired: true` e `lines` vazio; `TRIAL`/`PREMIUM` recebem `lines` e `macroClassSummary`.
- Erros em `ProblemDetail`: `GpsValidationException` → 422; preferências do Cerrado ausentes → 404 (handler existente).

**Never:**
- Nunca sugerir venda; nunca persistir simulação; nunca chamar `valuation-service` via HTTP; nunca expor detalhe por ativo a Free pós-trial.
- Nunca sugerir ativos que o investidor não possui (não-objetivo, herdado de 4.1): classe sem ativos em carteira vira saldo de classe vazia.
- Nunca alterar migrations existentes (esta história não exige migration nem nova tabela).

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Simulação Premium/Trial | `{ "amount": 1500.00 }`, preferências e custódia válidas | 200 com `lines` (cotas inteiras), `macroClassSummary`, saldos, `cvmDisclaimer`; soma alocada + saldos = amount | N/A |
| Free pós-trial | Tier efetivo `FREE` | 200 com `macroClassSummary`, `lines: []`, `upgradeRequired: true`, `cvmDisclaimer` | N/A |
| Ativo em quarentena | Ticker com `quarantineCorporateEvent` | Sem linha para o ticker; capital transborda | N/A |
| Valor inválido | `amount` nulo, ≤ 0 ou > 2 casas | 422 `ProblemDetail` | Log WARN |
| Sem preferências Cerrado | Usuário sem `CerradoPreferences` | 404 `ProblemDetail` | Handler existente |
| Custódia vazia | Sem posições | 200; todo o valor em saldo não alocado | N/A |
| Sem fundamentos | Ação sem LPA/VPA | Linha sem bônus, `grahamStatus` "N/A" | N/A |
| Fundamentos defasados | Valuation mais antigo que o limite | Sem bônus; `grahamStatus` "N/A (dados desatualizados)" | N/A |
| Cotação de fallback | Ativo sem cotação de mercado | Fora da alocação; valor em saldo não alocado | Log WARN |
| Sem autenticação | Sem JWT | 401 | N/A |
| Carga | 100 ativos | P95 < 1.0s | N/A |

</frozen-after-approval>

## Code Map

- `backend/common/.../common/gps/domain/service/ContributionGpsSimulator.java` -- motor; preencher meta efetiva, teto, LPA e VPA nas linhas.
- `backend/common/.../common/gps/domain/model/ContributionGpsLine.java` -- adicionar `effectiveTargetPct`, `riskCeilingPct`, `lpa`, `vpa` (builder; sem quebrar chamadas).
- `backend/common/.../common/cerrado/application/service/CerradoAssetGradeService.java` -- extrair resolução de ativos e expor `resolveAllocation(userId)` com `CerradoAllocationResult`; reusa quarentena de mercado.
- `backend/common/.../common/gps/application/repository/GpsFundamentalsPort.java` (novo) -- port LPA/VPA em lote.
- `backend/common/.../common/gps/application/usecase/SimulateContributionGpsUseCase.java` (novo) -- orquestra preferências, alocação, custódia, fundamentos e motor.
- `backend/api/.../api/gps/infrastructure/persistence/GpsFundamentalsPersistenceAdapter.java` (novo) e `RankingJpaRepository`/`IntrinsicValueJpaRepository` -- query em lote do último `company_intrinsic_value` por ticker.
- `backend/common/.../common/portfolio/application/usecase/GetCustodyPositionsUseCase.java` e `CustodyPositionDTO.java` -- flag de cotação fallback e busca de empresas em lote; manter compatibilidade com consumidores.
- `backend/api/.../api/gps/infrastructure/spring/GpsConfiguration.java` (novo) -- wiring dos beans.
- `backend/api/.../api/gps/web/ContributionGpsController.java` (novo) -- endpoint, DTOs, regra FREE.
- `backend/api/.../api/common/web/GlobalExceptionHandler.java` -- handler de `GpsValidationException` (422).
- `backend/api/.../api/user/service/SubscriptionTierService.java` -- reutilizar sem alterar.
- `docs/workspace.dsl` -- componente do GPS.

## Tasks & Acceptance

**Execution:**
- [x] `ContributionGpsLine.java` e `ContributionGpsSimulator.java` -- incluir meta efetiva, teto, LPA, VPA -- explicabilidade
- [x] `CerradoAssetGradeService.java` -- expor `resolveAllocation` sem duplicar lógica -- reaproveitar metas, tetos e quarentena
- [x] `GpsFundamentalsPort.java` + adapter api -- LPA/VPA em lote com data do valuation -- evitar N+1, filtrar defasados
- [x] `GetCustodyPositionsUseCase.java` e `CustodyPositionDTO.java` -- flag de fallback e lote de empresas, com testes de regressão -- preço confiável e P95
- [x] `SimulateContributionGpsUseCase.java` -- orquestração e mapeamento de `quotedOnExchange` -- caso de uso
- [x] `ContributionGpsController.java` + `GpsConfiguration.java` -- endpoint, DTOs, regra FREE, disclaimer, logs -- API
- [x] `GlobalExceptionHandler.java` -- 422 para `GpsValidationException` -- contrato de erro
- [x] Testes unitários (use case, simulador, regra FREE, matriz de bordas) e `ContributionGpsIT` (H2: Premium, Free, 401, 404, 422, quarentena, 100 ativos com P95 < 1s) -- validação
- [x] `docs/workspace.dsl` -- registrar componente -- arquitetura

**Acceptance Criteria:**
- Given um usuário Premium/Trial autenticado, when chama `POST /api/v1/gps/simulate`, then recebe todas as métricas por ativo, saldos e `cvmDisclaimer`.
- Given um usuário Free pós-trial, when simula, then recebe apenas agregação por Macro Classe com `upgradeRequired: true`.
- Given carteira de 100 ativos, when simulações repetidas em `ContributionGpsIT`, then P95 < 1.0s.

## Implementation Notes

- `ContributionGpsLine` ganhou `effectiveTargetPct`, `riskCeilingPct`, `lpa`, `vpa`; `GpsPosition` ganhou `fundamentalsStale` (simulador marca `N/A (dados desatualizados)` e não aplica bônus). `ContributionGpsSimulator.validateAmount` virou público para validação precoce no controller.
- `CerradoAssetGradeService.resolveAllocation` reutiliza a nova extração `resolveActiveAssets` (sem duplicar lógica); `getGrades` mantém o comportamento.
- Custódia: busca de empresas em lote via `findAllByTickerIn` (inclui ticker-base de fracionários) e flag `priceFallback` (`@JsonIgnore`, construtor de 9 args preservado). Ativo com fallback entra no patrimônio mas sai da alocação (`unitPrice = null`).
- Free (`resolveEffectiveTier == FREE`): `lines` vazio, `upgradeRequired: true`; `macroClassSummary` é calculado no caso de uso para todas as 5 classes.
- Fundamentos: `IntrinsicValueJpaRepository.findLatestFundamentalsByTickers` (JPQL em lote); defasagem > `STALE_DATA_THRESHOLD_DAYS` (7 dias).
- Verificação: `mvn clean test` verde (JDK 22; o JDK 25 padrão da máquina falha em `--release 21`); `ContributionGpsIT` 6/6 (P95 < 1s com 100 ativos, H2). Sem alterações no frontend, então `flutter analyze/test` não se aplicam. ITs `AdminTickerControllerIT`, `ApiAutomationIT`, `MarketQuarantineIT`, `KafkaBrokerageNoteUploadIT`, `TradeDeduplicationIT` e `RankedCompanyIT` já falham na `main` limpa (10 erros idênticos com e sem esta mudança).

### File List

- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/model/ContributionGpsLine.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/model/GpsPosition.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/service/ContributionGpsSimulator.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/application/repository/GpsFundamentalsPort.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/application/dto/ContributionGpsOutput.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/application/usecase/SimulateContributionGpsUseCase.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/application/service/CerradoAssetGradeService.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/portfolio/application/dto/CustodyPositionDTO.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/portfolio/application/usecase/GetCustodyPositionsUseCase.java`
- `backend/common/src/test/java/afsdigital/grahamselect/common/gps/application/usecase/SimulateContributionGpsUseCaseTest.java`
- `backend/common/src/test/java/afsdigital/grahamselect/common/portfolio/application/usecase/GetCustodyPositionsUseCaseTest.java`
- `backend/common/src/test/java/afsdigital/grahamselect/common/cerrado/application/service/CerradoAssetGradeServiceTest.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/gps/web/ContributionGpsController.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/gps/infrastructure/spring/GpsConfiguration.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/gps/infrastructure/persistence/GpsFundamentalsPersistenceAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/jpa/repository/IntrinsicValueJpaRepository.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/common/web/GlobalExceptionHandler.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/gps/ContributionGpsIT.java`
- `docs/workspace.dsl`
- `docs/bmad/implementation-artifacts/sprint-status.yaml`
- `docs/bmad/implementation-artifacts/spec-4-4-api-rest-do-gps-de-aporte-com-explicabilidade-matematica-e-auditoria-cvm.md`

## Review Triage Log

- **patch** (medium): `blind-hunter` - Renda Fixa/Cripto/Tesouro com cotação de fallback eram excluídos da alocação (`unitPrice = null`), embora não dependam de cotação de bolsa. Corrigido: fallback só exclui ativos `quotedOnExchange`; teste `shouldKeepNonQuotedAssetsEligibleWhenCustodyPriceIsFallback`.
- **patch** (medium): `edge-case-hunter` - Ticker fracionário (ex. PETR4F) nunca encontrava LPA/VPA. Corrigido: consulta e lookup pelo ticker-base; teste `shouldResolveFundamentalsForFractionalTicker`.
- **patch** (low): `edge-case-hunter` - Tier desconhecido caía em detalhe por ativo (fail-open). Corrigido: somente PREMIUM/TRIAL recebem `lines`.
- **patch** (medium): `verification-gap` - Valuation mais recente não era verificado com mais de uma linha por empresa. Coberto em `ContributionGpsIT.shouldUseLatestValuationAndBalanceTotals` (duas valuations; assert LPA/VPA e soma alocado + saldos = aporte).
- **patch** (medium): `verification-gap` - `resolveAllocation` sem teste unitário. Adicionados 3 casos em `CerradoAssetGradeServiceTest` (sem preferências, googleSub em branco, quarentena/teto propagados e ordenação).
- **patch** (low): `verification-gap` - `riskCeilingPct` sem asserção. Coberto por `shouldExposeRiskCeilingOnlyWhenApplied`.
- **patch** (low): `blind-hunter`/`verification-gap` - Invariante "alocado + saldos = aporte" e saldo do ativo em fallback sem asserção. Coberto no teste de fallback e no IT.
- **false**: `blind-hunter`/`edge-case-hunter` - Duas valuations com a mesma data para a mesma empresa: a migration 06 impõe `UNIQUE(company_id, calculation_date)`.
- **false**: `edge-case-hunter` - `marketValue`/`price` nulos: `marketValue` é sempre calculado no DTO e `stock_price.price` é NOT NULL.
- **false**: `edge-case-hunter` - Posição sem `CerradoAssetAllocation` correspondente: toda posição de custódia com ticker não vazio vira ativo em `resolveActiveAssets`.
- **false**: `edge-case-hunter` - Quoted + `unitPrice` nulo causa NPE: o simulador exige `unitPrice != null` na elegibilidade (coberto pelo teste de fallback).
- **false**: `edge-case-hunter` - Case/espaço nos tickers do lote: o adapter faz o mesmo `trim` e comparação exata do `findByTicker` anterior.
- **low (rejeitado)**: `blind-hunter`/`edge-case-hunter` - Free recebe também saldos agregados (total alocado e saldos não alocados): são valores de carteira, não detalhe por ativo; mascarar acrescentaria ramificações sem dano nomeado.
- **low (rejeitado)**: `blind-hunter` - `IllegalStateException` de usuário inexistente (500), 401 sem corpo, JSON malformado sem handler, limite superior do valor, chunking do IN, usuário carregado duas vezes, versão/auditoria do disclaimer: improváveis no uso normal (usuário autenticado já existe; padrão idêntico aos demais controllers) e a correção adicionaria complexidade.
- **low (rejeitado)**: `blind-hunter`/`edge-case-hunter`/`verification-gap` - `Strictness.LENIENT` na classe de teste da custódia e P95 com 20 amostras em H2: limitações de teste/ambiente; o IT é a validação contratual pedida (produção MySQL não é reproduzível aqui).
- **rejeitado**: `blind-hunter` - Itens que pedem editar a própria spec (Code Map cita `RankingJpaRepository` não alterado, versão do JDK) ou fora da intenção (rate limiting, i18n).
- **rejeitado**: `verification-gap` - Caso TRIAL sem IT: o caminho é o mesmo de PREMIUM; o IT de valuation mais recente já usa TRIAL.

## Verification

**Commands:**
- `mvn clean test` (em `backend/`) -- expected: verde
- `mvn test -pl api -Dtest=ContributionGpsIT` -- expected: verde
