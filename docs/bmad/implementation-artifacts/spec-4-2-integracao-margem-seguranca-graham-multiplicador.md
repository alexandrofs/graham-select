---
title: 'Story 4.2: Integração da Margem de Segurança de Graham e Multiplicador de Prioridade'
type: 'feature'
created: '2026-11-28'
status: 'done'
baseline_commit: '8c05d604e254b7c59fd0b10c97a02efee06222ae'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/bmad/implementation-artifacts/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** O `ContributionGpsSimulator` (Story 4.1) prioriza ativos só pela defasagem relativa do Cerrado, sem bonificar ações descontadas pela fórmula de Graham.

**Approach:** Criar o serviço de domínio puro `GrahamValuationEngine` em `backend/common` (calcula VI e Margem de Segurança) e integrá-lo ao simulador, aplicando o Multiplicador de Graham (padrão `1.30x`, parametrizável) ao score de Ações BR com margem positiva, sem jamais ultrapassar o Teto Máximo de Risco.

## Boundaries & Constraints

**Always:**
- `BigDecimal`, `HALF_EVEN`, escala 4 nos intermediários e 2 nas saídas; proibido `float`/`double`.
- `VI = sqrt(22.5 × LPA × VPA)` exige LPA > 0 e VPA > 0. **Margem de Segurança (%) = (VI − Preço) / VI × 100** (decisão: desconto sobre o VI). Margem positiva ⇔ Preço < VI.
- LPA/VPA nulos ou ≤ 0: status `"N/A (LPA/VPA <= 0)"`, VI e margem nulos, multiplicador 1.00. Preço ausente ou ≤ 0: sem margem e sem bônus.
- Bônus só para ativos da Macro Classe `ACOES_BR` já elegíveis (regras do 4.1) com margem positiva. Demais casos usam 1.00.
- Score `S = defasagemRelativa × multiplicador` (escala 4) substitui a defasagem relativa na ordenação. Desempate: maior nota → maior margem de Graham (nulo = menor) → maior déficit absoluto → ticker A–Z.
- O bônus só reordena a fila: alocação por ativo continua `min(déficit, folga de teto, saldo)`.
- Multiplicador parametrizável em `simulate`, padrão 1.30, **mínimo 1.00** (1.00 desativa); nulo ou < 1.00 → `GpsValidationException`.
- A margem é sempre derivada de preço, LPA e VPA: remover `GpsPosition.grahamMarginPct` e adaptar o 4.1 e seus testes. LPA/VPA vêm do chamador (leitura de `eps`/`bvps` fica para a Story 4.4).

**Never:**
- Inflar alocação além de déficit ou teto; sugerir venda; depender de Spring/JPA/HTTP; ler cotações de provedores (Story 4.3).

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Margem positiva | ACOES_BR, LPA=6, VPA=40, Preço=45 | VI=73,48; margem=38,76%; 1.30x aplicado; `grahamBonusApplied=true` | N/A |
| Sem margem | LPA=1,5, VPA=4, Preço=50 | VI=11,62; margem negativa; 1.00x | N/A |
| Prejuízo / PL negativo | LPA ≤ 0 ou VPA ≤ 0 | `"N/A (LPA/VPA <= 0)"`, sem bônus | N/A |
| Fora de Ações BR | FIIS com LPA/VPA válidos | 1.00x | N/A |
| Inversão por bônus | A: defasagem 0,50 sem bônus; B: 0,40 com 1.30x (S=0,52) | B antes de A | N/A |
| Teto saturado com bônus | Folga < déficit | Aloca só a folga; resto transborda | N/A |
| Multiplicador inválido | nulo ou < 1.00 | — | `GpsValidationException` |

</frozen-after-approval>

## Code Map

- `common/graham/domain/{model/GrahamEvaluation,service/GrahamValuationEngine}.java` -- novos; avaliação imutável (status, VI, margem, margem positiva).
- `common/gps/domain/model/GpsPosition.java` -- remover `grahamMarginPct`, adicionar `lpa`, `vpa`.
- `common/gps/domain/model/ContributionGpsLine.java` -- adicionar `grahamBonusApplied`, `grahamMultiplier`, `intrinsicValue`, `grahamMarginPct`, `grahamStatus`, `priorityScore`.
- `common/gps/domain/service/ContributionGpsSimulator.java` -- ordenação (linhas 132–159) e `Candidate`; nova sobrecarga `simulate(amount, cerrado, positions, grahamMultiplier)`, a antiga usa 1.30.
- Testes em `backend/common/src/test/.../graham/` (novo) e `.../gps/domain/service/ContributionGpsSimulatorTest.java` (adaptar).
- `docs/workspace.dsl` -- incluir o componente se ainda não constar.

