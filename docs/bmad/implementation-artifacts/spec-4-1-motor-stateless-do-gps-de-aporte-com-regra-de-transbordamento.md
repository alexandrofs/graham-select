---
title: 'Story 4.1: Motor Stateless do GPS de Aporte com Regra de Transbordamento (Spillover)'
type: 'feature'
created: '2026-11-28'
status: 'done'
baseline_commit: 'e8300e67d912ab88c10951715c809e349a9e199e'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/bmad/implementation-artifacts/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** O Diagrama do Cerrado já calcula metas efetivas, tetos e quarentenas (Epic 3), mas não existe o motor que, dado um aporte `X > 0`, distribua o dinheiro nos ativos de maior defasagem, sem vender nada, com cotas inteiras e transbordamento do saldo.

**Approach:** Criar o serviço de domínio puro `ContributionGpsSimulator` em `backend/common` (pacote `gps`), stateless e em `BigDecimal`, que consome `CerradoAllocationResult` + posições de custódia e devolve linhas por ativo e saldos não alocados categorizados. Sem REST, sem persistência, sem Graham (Stories 4.2/4.4).

## Boundaries & Constraints

**Always:**
- `BigDecimal` com escala 4 nos intermediários e 2 nas saídas monetárias (`HALF_EVEN`); proibido `float`/`double`. Validar `X > 0` e finito/não nulo; entradas inválidas → `GpsValidationException`.
- Patrimônio projetado `P = Σ valor atual das posições + X`. Valor-alvo do ativo = `effectiveTargetPct/100 × P`; déficit = `max(0, alvo − valor atual)`; folga de teto = `riskCeilingPct/100 × P − valor atual` quando houver teto aplicado. Defasagem relativa = `déficit / alvo`.
- Elegível: não em quarentena, `effectiveTargetPct > 0`, cotação `> 0`, déficit `> 0`, folga `> 0`. Ordenar por defasagem relativa desc; desempate: maior nota → maior `grahamMarginPct` (nulo = menor) → maior déficit absoluto → ticker A–Z.
- Ativo cotado em bolsa (`quotedOnExchange`): `qty = floor(alocável / cotação)`, deduz só `qty × cotação`; sobra transborda para o próximo ativo/classe elegível. Não cotado (Renda Fixa/Cripto manual): aloca valor exato em escala 2. Alocação por ativo nunca excede `min(déficit, folga de teto, saldo)`.
- Saldo final categorizado, soma exata = `X − Σ alocado`: `unallocatedRiskProtectedBalance` (Σ por ativo de `max(0, déficit − max(0, folga de teto))`), `emptyClassUnallocatedBalance` (Σ por Macro Classe sem nenhum ativo elegível — vazia, só em quarentena ou sem cotação — de `max(0, meta% × P − valor atual da classe)`; valor atual da classe = posições com ticker presente no resultado do Cerrado), `residualChangeBalance` (restante, ex.: troco < 1 cota ou déficits já saciados). Aplicar nessa ordem, cada um limitado ao saldo restante.
- Saída imutável e determinística (mesma entrada → mesma saída), ordenada por prioridade.

**Never:**
- Sugerir venda ou reduzir posição existente; persistir simulação; criar endpoints, migrations, entidades JPA ou depender de Spring.
- Aplicar multiplicador de Graham (Story 4.2) ou ler cotações/quarentena de provedores (Story 4.3).

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Aporte simples | X=1000, 2 ações cotadas com déficit | Cotas inteiras por defasagem desc; troco transborda ao 2º ativo | N/A |
| Empate | Mesma defasagem, notas distintas | Maior nota primeiro; depois margem, déficit, ticker | N/A |
| Teto saturado | Folga < déficit | Aloca até a folga; resto em `unallocatedRiskProtectedBalance` | N/A |
| Classe vazia | Meta > 0 sem ativo elegível | Valor em `emptyClassUnallocatedBalance` | N/A |
| Cota cara | Cotação > saldo | Qty 0, sem linha; saldo em `residualChangeBalance` | N/A |
| Quarentena/overweight | Ativo em quarentena ou acima da meta | Nenhuma alocação, posição preservada | N/A |
| Entrada inválida | X ≤ 0, nulo, cotação negativa | — | `GpsValidationException` |

</frozen-after-approval>

## Code Map

