---
title: "Review (rubrica) — Architecture Spine Kerno: Gestão Operacional de Carteiras"
reviewed: docs/bmad/planning-artifacts/architecture/architecture-Kerno-2026-12-06/ARCHITECTURE-SPINE.md
decisions-log: docs/bmad/planning-artifacts/architecture/architecture-Kerno-2026-12-06/.memlog.md
parent: docs/bmad/planning-artifacts/architecture/architecture-graham-select-2026-11-21/ARCHITECTURE-SPINE.md
spec: docs/bmad/planning-artifacts/prds/prd-Kerno-2026-12-05/prd.md (+ addendum.md)
date: 2026-12-06
verdict: revisar antes de quebrar em épicos/histórias
---

# Review de rubrica — Spine Kerno: Gestão Operacional de Carteiras

## Veredito

**Revisar antes de quebrar em épicos.** O núcleo é forte: livro único + projeção por replay, dono por origem, tópicos por domínio com chave `userId`, `recalc_pending_from` e dry-run com o mesmo `CombinationReplayer` fecham as divergências centrais do PRD. Faltam, porém, quatro coisas que deixam histórias divergirem: (1) o envelope operacional (ambientes, Kafka real do cluster, alertas, rollout da migração `trades` → livro); (2) o destino dos cerca de 20 leitores e escritores brownfield de `trades`, inclusive Open Finance e IR; (3) a chave de evento como índice único, que não impede o caso mais importante (importado × automático) e quebra com `profile_id` nulo; (4) a concorrência entre escrita do `api` e replay do motor, mais o push duplicado no consumo broadcast.

## Placar da rubrica

| Critério | Resultado | Nota |
| --- | --- | --- |
| Fixa os pontos reais de divergência e não omite nenhum | Parcial | Omite leitores/escritores de `trades`, origem Open Finance, alertas, provisionamento Kafka, gatilho diário de cotas e agenda (`dividend_announcements` × `market_agenda`). |
| Cada Rule é aplicável e previne a divergência declarada | Parcial | AD-14 (chave de evento), AD-13 (zerar pendência), AD-11 (escritor de AUTOMATICO) e AD-20 (push no consumo broadcast) não previnem o que prometem. |
| Nada em Deferred permite divergência entre unidades | Parcial | "Nome final da tabela de cotações" e "esquema físico" deixam leitor (motor) e escritores (backfill, `MarketDataScheduler`) livres para divergir. |
| Tecnologia nomeada verificada e atual | Parcial | MySQL 8.0 EOL sinalizado; Kafka 3.7.0 não sinalizado (fora da janela de suporte); `firebase-admin` 9.12.0 marcado "confirmar no Maven Central"; `shedlock-provider-jdbc-template` 5.13.0 × `shedlock-spring` 7.12.0 no código. |
| Ratifica o brownfield (não contradiz) | Parcial | Ver seção "Verificação no código". |
| Cobre F1–F8 e NFR-1..7 | Quase | Lacunas: FR-1.11 (reavaliar duplicatas após desfazer), NFR-2 (prazo sem medição), NFR-5 (alerta sem canal), FR-7.1/7.2 (atualização diária da cota). |
| Não enfraquece AD do pai sem sinalizar | Quase | AD-2 alterado e sinalizado; a quarentena por evento corporativo do AD-2 pai (`quarantine_corporate_event`) some sem menção; AD-1 pai (escala 2 nas saídas) não é citado em AD-15. |
| Toda dimensão da altitude decidida, adiada ou em aberto | **Não** | Ambientes, provedor/infra Kafka, operação/alertas e rollout da migração não aparecem em nenhuma das três categorias. |

## Achados

### C1 — Crítico: envelope operacional ausente (ambientes, Kafka real, alertas, rollout)

A spine não decide, não adia nem deixa em aberto nenhuma das dimensões operacionais, e o cluster real contradiz premissas das ADs:

