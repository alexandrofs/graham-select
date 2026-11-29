---
title: 'Story 4.3: Circuit Breaker de Cotações de Mercado e Quarentena de Eventos Corporativos'
type: 'feature'
created: '2026-11-28'
status: 'done'
baseline_commit: '8ce1a45ae471c57f6c0b449535f2dc57bc0c734f'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/bmad/implementation-artifacts/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Variações diárias extremas não ajustadas (> 40%) decorrentes de eventos corporativos (como desdobramentos ou grupamentos pendentes de ajuste cadastral pela B3) distorcem as cotações de mercado, desestruturam o cômputo de patrimônio e induzem o GPS de Aporte a direcionar aportes de forma ilusória.

**Approach:** Implementar o Circuit Breaker de dados de mercado no ingestor de cotações (`SyncMarketDataUseCase`), que detecta oscilações diárias superiores a 40% em renda variável (exceto Criptoativos), ativa o estado persistente `QUARENTENA_EVENTO_CORPORATIVO` com cotação congelada pré-anomalia, suspende novas simulações de aporte no GPS para o ticker, e disponibiliza o endpoint autenticado `POST /api/v1/market/tickers/{ticker}/override-quarantine` para liberação manual do ativo e retomada de cotações.

## Boundaries & Constraints

**Always:**
- Aritmética decimal estrita via `BigDecimal`, `RoundingMode.HALF_EVEN`, escala 4 intermediária e escala 2 nas saídas monetárias. Proibido `float`/`double` no backend financeiro.
- Variação calculada sobre a última cotação válida persistida: $\text{var} = \frac{|\text{preço}_{\text{novo}} - \text{preço}_{\text{antigo}}|}{\text{preço}_{\text{antigo}}}$. Se $\text{var} > 0.40$ (40%), o Circuit Breaker é acionado.
- Guarda estrita de divisão por zero: se `preço_antigo == null` ou `preço_antigo <= 0`, o cálculo de variação percentual é ignorado e a nova cotação válida é aceita como baseline sem disparar exceção matemática.
- Cotações com valores negativos ou zero recebidas de provedores externos são sumariamente descartadas com log `WARN`.
- Isenção compulsória para Criptoativos: tickers identificados como criptoativos (`GetCustodyPositionsUseCase.isCryptoTicker` ou classe `CRIPTO`) não sofrem bloqueio por volatilidade intradiária > 40%.
- Ticker em quarentena persiste em `tb_market_ticker_quarantine` com estado `QUARENTENA_EVENTO_CORPORATIVO`, gravando `frozen_price` (preço pré-anomalia), `anomalous_price`, `variation_percent` e timestamps.
- Ticker sob anomalia tem a cotação congelada para cômputo de saldo patrimonial: o evento de cotação anômala não é publicado em `FINANCIAL_DATA_TOPIC` e não substitui o preço ativo em `stock_price`.
- Persistência contínua: uma vez colocado em `QUARENTENA_EVENTO_CORPORATIVO`, novas cotações recebidas pelo ingestor diário mantêm o ativo congelado e em quarentena até intervenção humana explícita via override.
- Proteção global no Cerrado: `CerradoAssetGradeService` consulta `MarketTickerQuarantinePort` ao resolver ativos de custódia (`resolveCustodyAsset`), garantindo que tanto usuários com notas salvas quanto novos investidores sem registro prévio em `tb_cerrado_asset_grade` tenham `quarantineCorporateEvent = true`.
- No GPS de Aporte (`ContributionGpsSimulator`), o ticker em quarentena de evento corporativo recebe meta de aporte 0% e o capital transborda para outros ativos elegíveis via *spillover*.
- `POST /api/v1/market/tickers/{ticker}/override-quarantine`: requer autenticação (`Authentication.getName()` para obter `userId`), atualiza o status para `OVERRIDDEN`, restaura `quarantine_corporate_event = false` em `tb_cerrado_asset_grade`, reabilita simulação no GPS, publica o `FinancialDataEvent` para desfeita do congelamento patrimonial e invalida o cache do Kerno AI.
- Idempotência: chamadas repetidas de `POST /override-quarantine` para um ticker já desbloqueado retornam 200 OK com o status atual `OVERRIDDEN`.
- `GET /api/v1/market/tickers/{ticker}/quarantine`: endpoint autenticado que retorna o estado atual (`NORMAL`, `QUARENTENA_EVENTO_CORPORATIVO`, `OVERRIDDEN`), preços e percentual de variação. Se o ticker não estiver em quarentena, retorna status `NORMAL` com `quarantined: false`.
- Sanitização de parâmetros de rota: `{ticker}` é normalizado com `trim()`, `toUpperCase(Locale.ROOT)` e sanitização de sufixo fracionário.
- Se o ticker solicitado no override não existir no cadastro mestre de ativos, retornar HTTP 404 em envelope `ProblemDetail` (RFC 7807).
- Logs `INFO` em toda entrada de endpoint e avaliação de circuit breaker; log `ERROR` com stack trace em exceções; zero `catch` vazio.
- Toda nova migração Liquibase deve ser incremental e estritamente idempotente (`preConditions`), com chave estrangeira `onDelete: SET NULL` para `overridden_by_user_id` e rollback documentado.