## Tasks & Acceptance

**Execution:**
- [x] `GrahamEvaluation.java` e `GrahamValuationEngine.java` -- criar -- VI, margem e status N/A.
- [x] `GrahamValuationEngineTest.java` -- criar -- fórmula, N/A, preço inválido, arredondamento.
- [x] `GpsPosition.java` e `ContributionGpsLine.java` -- ajustar campos -- explicabilidade Graham.
- [x] `ContributionGpsSimulator.java` -- integrar engine, score S, desempate, validação do multiplicador.
- [x] `ContributionGpsSimulatorTest.java` -- adaptar/expandir -- bônus, inversão, teto, N/A, desempate, multiplicador 1.00 e inválido.
- [x] `docs/workspace.dsl` -- verificar/atualizar componente.

**Acceptance Criteria:**
- Given Ação BR elegível com LPA>0, VPA>0 e Preço<VI, when simulada, then recebe a flag de margem positiva e o multiplicador sobre o score.
- Given ativo com bônus e teto saturado, when alocado, then nunca excede o Teto Máximo de Risco.
- Given LPA ou VPA ≤ 0, when avaliada, then registra `"N/A (LPA/VPA <= 0)"` e prioriza só pelo Cerrado.
- Given scores iguais, when ordenados, then segue nota → margem → déficit → ticker.

## Implementation Notes

### File List:
- `backend/common/src/main/java/afsdigital/grahamselect/common/graham/domain/model/GrahamEvaluation.java` (criado)
- `backend/common/src/main/java/afsdigital/grahamselect/common/graham/domain/service/GrahamValuationEngine.java` (criado)
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/model/GpsPosition.java` (alterado)
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/model/ContributionGpsLine.java` (alterado)
- `backend/common/src/main/java/afsdigital/grahamselect/common/gps/domain/service/ContributionGpsSimulator.java` (alterado)
- `backend/common/src/test/java/afsdigital/grahamselect/common/graham/domain/service/GrahamValuationEngineTest.java` (criado)
- `backend/common/src/test/java/afsdigital/grahamselect/common/gps/domain/service/ContributionGpsSimulatorTest.java` (alterado)
- `docs/workspace.dsl` (alterado)

## Spec Change Log

## Review Triage Log

- **patch** (medium): Em `GrahamValuationEngine.java`, quando LPA/VPA micro-positivos geram `viIntermediate == 0.0000`, a divisão da margem lança `ArithmeticException`. Corrigir com guarda de `viIntermediate.compareTo(BigDecimal.ZERO) == 0`.
- **patch** (medium): Em `GrahamValuationEngine.java`, inconsistência entre `viOutput` (escala 2) e `viIntermediate` (escala 4) na determinação de `hasPositiveMargin`. Unificar para que `hasPositiveMargin` seja estritamente coerente com `marginPct > 0`.
- **patch** (low): Em `ContributionGpsSimulator.java`, arredondamento prematuro de `grahamMultiplier` para escala 2 em vez de `INTERMEDIATE_SCALE` (4) causa perda de precisão intermediária e pode marcar bônus com multiplicador efetivo 1.00. Corrigir para escala 4.
- **false**: Em `ContributionGpsSimulator.java`, ordenação de margem nula vs negativa segue estritamente a cláusula congelada da especificação ("maior margem de Graham (nulo = menor)").
- **false**: Em `GrahamValuationEngine.java`, ausência de status descritivo para preço nulo/não-positivo é correta, pois a fórmula de VI é válida e status N/A é exclusivo para LPA/VPA <= 0.
- **false**: `GpsPosition.java` já utiliza `Locale.ROOT` na normalização de ticker.
- **false**: Sincronização de `sprint-status.yaml` para `review`/`done` ocorre nas etapas formais de conclusão do workflow.
- **false**: Omissão de `subClass` em `ContributionGpsLine` reflete a especificação aprovada e é escopo de stories posteriores.
- **false**: Validação de teto superior arbitrário para multiplicador não faz parte do PRD nem da especificação aprovada.
- **false**: Verificação de gaps de verificação retornou vazia (zero lacunas).

## Verification

**Commands:**
- `mvn clean test` (em `backend/`) -- expected: suíte completa verde, zero erros.