- **Kafka do cluster** (`helm/kafka/templates/deployment.yaml`, `values.yaml`): nó único, `KAFKA_AUTO_CREATE_TOPICS_ENABLE=true`, `KAFKA_NUM_PARTITIONS=1`, fator de replicação 1 e `persistence.enabled: false`. Consequências:
  - "partição por usuário" (AD-10/AD-12) vira **uma partição para todos**: o fan-out das 05h de todos os usuários fica na frente da `ImportacaoConfirmada` de quem está migrando (bloqueio na cabeça da fila contra NFR-1/SM-4), e o motor não escala horizontalmente.
  - Um restart do broker apaga as mensagens. O `ledger` vindo do `api` sobrevive graças a `recalc_pending_from` + varredor, mas o **fan-out de `market-events` → `ledger`** feito no `valuation-service` não grava pendência (AD-13 só obriga o `api`). Um evento de agenda perdido não volta, contra NFR-5 ("sem perder eventos").
- **Ambientes**: o `deploy.yml` publica direto em produção a cada push na `main`; não há staging. O AGENTS.md e o NFR-3 exigem "teste ponta a ponta antes do merge" em cálculo financeiro, e o SM-8 é critério de aceitação. A spine não diz onde isso roda.
- **Alertas**: "alerta ao time" aparece em AD-14 (CVM × Brapi) e AD-17 (fonte indisponível), sem canal. O memlog registra que não há stack de observabilidade. Cada história vai inventar o seu (log, e-mail, WhatsApp, admin).
- **NFR-1/NFR-2 sem medição operacional**: o NFR-1 é "medido" em `import_sessions`, mas ninguém é avisado quando estoura. Não há sinal de que a rotina das 05h e o replay de todos terminaram antes do pregão. O `lockAtMostFor = "15m"` do `CorporateEventsScheduler` atual também não foi revisto.

**Correção sugerida:** acrescentar uma AD "Envelope operacional" que fixe: (a) tópicos novos criados explicitamente (Helm/initContainer ou `NewTopic` beans), com N partições (ex.: 12) e retenção definidos, e decisão sobre `persistence` do Kafka; (b) o fan-out também grava `recalc_pending_from` (ou a agenda guarda o cursor "fan-out concluído" por evento) para que o varredor cubra `market-events`; (c) um único `TeamAlertPort` com um canal escolhido, usado por AD-14/17 e pelos estouros de NFR-1/NFR-2; (d) os ambientes: onde rodam o E2E e o SM-8 (local docker-compose, namespace de staging no OKE ou "Deferred com dono"); (e) a ordem de deploy e o rollout da migração (ver H1).

### H1 — Alto: `trades` aposentada sem plano para seus leitores e escritores brownfield (inclui Open Finance e IR)

A AD-9 diz que "nenhum código novo lê ou grava `trades`", mas não diz o que acontece com o código **existente**. Leitores e escritores de `TradePort`/`JpaTradeRepository`:

- Escritores: `SaveTradeUseCase` (via `KafkaTradeExtractedConsumer` **e** `SyncOpenFinanceConnectionUseCase`/`OpenFinanceSyncScheduler` às 06h), `CreateManualTradeUseCase`, `UpdateManualTradeUseCase`, `DeleteManualTradeUseCase`.
- Leitores: `GetCustodyPositionsUseCase` (usado por Cerrado, GPS, IA, alertas de proventos/rebalanceamento/Graham, `MarketDataCircuitBreakerService`, `UserCustodyTickerAdapter`, `PortfolioController`), `GetPortfolioSummaryUseCase`, `GetPortfolioEvolutionUseCase`, `GetTax*` (ganho de capital mensal, declaração de bens), `CustodyTickerRepositoryImpl`, `AdminTickerService`, `PortfolioSnapshotJpaAdapter` (no `valuation-service`).

Lacunas que deixam histórias divergirem:
- **Open Finance** é um terceiro escritor do livro sem `origin` (o enum só tem `MANUAL`/`IMPORTADO`/`AUTOMATICO`). Ele grava como `IMPORTADO` sem `import_session_id`? É desligado? A spine não diz.
- **B3 (AD-BROWNFIELD-2)** grava `IMPORTADO` sem `import_sessions`. Isso conflita com NFR-6 ("quando importado, a sessão de importação") e com o "desfazer" da AD-18.
- **IR / ganho de capital** (módulo `tax`): o addendum pede explicitamente "confirmar a funcionalidade existente e adequá-la à combinação". A spine não menciona o módulo. Ou ele passa a ler a projeção, ou é congelado/desligado.
- **`TradeSide.DIVIDENDO`** já existe em `trades`: a migração precisa decidir se essas linhas viram proventos `IMPORTADO`.
- **Mecânica da migração em changelog**: ela exige carteira padrão por usuário (criada no mesmo changelog?), corretora normalizada (a normalização da FR-1.8 é código Java, não SQL), `profile_id` nulo = titular (ver H2) e o primeiro replay de todos os usuários migrados (um changelog não publica no Kafka; precisa gravar `recalc_pending_from` para o varredor). Os dois módulos rodam o mesmo `db.changelog-master.yaml`, então a ordem de deploy importa: um `valuation-service` antigo com o schema novo, ou um `api` novo antes de o motor existir.