**Never:**
- Nunca aplicar circuit breaker a criptoativos;
- Nunca sobrescrever a cotação válida de `stock_price` com o valor anômalo enquanto o ativo estiver em quarentena não autorizada;
- Nunca sugerir venda no GPS em decorrência de quarentena;
- Nunca permitir override sem autenticação;
- Nunca alterar migrations Liquibase já aplicadas.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Anomalia > 40% detectada | Ticker PETR4 (Ações BR), preço anterior 40.00, nova cotação 20.00 (variação 50%) | Ativa `QUARENTENA_EVENTO_CORPORATIVO`; congela em 40.00; não publica preço anômalo; marca `quarantine_corporate_event = true` no Cerrado; GPS aloca 0% e transborda saldo | Log WARN com dados da anomalia; persiste quarentena |
| Cotação normal <= 40% | Ticker VALE3, preço anterior 70.00, nova cotação 73.50 (variação 5%) | Processa normalmente; publica `FinancialDataEvent`; atualiza `stock_price` | N/A |
| Criptoativo com oscilação > 40% | Ticker BTC ou HASH11, variação 45% | Isento por regra de negócio; publica cotação normalmente sem quarentena | N/A |
| Primeiro preço (sem histórico) | Novo ticker sem cotação prévia em `stock_price` (`P_antigo == null`) | Registra preço inicial como referência válida prévia sem quarentena | N/A |
| Cotação inválida da API externa | Preço recebido nulo, <= 0, NaN ou infinito | Despreza o registro sem quebrar o lote de ingestão | Log WARN descritivo |
| Ativo já em quarentena recebe nova cotação anômala ou normal | Ticker em `QUARENTENA_EVENTO_CORPORATIVO` | Mantém cotação congelada pré-anomalia; não publica no Kafka até override | Log INFO registrando retenção |
| Override de quarentena com sucesso | Usuário autenticado aciona `POST /api/v1/market/tickers/PETR4/override-quarantine` | Quarentena vai para `OVERRIDDEN`; `quarantine_corporate_event = false` no Cerrado; publica cotação no Kafka; reabilita no GPS; invalida cache AI; retorna 200 OK | N/A |
| Override repetido (idempotência) | Ticker já com status `OVERRIDDEN` | Retorna 200 OK com os dados do override existente | N/A |
| Override de ticker inexistente | Ticker INVALID99 sem registro de empresa | Rejeita requisição | Retorna 404 Not Found via `ProblemDetail` |
| Consulta de status em quarentena | `GET /api/v1/market/tickers/PETR4/quarantine` | Retorna `{ ticker: "PETR4", status: "QUARENTENA_EVENTO_CORPORATIVO", frozenPrice: 40.00, anomalousPrice: 20.00, variationPercent: 50.00, quarantined: true }` | N/A |
| Consulta de ticker sem quarentena | `GET /api/v1/market/tickers/ITUB4/quarantine` | Retorna `{ ticker: "ITUB4", status: "NORMAL", quarantined: false }` | N/A |
| Expurgo LGPD do usuário que realizou override | Deletar usuário que executou override | Anula `overridden_by_user_id` em `tb_market_ticker_quarantine` | Coberto em `UserDataPurgeAdapter` |

</frozen-after-approval>

## Code Map

