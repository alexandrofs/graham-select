# Epic 4 Context: GPS de Aporte Inteligente com Bônus de Graham e Resiliência

<!-- Compiled from planning artifacts. Edit freely. Regenerate with compile-epic-context if planning docs change. -->

## Goal

No dia do aporte mensal, o investidor informa o valor disponível em R$ e recebe em menos de 1 segundo a distribuição matemática simulada de onde alocar, priorizando as maiores defasagens sem sugerir venda, com cotas inteiras e transbordamento (spillover), bônus de Graham (1.30x) para ações descontadas, transparência matemática ("Por que estes ativos?") e proteção contra anomalias de mercado (circuit breaker).

## Stories

- Story 4.1: Motor Stateless do GPS de Aporte com Regra de Transbordamento (Spillover)
- Story 4.2: Integração da Margem de Segurança de Graham e Multiplicador de Prioridade
- Story 4.3: Circuit Breaker de Cotações de Mercado e Quarentena de Eventos Corporativos
- Story 4.4: API REST do GPS de Aporte com Explicabilidade Matemática e Auditoria CVM
- Story 4.5: Interface do GPS de Aporte: Calculadora, Cotas Inteiras e Acordeão de Transparência

## Requirements & Constraints

- O GPS nunca sugere venda de posições existentes; apenas distribui novos aportes.
- Motor estritamente stateless, em memória; simulações jamais são persistidas.
- Aritmética decimal estrita: `BigDecimal`, `RoundingMode.HALF_EVEN`, escala 4 em intermediários e 2 em saídas monetárias; proibido `float`/`double` no backend.
- Ativos cotados em bolsa (Ações BR, FIIs, ETFs, BDRs) são quantizados em cotas inteiras in-loop; o saldo residual transborda para o próximo ativo/classe elegível.
- Ativos com nota < 5 ou em quarentena de evento corporativo têm meta de aporte 0 (sem forçar venda). Teto Máximo de Risco por nota (8–10: 10%; 5–7: 6%) limita qualquer alocação, incluindo bônus de Graham.
- Saldo não alocado deve ser categorizado explicitamente (protegido por teto de risco, classe vazia, troco residual).
- Simulação < 1s (P95) para carteiras de até 100 ativos; resposta traz números de explicabilidade e disclaimer CVM (linguagem não-imperativa, apenas simulação matemática).
- Usuários Free pós-trial recebem agregação apenas por Macro Classe.

## Technical Decisions

- Motor `ContributionGpsSimulator` é serviço de domínio puro (sem Spring/JPA) em `backend/common` (pacote `domain/gps`), reaproveitando as metas efetivas, tetos e quarentenas de `CerradoAllocationEngine`.
- Entrada do motor aceita valor digitado ou provedor genérico de saldo livre mensal (`MonthlyFreeBalanceProvider`, fundação para o módulo Gastos).
- Desempate determinístico entre scores iguais: maior nota → maior margem de Graham → maior déficit monetário → ticker A–Z.
- Valor Intrínseco de Graham: `VI = sqrt(22.5 × LPA × VPA)`; LPA/VPA ≤ 0 resulta em "N/A (LPA/VPA <= 0)" sem bônus.
- Cotações vêm de provedor externo (D-0/D-1); anomalias > 40% (exceto cripto) colocam o ticker em `QUARENTENA_EVENTO_CORPORATIVO` persistente com cotação congelada.
- Endpoints: `POST /api/v1/gps/simulate`, `POST /api/v1/market/tickers/{ticker}/override-quarantine`; usuário via `Authentication.getName()`; erros no envelope `ApiErrorResponse`.

## UX & Interaction Patterns

- Aba 2 `/gps-aporte`: `InputCurrency`, cartões `ContributionGpsCard` com ticker/cotas/valor, selo de Margem Graham Positiva, acordeão `MathTransparencyAccordion`, `RiskCeilingSaturationCard` âmbar e `CvmRegulatoryFooter` permanente.

## Cross-Story Dependencies

- Depende do Epic 3 (metas efetivas, tetos, notas, flag `quarantineCorporateEvent`) e do Epic 2 (posições de custódia).
- 4.1 estabelece o motor; 4.2 adiciona o multiplicador de Graham sobre ele; 4.3 alimenta a quarentena consumida pelo GPS; 4.4 expõe tudo via REST; 4.5 é a UI; Epic 5 consome o plano de aporte.