**Correção sugerida:** na AD-9, uma tabela "leitor/escritor brownfield → destino" (lê projeção `wallet_positions` / grava via comando no `ledger` / desligado neste ciclo). Acrescentar origem para Open Finance (ou declarar o sync desligado). Definir "linha importada sem sessão" para B3/Open Finance. Fixar a sequência de rollout: changelog cria as tabelas e migra; `recalc_pending_from = data mínima` por usuário; deploy do `valuation-service` antes do `api`; `trades` mantida só leitura por um release e removida depois.

### H2 — Alto: chave de evento como índice único não impede o caso principal e quebra com titular nulo

A AD-14 promete que "o banco impede duas linhas automáticas ou importadas com a mesma chave" via coluna gerada (ativo + tipo + data-com + carteira + CPF). Três furos:

1. **Importado × automático (SM-2 = zero)**: proventos importados do Kinvo não trazem data-com (FR-4.9 usa data de pagamento para eles). A chave gerada fica nula, ou é outra, e o índice não barra o automático equivalente. O caso que mais importa no PRD fica fora da garantia do banco.
2. **`profile_id` nulo**: em `trades` (changelog 29) `profile_id` é `nullable` e o titular da conta não tem linha em `family_profiles`. No MySQL, `CONCAT` com `NULL` dá `NULL`, e `NULL` não colide em índice único: todas as linhas do titular, o caso mais comum, ficam sem proteção. A convenção "CPF sempre via `profile_id`" não diz como o titular é representado.
3. **Eventos corporativos por CPF + corretora**: a AD-14 calcula o evento por CPF + corretora e redistribui entre carteiras. Se a mesma carteira tem o mesmo CPF em duas corretoras, saem duas linhas automáticas com a mesma chave (a corretora não está na chave) e o índice estoura no meio do replay. Não está dito se as linhas são agregadas por carteira.

**Correção sugerida:** definir na AD-14 (a) que o titular tem um `family_profiles` próprio (ou um sentinela não nulo) e que `profile_id` é `NOT NULL` no livro; (b) duas chaves explícitas, `event_key` (com data-com) e `payment_match_key` (com data de pagamento, para importados), e qual delas o replay usa para descartar o automático; (c) se a corretora entra na chave ou se a linha automática de evento é agregada por carteira + CPF.

### H3 — Alto: concorrência entre escrita do `api` e replay do motor não está fechada

- **AD-13**: "o motor zera o campo ao concluir o replay". Se o `api` grava `recalc_pending_from = D2` enquanto o motor processa D1, o motor zera e apaga a pendência D2. A UI mostra `recalculating: false` com a projeção velha, e, se o comando D2 se perder (C1), o varredor não o encontra. É preciso compare-and-set (geração/versão: o motor só zera se a geração lida no início ainda for a atual).
- **AD-11**: diz que o motor é o "único escritor de linhas AUTOMATICO", mas editar um automático (FR-6.3/FR-4.8) é o `api` reescrevendo valor e trava de uma linha AUTOMATICO. Corrida: o motor lê a linha destravada e decide apagá-la, o `api` trava e edita, o motor apaga. A Rule não diz qual lock vale: `SELECT … FOR UPDATE` no replay, versão otimista em `ledger_entries` ou `DELETE … WHERE user_edited = false` atômico.
- **Expurgo**: AD-21 faz o expurgo por CPF virar comando no `ledger`, mas não diz quem apaga as linhas `AUTOMATICO` (pela AD-11 só o motor poderia), nem como o expurgo síncrono atual (`purgeProfileData`, com guard `FOR UPDATE`, chamado por `AccountPurgeScheduler.purgeInactiveFamilyProfiles`) convive com isso. No expurgo de conta, um replay em andamento pode regravar a projeção depois do `DELETE`, porque o `PurgedSubjectPort` é consultado antes de processar, e não antes de gravar.