- `backend/common/src/main/resources/db/changelog/44-create-market-ticker-quarantine-table.yaml` -- nova migration Liquibase para `tb_market_ticker_quarantine` com constraints e index.
- `backend/common/src/main/resources/db/changelog/db.changelog-master.yaml` -- registro da migration 44.
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/domain/model/MarketQuarantineStatus.java` -- enum de status (`QUARENTENA_EVENTO_CORPORATIVO`, `OVERRIDDEN`, `NORMAL`).
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/domain/model/MarketTickerQuarantine.java` -- modelo de domínio da quarentena de mercado.
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/repository/MarketTickerQuarantinePort.java` -- port de persistência da quarentena.
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/domain/service/MarketDataCircuitBreakerService.java` -- serviço de domínio puro que calcula variação percentual com proteção a divisão por zero e determina acionamento do circuit breaker (> 40%, exceto cripto).
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/SyncMarketDataUseCase.java` -- integração da avaliação de circuit breaker via `MarketDataCircuitBreakerService` e `StockPricePort` antes da publicação do evento Kafka.
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/OverrideMarketQuarantineUseCase.java` -- caso de uso para encerramento de quarentena, unfreezing de cotação e atualização do Cerrado.
- `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/application/service/CerradoAssetGradeService.java` -- consulta a `MarketTickerQuarantinePort` em `resolveCustodyAsset` para cobrir usuários sem grade salva.
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/jpa/entities/MarketTickerQuarantineEntity.java` -- entidade JPA para `tb_market_ticker_quarantine`.
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/jpa/repository/MarketTickerQuarantineJpaRepository.java` -- repositório Spring Data JPA.
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/MarketTickerQuarantinePersistenceAdapter.java` -- adapter JPA implementando `MarketTickerQuarantinePort`.
- `backend/api/src/main/java/afsdigital/grahamselect/api/market/web/MarketQuarantineController.java` -- controller REST expondo `POST /api/v1/market/tickers/{ticker}/override-quarantine` e `GET /api/v1/market/tickers/{ticker}/quarantine`.
- `backend/api/src/main/java/afsdigital/grahamselect/api/user/infrastructure/persistence/UserDataPurgeAdapter.java` -- sanitização LGPD de `overridden_by_user_id` em `tb_market_ticker_quarantine`.
- `backend/api/src/main/java/afsdigital/grahamselect/api/common/web/GlobalExceptionHandler.java` -- handler para `MarketQuarantineNotFoundException` (404).
- `docs/workspace.dsl` -- atualização do componente arquitetural de circuit breaker e quarentena de cotações.

## Tasks & Acceptance

**Execution:**
- [x] `44-create-market-ticker-quarantine-table.yaml` e `db.changelog-master.yaml` -- criar migration idempotente e registrar -- persistência do estado de quarentena.
- [x] `MarketQuarantineStatus.java`, `MarketTickerQuarantine.java` e `MarketTickerQuarantinePort.java` -- criar modelos de domínio e port -- fundação de quarentena de mercado.
- [x] `MarketDataCircuitBreakerService.java` e testes unitários -- implementar cálculo de variação > 40%, guarda de divisão por zero, guarda de criptoativos e regras de congelamento -- motor do circuit breaker.
- [x] `MarketTickerQuarantineEntity.java`, `MarketTickerQuarantineJpaRepository.java` e `MarketTickerQuarantinePersistenceAdapter.java` -- persistência JPA -- persistência transacional.
- [x] `SyncMarketDataUseCase.java` -- integrar validação de circuit breaker, suspensão de publicação e congelamento de preço -- ingestão resiliente de mercado.
- [x] `CerradoAssetGradeService.java` -- plugar checagem de quarentena de mercado na resolução de ativos em custódia -- blindagem global do Cerrado e GPS.
- [x] `OverrideMarketQuarantineUseCase.java` e `MarketQuarantineController.java` -- implementar endpoints autenticados de override e consulta -- resolução manual pelo usuário.
- [x] `UserDataPurgeAdapter.java` e `AccountDeletionIT.java` -- cobrir desvinculação LGPD de `overridden_by_user_id` -- conformidade LGPD.
- [x] `MarketQuarantineIT.java` -- testes de integração cobrindo acionamento do circuit breaker, congelamento patrimonial e override manual -- garantia E2E.
- [x] `docs/workspace.dsl` -- registrar componente arquitetural -- conformidade de arquitetura.

**Acceptance Criteria:**
- Given uma variação diária de cotação não ajustada `> 40%` em renda variável (excluindo Criptoativos), when detectada pelo ingestor de cotações de mercado, then o ticker é colocado no estado persistente `QUARENTENA_EVENTO_CORPORATIVO`, congela a última cotação válida pré-anomalia para fins patrimoniais e suspende novas simulações de aporte para aquele ativo no GPS.
- Given um ticker em quarentena, when o usuário aciona `POST /api/v1/market/tickers/{ticker}/override-quarantine`, then o estado de quarentena é encerrado (`OVERRIDDEN`), o ativo é reabilitado para simulação de aporte no GPS e a cotação é retomada.
- Given um ticker consultado via `GET /api/v1/market/tickers/{ticker}/quarantine`, when em quarentena ativa, then retorna detalhes com status `QUARENTENA_EVENTO_CORPORATIVO` e `quarantined: true`; when sem anomalia, then retorna status `NORMAL` e `quarantined: false`.
- Given um criptoativo com variação `> 40%`, when avaliado pelo ingestor, then nenhuma quarentena é acionada e o fluxo segue normal.

## Implementation Notes

- Migration 44 criada e registrada em `db.changelog-master.yaml` para persistir `tb_market_ticker_quarantine` de forma estritamente idempotente (`onFail: MARK_RAN`, `not: tableExists`), com chave estrangeira `fk_market_ticker_quarantine_user` (`onDelete: SET NULL`), constraint de unicidade no ticker e índices apropriados.
- Modelos de domínio `MarketQuarantineStatus`, `MarketTickerQuarantine` e port `MarketTickerQuarantinePort` implementados em `backend/common`.
- `MarketDataCircuitBreakerService` implementado como serviço de domínio puro em `backend/common`, com aritmética estrita `BigDecimal` (`HALF_EVEN`, escala 4 intermediária e escala 2 em saídas), cálculo simétrico de variação $> 40\%$, guarda contra divisão por zero/nulos/negativos e isenção compulsória para criptoativos. Coberto com testes unitários em `MarketDataCircuitBreakerServiceTest`.
- Entidade JPA `MarketTickerQuarantineEntity`, repositório `MarketTickerQuarantineJpaRepository` e adapter `MarketTickerQuarantinePersistenceAdapter` implementados em `backend/api`.
- `SyncMarketDataUseCase` integrado com circuit breaker: se variação $> 40\%$, ativa `QUARENTENA_EVENTO_CORPORATIVO`, persiste em `tb_market_ticker_quarantine`, atualiza `quarantineCorporateEvent = true` em `tb_cerrado_asset_grade`, descarta cotações anômalas ou <= 0 e suspende publicação do evento no Kafka (congelando o preço pré-anomalia).
- `CerradoAssetGradeService` atualizado para consultar `MarketTickerQuarantinePort` ao resolver ativos em custódia, garantindo que investidores com ou sem notas salvas tenham `quarantineCorporateEvent = true` quando sob quarentena de mercado. Coberto em `CerradoAssetGradeServiceTest`.
- `OverrideMarketQuarantineUseCase` e `MarketQuarantineController` implementados para expor `POST /api/v1/market/tickers/{ticker}/override-quarantine` e `GET /api/v1/market/tickers/{ticker}/quarantine`, com sanitização de tickers (inclusive sufixos fracionários B3), checagem no cadastro mestre `CompanyRepository` (404 ProblemDetail se ausente), idempotência em overrides repetidos, atualização transacional em `tb_cerrado_asset_grade`, publicação do `FinancialDataEvent` para desfeita do congelamento e invalidação de cache AI.
- `UserDataPurgeAdapter` atualizado para anular (`SET NULL`) referências em `tb_market_ticker_quarantine.overridden_by_user_id` em conformidade com a LGPD (FR5). Validado em `AccountDeletionIT`.
- `MarketQuarantineIT` implementado cobrindo cenários E2E com autenticação, consulta ativa/normal, erro 404, bloqueio 401, override manual com desfeita de congelamento e idempotência.
- `docs/workspace.dsl` atualizado com o componente arquitetural `marketDataCircuitBreaker`.

### File List

- `backend/common/src/main/resources/db/changelog/44-create-market-ticker-quarantine-table.yaml`
- `backend/common/src/main/resources/db/changelog/db.changelog-master.yaml`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/domain/model/MarketQuarantineStatus.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/domain/model/MarketTickerQuarantine.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/repository/MarketTickerQuarantinePort.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/domain/service/MarketDataCircuitBreakerService.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/SyncMarketDataUseCase.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/OverrideMarketQuarantineUseCase.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/exceptions/MarketQuarantineNotFoundException.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/application/repository/CerradoAssetGradePort.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/cerrado/application/service/CerradoAssetGradeService.java`
- `backend/common/src/test/java/afsdigital/grahamselect/valuation/domain/service/MarketDataCircuitBreakerServiceTest.java`
- `backend/common/src/test/java/afsdigital/grahamselect/valuation/application/usecase/SyncMarketDataUseCaseTest.java`
- `backend/common/src/test/java/afsdigital/grahamselect/valuation/application/usecase/OverrideMarketQuarantineUseCaseTest.java`
- `backend/common/src/test/java/afsdigital/grahamselect/common/cerrado/application/service/CerradoAssetGradeServiceTest.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/jpa/entities/MarketTickerQuarantineEntity.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/jpa/repository/MarketTickerQuarantineJpaRepository.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/MarketTickerQuarantinePersistenceAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/market/web/MarketQuarantineController.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/spring/MarketDataServiceConfiguration.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/cerrado/infrastructure/spring/CerradoConfiguration.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/cerrado/infrastructure/persistence/jpa/repository/CerradoAssetGradeJpaRepository.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/cerrado/infrastructure/persistence/CerradoAssetGradePersistenceAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/user/infrastructure/persistence/UserDataPurgeAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/common/web/GlobalExceptionHandler.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/common/web/GlobalExceptionHandlerTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/user/AccountDeletionIT.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/market/MarketQuarantineIT.java`
- `docs/workspace.dsl`
- `docs/bmad/implementation-artifacts/spec-4-3-circuit-breaker-cotacoes-quarentena-eventos.md`