- `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/domain/model/CerradoAllocationResult.java`, `CerradoAssetAllocation.java`, `CerradoMacroClassSummary.java` -- entrada: metas efetivas (`effectiveTargetPct`), `riskCeilingPct`, `ceilingApplied`, `quarantined`, notas, metas por classe. Reusar, não alterar.
- `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/domain/service/CerradoAllocationEngine.java` -- padrão de escalas/`ROUNDING` e estilo de serviço puro a seguir.
- `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/domain/exceptions/CerradoValidationException.java` -- modelo para a nova exceção.
- `backend/common/src/test/java/afsdigital/grahamselect/common/cerrado/domain/service/CerradoAllocationEngineTest.java` -- estilo de teste JUnit 5.
- Novo: `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/{model,service,exceptions}/`.

## Tasks & Acceptance

**Execution:**
- [x] `common/gps/domain/exceptions/GpsValidationException.java` -- exceção de domínio (RuntimeException) -- entradas inválidas.
- [x] `common/gps/domain/model/GpsPosition.java` -- record `(ticker, currentValue, unitPrice, quotedOnExchange, grahamMarginPct)` -- posição/cotação por ativo.
- [x] `common/gps/domain/model/ContributionGpsLine.java` e `ContributionGpsResult.java` -- records imutáveis (linhas com ticker, macroClass, qty, valor alocado, % pré/pós, déficit, nota; resultado com saldos categorizados, patrimônio atual/projetado).
- [x] `common/gps/domain/service/ContributionGpsSimulator.java` -- `simulate(BigDecimal amount, CerradoAllocationResult, List<GpsPosition>)` conforme Boundaries.
- [x] `backend/common/src/test/java/afsdigital/grahamselect/common/gps/domain/service/ContributionGpsSimulatorTest.java` -- cobrir toda a matriz I/O, soma dos saldos, determinismo e ausência de venda.

**Acceptance Criteria:**
- Given aporte X>0, posições e resultado do Cerrado, when `simulate`, then `Σ alocado + 3 saldos == X` exatamente e nenhuma linha reduz posição.
- Given empates de defasagem, when ordenado, then a ordem segue nota → margem → déficit → ticker.

## Implementation Notes

### File List:
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/exceptions/GpsValidationException.java` (criado)
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/model/GpsPosition.java` (criado)
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/model/ContributionGpsLine.java` (criado)
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/model/ContributionGpsResult.java` (criado)
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/service/ContributionGpsSimulator.java` (criado)
- `backend/common/src/test/java/afsdigital/grahamselect/common/gps/domain/service/ContributionGpsSimulatorTest.java` (criado)

## Spec Change Log

## Review Triage Log

- **patch** (medium): Verificação defensiva de nulos em `allocations` e `summary.assets()` para prevenir `NullPointerException`. Corrigido.
- **patch** (medium): Proteção contra `ArithmeticException` caso `unitPrice` arredondado para escala 2 seja `<= 0` antes da divisão de quantização. Corrigido.
- **patch** (low): Normalização de ticker (`trim().toUpperCase(Locale.ROOT)`) na criação de `ContributionGpsLine`. Corrigido.
- **patch** (low): Multiplicação por patrimônio projetado antes da divisão por 100 no cálculo de valores-alvo e tetos para precisão decimal máxima. Corrigido.
- **patch** (medium): Adição de asserções em `ContributionGpsSimulatorTest` para `macroClass`, `qualityGrade`, `preContributionPct` e `postContributionPct`. Corrigido.
- **patch** (medium): Cobertura de classe inelegível com custódia pré-existente (`valorAtualClasse > 0`) deduzindo do cálculo de `emptyClassUnallocatedBalance`. Corrigido.
- **false**: Absorção de teto de risco vs troco residual segue estritamente a fórmula matemática estipulada na especificação aprovada.
- **false**: Exigência de cotação `> 0` para ativos elegíveis é requisito explícito da seção congelada da especificação.
- **false**: Ausência de `unitPrice` em `ContributionGpsLine` reflete exatamente a definição do record estipulada na especificação.

## Design Notes

Posições sem correspondente no resultado do Cerrado entram em `P` mas não recebem aporte; ativos do Cerrado sem `GpsPosition` são inelegíveis (sem cotação).

## Verification

**Commands:**
- `mvn clean test` (em `backend/`) -- expected: todos os testes aprovados, zero erros.