**Correção sugerida:** acrescentar à AD-13 a "geração de pendência" com CAS. Na AD-11, reescrever: "o `api` só altera linhas AUTOMATICO para ligar a trava e editar campos, sob versão otimista; o replay apaga apenas `WHERE user_edited = false AND version = lida`". Na AD-21, dizer quem apaga cada origem no expurgo por CPF e que o motor checa `PurgedSubjectPort` também na gravação (ou a gravação falha por FK/`user_ledger_state` ausente).

### H4 — Alto: push de evento corporativo disparado num consumo broadcast duplica por pod

A AD-12 faz o `api` consumir `portfolio` em **broadcast** (um consumer group por pod, como `user-data-purged`), e a AD-20 dispara o push de evento corporativo "ao consumir `PosicoesRecalculadas`". Com N pods, saem N pushes iguais. O seed já desenha "api (N pods)", e o broadcast só se justifica com mais de um pod.

**Correção sugerida:** separar os papéis. O broadcast entrega só SSE; o push sai de um consumer group compartilhado (`api-push`) no mesmo tópico, ou o motor grava uma linha `push_outbox` idempotente (chave de evento + usuário) que um único job ShedLock envia.

### M1 — Médio: Deferred e Structural Seed deixam tabelas compartilhadas sem nome nem forma

- **Cotações (AD-19)**: `stock_price` é chaveada por `company_id` (FK `company`), não por ticker, com `price DECIMAL(19,2)` e `id UUID` (o AGENTS.md exige `CHAR(36)`). FIIs, ETFs e BDRs podem nem ter `company`. Adiar "nome final da tabela de cotações" deixa o motor (leitor), o backfill e o `MarketDataScheduler` (20h, escritor) livres para divergir, e a escala 2 contradiz a AD-15 (19,4).
- **Agenda (AD-17)**: o ERD usa `market_agenda`, mas o código tem `dividend_announcements` (Brapi + CVM, `SyncCorporateEventsUseCase`). Fica em aberto se é renomeada, estendida ou substituída.
- **Atualização diária da cota (FR-7.1/7.2)**: só a reação a backfill está definida. Não está dito quem acrescenta a cota do dia quando o fechamento chega (o `MarketDataScheduler` publica algo? o motor tem cron?).

**Correção sugerida:** tirar de Deferred e decidir na AD-19: tabela `daily_quotes(ticker, quote_date, close NUMERIC(19,4))` (ou `stock_price` + coluna `ticker`), único escritor = rotina de cotações do `api`, que, ao gravar o fechamento do dia, publica `CotacoesAtualizadas` em `market-events` para o motor acrescentar as cotas. Na AD-17: "a agenda persistida é `dividend_announcements` estendida".

### M2 — Médio: quarentena por evento corporativo do pai desaparece sem registro

O AD-2 pai bloqueia aporte para `QUARENTENA_EVENTO_CORPORATIVO`, e o código implementa isso com `tb_cerrado_asset_grade.quarantine_corporate_event` (por usuário/ticker, lido em `CerradoAssetGradeService`), além da quarentena de preço `tb_market_ticker_quarantine`. A AD-16 só fala da segunda. Com F5 automatizando eventos, a flag por ativo perde o sentido, mas a spine precisa dizer: ela é removida, migrada para a carteira (junto com a nota), ou passa a ser ligada pelo motor durante o replay de evento? O mesmo vale para `graham_recommendations` (FR-3.4: escopo da carteira), não citado na AD-16.

**Correção sugerida:** uma linha na AD-16 e na tabela de herdados ("AD-2 pai: quarentena por evento corporativo → [destino]") e incluir `graham_recommendations` no rechaveamento por `wallet_id`.

### M3 — Médio: FR-1.11 (desfazer) exige reter linhas ignoradas, em tensão com o descarte do xlsx

Desfazer uma sessão "reavalia as importações posteriores que deixaram de importar linhas por duplicata com ela". Sem o arquivo (AD-18 o descarta), isso só funciona se as linhas ignoradas por duplicata ficarem persistidas (em `import_sessions` ou numa `import_skipped_rows`). Essa tabela também tem dado de usuário (NFR-7/AD-21). A AD-18 não diz isso.

**Correção sugerida:** AD-18: "linhas ignoradas por duplicata são guardadas normalizadas (sem o arquivo) em `import_skipped_rows`, apagadas quando a sessão de referência é desfeita ou expira; entram no expurgo".