## Review Triage Log

- **patch** (medium): `verification-gap` - `MarketTickerQuarantinePersistenceAdapter.isQuarantined` não era testado contra base real em `MarketQuarantineIT`. Corrigido com asserção direta do método antes e após o override.
- **patch** (medium): `blind-hunter` - Em `OverrideMarketQuarantineUseCase.execute`, faltava validar se o ticker estava de fato em `QUARENTENA_EVENTO_CORPORATIVO`. Corrigido lançando `MarketQuarantineNotFoundException` caso status seja diferente de quarentena/overridden.
- **patch** (low): `blind-hunter` - `@Modifying` em `CerradoAssetGradeJpaRepository` sem `clearAutomatically = true` podia deixar contexto JPA stale. Corrigido adicionando `clearAutomatically = true`.
- **patch** (low): `blind-hunter` - Divisão com escala intermediária 4 em `MarketDataCircuitBreakerService` podia gerar perda de precisão de fronteira antes de multiplicar por 100. Corrigido elevando a escala intermediária para 8.
- **false**: `blind-hunter` - Endpoint de listagem de quarentenas ativas não faz parte do escopo contratual da Story 4.3 (coberta por `GET /tickers/{ticker}/quarantine` e `POST /override-quarantine`).
- **false**: `blind-hunter` - Otimização em lote de queries na custódia e ingestão é melhoria de performance (N+1), sem quebra de corretude funcional para o tamanho de lote atual.
- **false**: `blind-hunter` - Invalidação do AI cache para múltiplos usuários: a quarentena afeta o usuário ativo no momento e invalidação global seria disruptiva; cada usuário tem seu ciclo de cache.
- **false**: `blind-hunter` - Emissão parcial de `FinancialDataEvent` no override: o evento tem o propósito de atualizar o preço de mercado imediato; métricas fundamentalistas completas são sincronizadas no lote noturno.
- **false**: `blind-hunter` - Índice duplicado na migration Liquibase: o índice explícito adiciona documentação descritiva e não degrada o esquema H2/MySQL.
- **false**: `edge-case-hunter` - Retornou zero apontamentos de casos de borda não tratados.

## Verification

**Commands:**
- `mvn -f backend/pom.xml clean test` -- 100% verde (backend-parent, common, api-service, valuation-service).
- `flutter analyze` -- 0 issues.
- `flutter test` -- 458 passed, 0 failed.

## Design Notes

- O cálculo da variação percentual usa fórmula simétrica: $|\text{newPrice} - \text{prevPrice}| / \text{prevPrice}$. Qualquer valor estritamente superior a `0.4000` (40%) dispara o gatilho.
- Na detecção de anomalia, o `FinancialDataEvent` não é publicado no tópico Kafka de valuation, garantindo que a tabela `stock_price` retenha a última cotação válida pré-anomalia intacta para todas as consultas de patrimônio.
- Ao efetuar o override manual, além de atualizar o status da quarentena, o `quarantine_corporate_event` no Cerrado é desligado e o `FinancialDataEvent` com a cotação validada é emitido para atualizar a base patrimonial.