### L1 — Baixo: versões e itens menores

- Kafka 3.7.0 está fora da janela de suporte do projeto Apache. Registrar em Deferred junto com o MySQL 8.4.
- `firebase-admin` 9.12.0 está "a confirmar"; o salto `firebase_core` 3 → 4 também força `firebase_auth` 5 → major nova. Vale uma linha de impacto na AD-20.
- No brownfield, `shedlock-provider-jdbc-template` 5.13.0 convive com `shedlock-spring` 7.12.0. O `valuation-service` não tem ShedLock: dizer em qual módulo roda o varredor da AD-13.
- `users.last_active_at` (AD-23) não existe hoje: é migration nova, a citar na AD-21 se contar como dado pessoal.
- Lembrar a atualização de `docs/workspace.dsl` (AGENTS.md) para os tópicos e o motor novos.
- A AD-16 acrescenta teto por nota e bloqueio N<5 sobre o algoritmo da FR-3.7, que no PRD não tem teto. Está sinalizado em relação ao pai, mas convém registrar a mudança também no PRD (ou num addendum) para o QA não reprovar contra o texto do FR-3.7.
- AD-1 pai (escala 2 nas saídas monetárias) não aparece na AD-15. Citar para não divergir entre o painel e o GPS.

## Verificação no código (spot-check)

| Item | Achado | Impacto na spine |
| --- | --- | --- |
| `trades` (changelogs 13, 29, 40) | `profile_id CHAR(36)` nulo; `TradeSide` {COMPRA, VENDA, DIVIDENDO}; único `uq_trade_deduplication` | H1, H2 |
| `GetCustodyPositionsUseCase` | PM on-read por ticker (sem carteira/CPF), reset ao zerar; ~15 consumidores | H1: precisa migrar para a projeção |
| `CorporateEventsScheduler` | cron padrão `0 0 21 * * MON-FRI` SP, `lockAtMostFor 15m`, sem calendário B3 | AD-17 muda para 05h (ok, mas é mudança, não ratificação); rever lock; o calendário B3 entra no job |
| `UserDataPurgeAdapter` | `purgeProfileData` síncrono apaga `trades` por `profile_id` | H3: conciliar com o expurgo via comando no `ledger` |
| `family_profiles` | `cpf_digits` em claro, `uq_family_profiles_master_cpf`; titular sem linha | Expurgo "em todas as contas" é viável por `cpf_digits`; H2 (titular nulo) |
| `stock_price` (changelog 04) | `company_id` FK, `price DECIMAL(19,2)`, `id UUID` | M1 |
| Cerrado (`CerradoAssetGrade`) | `DEFAULT_QUALITY_GRADE = 6`; `QUARANTINE_MAX_GRADE = 4`; `quarantine_corporate_event` | AD-16 ok sobre o default; M2 |
| Open Finance | `OpenFinanceSyncScheduler` (06h) → `SaveTradeUseCase` → `trades` | H1: escritor não previsto |
| Helm/Kafka | 1 partição, auto-create, sem persistência, RF 1; `replicaCount: 1` | C1, H4 |

## Cobertura PRD

- **F1:** AD-9/13/14/18/21. Lacuna em FR-1.11 (M3) e no B3 sem sessão (H1).
- **F2:** AD-9/11/21/22. Ok. FR-2.14 "em todas as contas" é viável por `cpf_digits` (vale explicitar).
- **F3:** AD-16. M2 (quarentena por evento, `graham_recommendations`).
- **F4/F5:** AD-10/11/14/17. H2 (chave), H3 (concorrência).
- **F6:** AD-9/11/13. Ok.
- **F7:** AD-10/15/19. M1 (cota diária, tabela de cotações).
- **F8:** AD-20. H4.
- **NFR-1:** AD-13/18, comprometido pela partição única (C1). **NFR-2:** sem medição/prazo (C1). **NFR-3:** AD-14/15. **NFR-4:** dedupe por `eventId` sem armazenamento definido (tabela? retenção?): baixo, mas cabe uma linha na AD-12. **NFR-5:** fan-out sem pendência e alerta sem canal (C1). **NFR-6:** B3/Open Finance sem sessão (H1). **NFR-7:** AD-18/21, mais as linhas ignoradas (M3).
