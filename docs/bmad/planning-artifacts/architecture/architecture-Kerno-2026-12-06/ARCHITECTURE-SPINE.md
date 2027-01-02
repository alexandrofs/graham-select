---
name: kerno-gestao-operacional-carteiras
type: architecture-spine
purpose: build-substrate
altitude: feature
paradigm: Hexagonal (Ports & Adapters) + livro de lançamentos com projeção reconstruída por replay assíncrono (Kafka como transporte, banco como verdade, partição por usuário)
scope: Kerno — Gestão Operacional de Carteiras (F1 Importação Kinvo, F2 Carteiras, F3 Metas/aporte por carteira, F4 Proventos, F5 Eventos corporativos, F6 Lançamentos, F7 Visão de carteiras, F8 Push nativo)
status: final
created: 2026-12-06
updated: 2026-12-31
binds: [F1, F2, F3, F4, F5, F6, F7, F8, NFR-1, NFR-2, NFR-3, NFR-4, NFR-5, NFR-6, NFR-7]
sources:
  - docs/bmad/planning-artifacts/prds/prd-Kerno-2026-12-05/prd.md
  - docs/bmad/planning-artifacts/prds/prd-Kerno-2026-12-05/addendum.md
  - docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/
  - docs/bmad/planning-artifacts/architecture/architecture-graham-select-2026-11-21/ARCHITECTURE-SPINE.md
companions:
  - docs/bmad/planning-artifacts/prds/prd-Kerno-2026-12-05/prd.md
---

# Architecture Spine — Kerno: Gestão Operacional de Carteiras

## Design Paradigm

Hexagonal herdado da spine pai, com um núcleo novo: **livro de lançamentos + projeção**. Todo fato financeiro é uma linha do livro. Posição, preço médio, ganho de capital, proventos automáticos e cota são **projeção**, reconstruída por um único motor de replay determinístico. O motor é acionado por comandos Kafka particionados por usuário. **O banco é a verdade durável; o Kafka é transporte**: todo comando deixa uma pendência no banco antes de ser publicado.

| Camada | Onde vive |
| --- | --- |
| Domínio puro (replay, rateio, eventos, cota/TWR, aporte, calendário) | `backend/common/.../<domínio>/domain` |
| Use cases e ports | `backend/common/.../<domínio>/application` |
| REST, importação, agenda de mercado, cotações, push, planos, SSE, expurgo | `backend/api` (adapters + `@Configuration`) |
| Motor de replay e fan-outs | `backend/valuation-service` |
| App | `frontend/lib/src/features/<feature>/{data,domain,presentation}` |

```mermaid
graph LR
  API["api<br/>REST · importação · agenda 05h · cotações · push · SSE"] -->|"comandos (key=users.id)"| LED[("ledger")]
  API -->|"outbox → agenda / cotações (key=asset_id)"| MKT[("market-events")]
  MKT --> FAN["valuation-service<br/>fan-out: grava pendência por usuário e confirma o outbox"]
  FAN --> LED
  LED --> MOT["valuation-service<br/>motor de replay"]
  MOT -->|"PosicoesRecalculadas (key=users.id)"| POR[("portfolio")]
  POR -->|"broadcast por pod: SSE"| API
  POR -->|"grupo compartilhado api-push"| API
  MOT --- DB[("MySQL: livro · pendências · projeção · cotas · agenda · cotações")]
  API --- DB
```

```mermaid
graph TD
  Adapters["Adapters (REST, JPA, Kafka, FCM, Brapi/CVM)"] --> UseCases["Use cases (common/application)"]
  UseCases --> Domain["Domínio puro (common/domain)"]
  ApiMod["backend/api"] --> Common["backend/common"]
  ValMod["backend/valuation-service"] --> Common
  ApiMod -. "só Kafka, nunca HTTP" .- ValMod
```

## Inherited Invariants

| Inherited | From parent | Binds here |
| --- | --- | --- |
| AD-BROWNFIELD-1 | spine Kerno 2.0 (2026-11-21) | Endpoints novos sob `/api/v1/*` com JWT; usuário via `Authentication.getName()` (`users.id`). |
| AD-BROWNFIELD-2 | spine Kerno 2.0 | Pipeline B3 (`file-uploaded` → `trade-extracted` + DLQ) permanece, mas grava no livro com origem `IMPORTADO` e sessão `B3` (AD-18). |
| AD-BROWNFIELD-3 | spine Kerno 2.0 | Tudo entra por changelogs 47+ incrementais e idempotentes. |
| AD-BROWNFIELD-4 / AD-8 | spine Kerno 2.0 | Credencial FCM, crons, tópicos, partições e limites de upload espelhados em `values.yaml`, `configmap.yaml`, `secret.yaml` e `deploy.yml`. |
| AD-BROWNFIELD-5 | spine Kerno 2.0 | Log `INFO` em todo endpoint e consumer novo, sem CPF/valores. |
| AD-BROWNFIELD-6 / AD-5 | spine Kerno 2.0 | Toda tabela nova com dado de usuário entra no expurgo (AD-21). |
| AD-1 | spine Kerno 2.0 | Sugestão de aporte segue stateless, `BigDecimal` `HALF_EVEN`, nunca persistida, com spillover. |
| AD-2 | spine Kerno 2.0 (emendada em 2026-12-06) | Cerrado por carteira, nota padrão 10, sem quarentena por evento corporativo; o teto por nota limita só o excedente redistribuído (primeiro dentro da classe, depois spillover da FR-3.7), nunca a meta do ativo; bloqueio N<5 e quarentena de cotação anômala (ajustada pelo evento da agenda) seguem. Detalhe local em AD-16. |
| AD-3, AD-4, AD-6 | spine Kerno 2.0 | Valem para as telas novas. Divergências entre esses ADs e a UX Kerno Terminal são tratadas fora desta spine. |

## Invariants & Rules

### AD-9 — Livro único de lançamentos

- **Binds:** F1, F2, F4, F5, F6, NFR-6
- **Prevents:** compra, provento e evento em tabelas paralelas; código legado lendo `trades` depois da troca; a mesma corretora ou o mesmo ativo gravados com identidades diferentes por fontes diferentes; troca de ticker duplicando proventos ou apagando histórico de cotação; leitores do mesmo dado com escopos opostos (carteira × usuário).
- **Rule:** Toda compra, venda, provento e evento corporativo é uma linha de `ledger_entries` com: `user_id` (`users.id`), `wallet_id` NOT NULL (todo lançamento pertence a **exatamente uma carteira e um CPF**, e uma carteira pode misturar CPFs e corretoras), `profile_id` NOT NULL, `broker_id`, `asset_id`, tipo de movimento, `origin` ∈ {`MANUAL`, `IMPORTADO`, `AUTOMATICO`}, `announcement_id` e `root_announcement_id` (AD-17; obrigatórios em `AUTOMATICO`), `origin_event_key` e `origin_payment_key` (AD-14), `user_edited`, `deleted_by_user`, `version`, `import_session_id` (obrigatório se `IMPORTADO`), datas (`trade_date`, `payment_date`, `com_date`) e valores líquidos. Provento e evento automáticos têm `broker_id`: uma linha por corretora. Editar preserva `origin` e liga `user_edited`.
  - **Uma carteira por posição na corretora:** a *posição na corretora* é CPF + corretora + ativo; não confundir com a combinação do PRD (carteira + CPF + ativo, unidade de PM, AD-14). Todas as linhas de uma posição na corretora ficam na mesma carteira; outro ativo da mesma corretora pode ficar em outra carteira. O vínculo fica em `broker_position_wallets` (`user_id`, `profile_id`, `broker_id`, `asset_id` → `wallet_id`, chave única nos quatro primeiros), escrita só pelo `api`, sob a AD-25, na mesma transação da escrita no livro, e lida pelo motor e pelo dry-run.
    - **Linha nova:** toda linha nova de uma posição na corretora com vínculo que prende (ver vínculo vazio) entra na carteira do vínculo: importações (Kinvo, B3, Open Finance), reinserção ao desfazer importação, provento e evento manuais e, no motor, os `AUTOMATICO`. Só a compra ou venda manual, em que o usuário escolhe a carteira, pode pedir outra; aí a resposta é 422 com a carteira atual. A prévia do Kinvo mostra a carteira do vínculo nas linhas afetadas, e a confirmação relê o vínculo sob a trava. Sem vínculo, ou com vínculo vazio, a escrita usa a carteira da linha e cria ou reaponta o vínculo para ela: a atribuição da FR-1.4 no Kinvo, a escolhida pelo usuário no manual e, em B3 e Open Finance, a carteira da sessão ou, sem ela, a carteira padrão. Consumidor Kafka nunca responde 422 por carteira.
    - **Vínculo vazio:** o vínculo não é apagado enquanto existir; ele só prende a carteira se a posição tiver linha `MANUAL` ou `IMPORTADO` visível. Num vínculo vazio (só lápides, `AUTOMATICO` ou nada), a escrita de qualquer fonte para outra carteira move a posição inteira para ela, pela regra abaixo, em vez de responder 422. Para a exclusão de carteira (FR-2.8), uma carteira só com vínculos vazios conta como vazia; ao excluí-la, essas posições, com as suas lápides e automáticos, passam para a carteira padrão.
    - **Mudar de carteira** (FR-6.3, FR-6.8): move todas as linhas da posição na corretora juntas, inclusive fatos de evento, `AUTOMATICO`, travados e lápides. O `api` reescreve `wallet_id` dessas linhas (exceção à AD-11) e o vínculo, e grava pendência para as duas carteiras a partir da data mais antiga da posição. As chaves de origem não mudam, porque não contêm a carteira (AD-14). Editar o CPF, a corretora ou o ativo de uma linha a leva para a carteira do vínculo da nova posição na corretora, ou cria esse vínculo com a carteira atual da linha.
    - **Fusão de corretoras e união de ativos:** o job por usuário resolve o vínculo antes de reescrever as linhas. Só o vínculo absorvido existe: ele é reapontado para a corretora ou o ativo sobrevivente. Existem os dois: vence o sobrevivente, salvo se ele for vazio e o absorvido não; o perdedor é apagado e, se as carteiras diferem, as linhas do perdedor vão para a carteira do vencedor. Nunca há posição dividida. O job grava o aviso `CARTEIRA_MOVIDA` quando moveu linhas; ele é um aviso do `api` (AD-11), resolvido pelo usuário.
    - **Plano gratuito (FR-2.11, AD-22):** uma posição na corretora com vínculo que prende numa carteira somente leitura continua lá, e nenhuma linha nova entra nela até o usuário reassinar ou excluir os lançamentos dela, **exceto venda** (de qualquer fonte), que é aceita na carteira do vínculo com a pré-validação normal (FR-2.12). Na escrita REST (compra, provento ou evento manual, edição que leve a linha para essa posição) a resposta é 422. Na importação (Kinvo, B3, Open Finance), a linha que não é venda não é gravada: fica em `import_session_rows` como não importada, com o motivo no relatório da FR-1.13, e o consumidor Kafka não a manda para a DLQ. Os `AUTOMATICO` continuam sendo gerados. **Venda retida junto:** se, numa sessão de importação, uma compra de uma posição na corretora foi recusada pelo plano, as vendas dessa posição que vêm depois dela na ordem canônica (AD-14), **na mesma sessão**, também são recusadas (motivo no relatório), para não consumir o lote antigo. Venda manual, ou de um arquivo sem compra recusada, continua aceita.
  - **Titular:** o CPF do titular é coletado antes do primeiro lançamento ou importação e antes de criar outra carteira além da padrão. Ele vira um `family_profiles` com `relationship = TITULAR`, e `cpf_digits` continua NOT NULL. Sem titular, essas escritas respondem 422.
    - `TITULAR` é um valor reservado: o cadastro de perfis não o aceita, e uma coluna gerada com índice único garante um titular por conta.
    - O titular não pode ser desvinculado nem apagado pelo CRUD de perfis. Só a exclusão de conta o remove.
  - **Carteira padrão:** "Minha carteira" (FR-2.7) nasce junto com `user_ledger_state` (AD-25): no changelog do livro para os usuários existentes e no `OAuth2UserProvisioningConverter` para os novos, sem exigir titular. É marcada por `wallets.is_default`, com unicidade por usuário numa coluna gerada, e não pode ser excluída.
  - **Dono do perfil:** um changelog novo cria `owner_user_id BIGINT`, com FK para `users.id`, preenchida por `JOIN users ON users.google_sub = family_profiles.master_user_id`. Perfis órfãos são apagados, e `master_user_id` é removida em seguida, no mesmo changelog, nesta ordem e em changesets separados com `preConditions` (`onFail: MARK_RAN`): derrubar `uq_family_profiles_master_cpf` e `idx_family_profiles_master_user` → criar a unicidade (`owner_user_id`, `cpf_digits`) e um índice em `cpf_digits` → só então remover a coluna (no MySQL, remover a coluna antes deixaria `UNIQUE(cpf_digits)` global). A coluna gerada do titular único usa `owner_user_id`. Um IT em MySQL grava o mesmo CPF em duas contas. `FamilyProfileController`, `UserDataPurgeAdapter` e `purgeProfileData` passam a usar `Authentication.getName()`, na mesma história do titular.
  - **Corretora:** `brokers` + `broker_aliases` (por CNPJ quando houver). Todo escritor (Kinvo, B3, Open Finance, manual) resolve a instituição só por `BrokerResolverPort` (`common`), numa transação própria e **antes** de pegar a trava da AD-25. Um alias desconhecido cria uma corretora `verified = false` e avisa o `TeamAlertPort`.
  - **Fusão de corretoras:** é uma exceção explícita à AD-11 e à imutabilidade das chaves de origem (AD-14), feita em duas etapas. Primeiro, uma transação global reaponta os aliases para a corretora sobrevivente, e o resolver passa a devolver só ela. Depois, um job percorre os usuários afetados, um por vez sob a AD-25. Ele apaga os `AUTOMATICO` não travados da corretora absorvida, reescreve `broker_id` das linhas cuja corretora atual é a absorvida e, em toda linha cujas chaves de origem contêm a corretora absorvida (inclusive travadas com corretora editada e lápides), troca só esse componente em `origin_event_key` e `origin_payment_key`, grava a pendência e enfileira o replay, que regera os automáticos. Linhas travadas não entram no índice único (AD-14), então a reescrita não colide; fatos de evento que passam a coincidir seguem a invariante de um fato aplicado por evento (AD-14).
  - **Ativo:** `asset_id` sempre referencia `assets` (id `CHAR(36)`). Renda variável tem uma linha global por ticker canônico, em maiúsculas e sem o sufixo `F` do fracionário. Ativo sem ticker (RF, previdência) tem uma linha com `owner_user_id`, visível só para o dono. A troca de ticker vira alias de ticker do ativo, com vigência (`valid_from`, `valid_to`), e não muda o `asset_id`. Todo escritor **e toda fonte externa** (importações, agenda, cotações) resolve ticker → `asset_id` só por `AssetResolverPort` (`common`), **na borda**, antes de reconciliar ou gravar. Fonte externa nunca cria ativo de renda variável, com duas exceções que o criam `verified = true`: a carga inicial e o upload do COTAHIST pelo admin (AD-19); um escritor de usuário com ticker desconhecido cria o ativo `verified = false` e avisa o `TeamAlertPort`. A troca de ticker é registrada pelo admin, e unir dois ativos segue o mesmo procedimento em duas etapas da fusão de corretoras; na etapa global, a união também funde `dividend_announcements` (o duplicado pela chave natural vira `SUBSTITUIDO`, apontando para a raiz sobrevivente), a presença por fonte e `market_price_daily` (em conflito de `asset_id` + data, vale o sobrevivente), e o job por usuário reescreve `asset_id`, `origin_event_key`, `origin_payment_key`, `root_announcement_id` e os pares de `ledger_matches` para o ativo e a raiz sobreviventes antes do replay; o mapeamento produto → ativo de cada usuário fica em `asset_aliases`.
  - **`assets` é tabela nova:** tem `macro_class` e `subtype`. Um changelog a carrega a partir de `company` e dos tickers já cotados (`company` segue com os fundamentos e ganha `asset_id`). O COTAHIST cria os tickers listados que faltam, classificados por uma única regra em `common`; o que a regra não reconhece fica sem classificação até o admin. Ativo global: só o admin corrige a classificação, e nenhuma carga ou upload sobrescreve a correção. Ativo `verified = false` nasce com a classificação da FR-1.6 ou a informada pelo usuário. Ativo com `owner_user_id`: o dono edita.
  Nenhuma tabela, chave ou mensagem nova é chaveada por ticker: `dividend_announcements`, `market_price_daily`, a chave de `market-events`, o fan-out e `ledger_pending` usam o `asset_id`, e o ticker de origem é só coluna informativa. As tabelas brownfield chaveadas por ticker ganham `asset_id` por changelog incremental.
  - **Aposentadoria de `trades`:** não há usuários em produção, então os dados atuais **não são migrados**. Ficam fora `trades`, `manual_trade_audits`, `b3_import_status` e as metas e recomendações por tag re-chaveadas pela AD-16. O livro nasce vazio; `trades` fica somente leitura e sai num changelog posterior. Não há job de migração, escrita dupla, flag nem verificação de paridade (rollout na AD-24). Destino de cada consumidor atual de `trades`:

| Hoje | Passa a |
| --- | --- |
| `Create/Update/DeleteManualTradeUseCase`, `ListManualTradesUseCase`, `SaveTradeUseCase` | escrever/ler o livro (`MANUAL`) |
| `KafkaTradeExtractedConsumer` (B3), `SyncOpenFinanceConnectionUseCase` | escrever `IMPORTADO` com sessão `B3` / `OPEN_FINANCE` |
| `GetCustodyPositionsUseCase`, `GetPortfolioSummaryUseCase`, `GetPortfolioEvolutionUseCase` | ler a projeção (`position_intervals` abertos, `wallet_quota_daily`, `wallet_monthly_summary`) |
| `GetTax*UseCase` (ganho de capital, declaração, anos) | continuam por **CPF + ativo** (somando carteiras e corretoras), como a Receita exige. São calculados no `api` na hora da consulta, pelo `CombinationReplayer` em modo fiscal sobre o livro, sem projeção persistida. A FR-2.13 vale só para não exibir o PM fiscal nas telas de carteira. |
| `PortfolioSnapshotJpaAdapter` → `GenerateGrahamRecommendationsUseCase` (`valuation-service`), Cerrado, GPS e a parte de rebalanceamento de `EvaluateRebalanceAndGoalAlertsUseCase` (compara com a meta por carteira, AD-16) | ler a projeção **por carteira** |
| `AiPortfolioSnapshotAssembler` (snapshot da IA) | ler a projeção do **usuário inteiro**, com a carteira como dimensão do snapshot |
| Metas financeiras (`EvaluateGoalHealthUseCase`, `SimulateGoalProjectionUseCase`, `CalculateGoalProjectionUseCase`, parte de metas de `EvaluateRebalanceAndGoalAlertsUseCase`) e demais leitores transitivos de `GetCustodyPositionsUseCase`/`GetPortfolioSummaryUseCase` (`GetDividendScheduleUseCase`, `NotifyDividendAlertsUseCase`, `EvaluateGrahamBuyZoneAlertsUseCase`, `UserCustodyTickerAdapter`) | ler a projeção **somando todas as carteiras** do usuário (escopo atual); alertas de dividendo e zona Graham deduplicam por `asset_id` |
| `CustodyTickerRepositoryImpl` (universo do `MarketDataScheduler` e da agenda), `AdminTickerService` | ler os tickers de `assets` presentes no livro |
| `manual_trade_audits` | aposentada: `version` e as travas do livro substituem a auditoria |
| `b3_import_status` | substituída por `import_sessions` com fonte `B3` (AD-18) |
| Alerta legado de anúncio (`DividendAlertPublisherPort` → `NotifyDividendAlertsUseCase`) | deduplica pelo anúncio raiz (AD-17): uma correção não gera novo alerta |

### AD-10 — Um único caminho de mutação: replay a partir de D

- **Binds:** F1, F4, F5, F6, F7, NFR-3, NFR-4
- **Prevents:** um fluxo ajusta posição direto e outro recalcula; replay parcial que deixa outras carteiras velhas; cota, painel e aporte valorizando RF e ativos sem cotação de jeitos diferentes.
- **Rule:** Só o motor grava a projeção (`position_intervals`, `event_applications`, `pending_fractions`, `wallet_quota_daily`, `wallet_monthly_summary`, `realized_gains` com o ganho de capital gerencial por venda e combinação) e as linhas `AUTOMATICO`, executando `CombinationReplayer` (domínio puro em `common`). A única exceção é o expurgo (AD-21), que apaga a projeção dos dados expurgados. A **unidade mínima de replay é (usuário, `asset_id`) em todas as carteiras e CPFs** do usuário. Quem escreve no livro registra em `ledger_pending` os ativos afetados **antes e depois** da mudança e a data D (AD-13). O comando Kafka só avisa o motor: o trabalho é sempre lido do banco, coalescido por usuário (união dos ativos, menor D por ativo). O replay é determinístico e idempotente.
  - **Posição no tempo:** a projeção de posição é `position_intervals` (carteira + CPF + corretora + ativo, `valid_from`, `valid_to`, quantidade, custo). A corretora é só uma dimensão de quantidade; o custo de cada intervalo é a quantidade × PM da combinação (carteira + CPF + ativo, AD-14). A posição atual é o intervalo aberto (`valid_to` nulo). O replay de (usuário, ativo) a partir de D fecha e regrava os intervalos desse ativo a partir de D.
  - **Cota e visão mensal:** na mesma transação, depois dos ativos, o motor recalcula, a partir do menor D, `wallet_quota_daily` (patrimônio, fluxos e cota por carteira e dia) e `wallet_monthly_summary` (saldo, renda e rentabilidade por carteira e mês) das carteiras afetadas. Nenhum outro ativo é reprocessado.
  - **Valorização por ativo e dia** (única regra, usada pela cota, pelo painel, pelo FR-1.12 e pela sugestão de aporte):
    - ativo com preço conhecido até o dia: intervalo × último fechamento em `market_price_daily` (marcado "sem cotação" se não for do próprio dia);
    - ativo com ticker e nenhum preço conhecido (cripto, internacional, antes da primeira cotação): valor = custo do intervalo, marcado "sem cotação";
    - ativo sem ticker (RF, previdência): valor contábil da FR-1.16 calculado pelo motor (aplicações + rendimentos que capitalizam − resgates − amortizações). Rendimento que capitaliza (subtipo do provento) muda o valor e não é renda nem fluxo externo; juros pagos em conta são renda.
    - `wallet_quota_daily` guarda o patrimônio total, mas a cota (TWR) exclui a parcela e os fluxos de RF (FR-7.2). A marca "sem cotação" é exposta por ativo e dia na leitura. Vetores de teste: compra de RF, cripto sem histórico, dia sem upload.
  - **Pendência só de cota:** uma cotação nova (fechamento do dia, upload do COTAHIST) não muda o livro. O fan-out grava em `ledger_pending` uma pendência do tipo `COTACAO` (sem `asset_id`, com a data), coalescida por usuário (coalescer só baixa o `from_date` e incrementa o `seq` da linha), que **não** incrementa `ledger_version` e não invalida replays em curso. O motor a processa recalculando só `wallet_quota_daily` e `wallet_monthly_summary` a partir da data, sem replay de ativos.
  - **Leituras históricas:** saldo mensal por ativo, CPF ou corretora sai de intervalos × fechamento do último dia útil do mês; renda, do livro; rentabilidade, da cota. Nenhuma leitura histórica dispara replay.

### AD-11 — Dono por origem

- **Binds:** F1, F4, F5, F6
- **Prevents:** `api` e `valuation-service` gravando as mesmas linhas; edição ou exclusão do usuário desfeita pelo replay; aviso resolvido reaberto a cada replay.
- **Rule:** O `api` é o único escritor de linhas `MANUAL` e `IMPORTADO` e das travas `user_edited` e `deleted_by_user` (inclusive ao editar ou excluir um `AUTOMATICO`, com versão otimista). O motor é o único escritor de linhas `AUTOMATICO` não travadas e só altera ou apaga com `WHERE user_edited = false AND version = ?`. `INSERT … ON DUPLICATE KEY UPDATE` incondicional é proibido. Uma escrita condicional que afeta 0 linhas aborta a transação inteira do replay, e a pendência continua.
  - **Linha travada:** nunca é tocada pelo motor. Ele também nunca cria um automático que case com uma linha travada por `origin_event_key` **ou** por `origin_payment_key` (AD-14), mesmo que a edição tenha mudado CPF, data ou corretora.
  - **Exclusão pelo usuário:** excluir um `AUTOMATICO` ou um `IMPORTADO`, de qualquer tipo e data, não apaga a linha. Ela vira uma lápide (`user_edited = true`, `deleted_by_user = true`), oculta em toda leitura e na projeção, que o motor respeita como linha travada e que a deduplicação da AD-18 conta. Só desfazer a importação e o expurgo apagam essas linhas.
  - **Exceções explícitas:** a mudança de carteira e a fusão de corretoras ou união de ativos (AD-9), em que o `api` reescreve linhas `AUTOMATICO`; a FR-4.7 (o motor substitui um `IMPORTADO` não travado por delete + insert na mesma transação, com a mesma guarda de `version` e `user_edited`) e o expurgo (AD-21).
  - **Avisos:** estados derivados (`INCONSISTENTE`, avisos de duplicata da rotina, "ajustado pela agenda" com valor anterior → novo) não são gravados na linha. Ficam em `ledger_notices`, com chave única (`user_id`, tipo, `subject_key`) e hash do conteúdo. O motor faz upsert dos seus tipos e apaga só os seus avisos que deixaram de valer. Só o `api` resolve um aviso, e um aviso resolvido não reabre enquanto o hash não mudar.

### AD-12 — Kafka: tópicos por domínio

- **Binds:** todos os fluxos assíncronos novos
- **Prevents:** proliferação de tópicos por evento; um mesmo usuário em duas partições; retentativa descartada como duplicata; mensagem de versão nova caindo na DLQ de um consumidor antigo.
- **Rule:** Tópicos **novos** são por domínio; os legados ficam como estão. Envelope: `{eventId, type, schemaVersion, occurredAt (UTC), userId?, payload}`, em que `userId` é sempre `users.id`. O payload carrega só IDs técnicos, nunca CPF, nome ou valores de usuário. Adapters legados traduzem `google_sub` na borda.
  - **Idempotência:** no tópico `ledger` ela vem da versão (AD-13), não do `eventId`. A deduplicação por `eventId` serve só para efeitos externos (push) e é registrada na mesma transação do efeito. Toda republicação (varredor, "Tentar de novo") gera um `eventId` novo.
  - **Compatibilidade:** consumidores ignoram campos desconhecidos e aceitam `schemaVersion` N e N+1. O produtor só passa a emitir N+1 depois que todos os consumidores estão no ar com N+1.
  - **Partições:** o número de partições de `ledger` e `portfolio` é fixo e declarado no Helm. Mudá-lo exige drenar os tópicos.

| Tópico | Chave | Produz | Consome |
| --- | --- | --- | --- |
| `ledger` | `users.id` | `api` (lançamento alterado, importação confirmada/desfeita, `CpfExpurgado`), fan-outs | motor |
| `market-events` | `asset_id` (vencimentos do dia: a data) | `api`, só a partir de `market_event_outbox` (AD-17): anunciado, corrigido, cancelado, vencimentos do dia; `CotacoesAtualizadas` | fan-out (`valuation-service`) |
| `portfolio` | `users.id` | motor (`PosicoesRecalculadas` com versão e causas acumuladas) | `api`: SSE em broadcast (um grupo por pod); push no grupo compartilhado `api-push` |

Cada tópico tem `<tópico>-dlq`, com dono definido: `ledger-dlq` → `api` marca `FAILED` (AD-13); `market-events-dlq` → `api` alerta via `TeamAlertPort`, e a linha continua não confirmada no outbox para o varredor (AD-17); `portfolio-dlq` → descarte com log `ERROR` (SSE e push não são fonte de verdade). Todo consumidor que grava dado de usuário segue a AD-25 (trava e tombstone).

### AD-13 — Pendência durável, versão e estado de recálculo

- **Binds:** F1, F6, F7, NFR-1, NFR-4, NFR-5
- **Prevents:** comando perdido num restart do broker; flag "recalculando" zerado antes da hora; replay falho invisível; replay em laço por versão que o próprio motor incrementa; pendência rebaixada ou coalescida perdida entre a leitura e a conclusão do motor.
- **Rule:** `user_ledger_state` (uma linha por usuário) guarda `ledger_version`, `projected_version` e `status` ∈ {`OK`, `PENDING`, `FAILED`}. A pendência fica em linhas `ledger_pending(id, user_id, kind, asset_id, from_date, version, seq, cause)`, nunca num campo serializado; `kind` ∈ {`ATIVO`, `COTACAO`} (AD-10); `cause` é o conjunto coalescido de origens ({`USUARIO`, `IMPORTACAO`, `AGENDA`, `COTACAO`, `FUSAO`, `EXPURGO`}) **daquela pendência** (usuário + ativo), levado por ativo em `PosicoesRecalculadas`. Só `ATIVO` participa da versão abaixo; `COTACAO` não mexe em `ledger_version`.
  - **Versão:** só as escritas do `api` e dos fan-outs incrementam `ledger_version` e inserem `ledger_pending`, **na mesma transação** e sob a trava da AD-25. O comando só é publicado após o commit. As escritas do motor (`AUTOMATICO`, avisos, projeção) não geram versão.
  - **Replay:** o motor lê a versão e as pendências e calcula sem trava. Depois abre uma única transação sob a AD-25 e grava projeção, automáticos, avisos e `projected_version` juntos, só se `ledger_version` ainda for a versão lida. Se não for, descarta o cálculo e recomeça. Na mesma transação, apaga **exatamente as linhas que leu**, por `id` com o `from_date` e o `seq` lidos; uma linha coalescida durante o cálculo não casa e continua para o próximo replay. Um IT de concorrência do motor cobre upload de COTAHIST no meio do replay.
  - **Donos por coluna:** `api` e fan-out escrevem `ledger_version`, `ledger_pending` (insert) e `PENDING`. O motor escreve `projected_version`, apaga as pendências processadas e marca `OK`. Sem pendência, o motor só iguala `projected_version` a `ledger_version` sob a trava. O consumidor de `ledger-dlq` (no `api`) marca `FAILED` sob a trava da AD-25, e só se `projected_version < ledger_version`.
  - **Recuperação:** um varredor (ShedLock, no `api`) republica pendências antigas. O app oferece "Tentar de novo" em `FAILED`, que também republica. Ambos usam `eventId` novo (AD-12).
  - **Leitura:** o save e o SSE devolvem a versão; leituras de projeção devolvem `recalculating` e `status`. O NFR-1 é medido de `confirmed_at` (ou do fim da sessão B3, AD-18) até `PosicoesRecalculadas` com a versão da confirmação.

### AD-14 — Regras do replay e chaves de evento

- **Binds:** FR-2.4, FR-2.12, FR-4.3..4.14, FR-5.2..5.7, FR-7.2, NFR-3, SM-2
- **Prevents:** prévia e motor com regras diferentes; duplicata entre importado e automático (inclusive em reimportação); ids de automáticos mudando a cada replay; dois proventos legítimos do mesmo ativo, tipo e data fundidos numa linha; efeito de evento com dois donos; lançamentos de um mesmo CPF + corretora + ativo em carteiras diferentes; IR e carteiras divergindo na quantidade; patrimônio saltando entre a data-com e a data-ex.
- **Rule:** `CombinationReplayer` é a única implementação das regras e é usado pelo motor (autoritativo) e pelo `api` em dry-run (prévia, pré-validação de venda, IR). Regras:
  - **Contrato do dry-run no `api`** (gerencial e fiscal): lê o livro, os `AUTOMATICO` já materializados, os fatos de evento e `ledger_matches`, e nunca persiste nem pareia. Só para quantidade, simula em memória os fatos de evento que o motor geraria, chamando **a mesma função de geração do motor** em `common` (corte da migração, janelas, data-ex ≤ hoje, grupo de evento e supressão), nunca uma regra própria; proventos não são simulados. Assim uma venda após um desdobramento, vinda da B3, do Open Finance ou de um lote, não é reprovada só porque o motor ainda não materializou o evento. A pré-validação de venda mede a posição da combinação na `trade_date` **e em toda data posterior** (nenhum intervalo futuro pode ficar negativo). Reprovada, responde 422; se `projected_version < ledger_version`, o 422 leva `recalculating = true` para o app pedir nova tentativa. Venda reprovada nunca é aceita. Em importação, a pré-validação é do conjunto da sessão (AD-18), e a venda reprovada não vira 422 nem DLQ: fica como recusada no relatório.
  - **Unidade de posição, PM e ganho:** a combinação do PRD, **carteira + CPF + ativo**. PM, ganho de capital gerencial e a pré-validação de venda (FR-2.12, AD-25) usam a combinação. A corretora é só uma dimensão de quantidade: guarda a quantidade por corretora em `position_intervals` e é a base dos cálculos que a exigem (eventos, frações, provento automático por corretora). Uma venda consome a quantidade da corretora da sua linha ao PM da combinação; se a combinação tem a quantidade mas essa corretora não (transferência de custódia), a venda passa na pré-validação, gera aviso `INCONSISTENTE` por corretora, e o replayer abate a falta, **no ponto da venda e em definitivo**, das corretoras com saldo positivo, da maior para a menor (desempate por `broker_id`); a corretora da venda fica em zero, e uma compra posterior nela soma a partir de zero, sem redistribuir o que já foi abatido (vetor obrigatório: compra 100 em A, venda 100 em B, compra 100 em B → A = 0, B = 100). `position_intervals` guarda a quantidade já compensada: nenhuma corretora fica negativa e a soma é o líquido da combinação. Proventos e eventos usam só essa quantidade, e nunca geram linha negativa nem acima do líquido.
  - **Mover também valida:** mudar de carteira (AD-9) e editar CPF, corretora ou ativo passam pela pré-validação nas combinações de origem e de destino, medida sobre o **estado final da operação inteira** (um lote move várias posições juntas); se alguma ficar negativa em qualquer data, responde 422 listando as posições na corretora do mesmo CPF + ativo que precisam ir junto. A fusão de corretoras e a união de ativos não passam por essa validação: o que sobrar sem saldo vira aviso `INCONSISTENTE`.
  - **Ordem canônica (total, única, em `common`):** data efetiva; no mesmo dia: aplicação de evento (data-ex) → compra → amortização e restituição → venda → `LEILAO_FRACAO`; empate por `created_at` e `id`. Replay, dry-run, IR e pré-validação usam essa ordem, e o saldo de uma venda é medido no ponto dela (depois das compras do dia). Vetores obrigatórios: day trade, compra na data-ex e amortização com venda no mesmo dia.
  - **Eventos corporativos: fato × aplicação.**
    - **Fato:** o evento é do ativo (anúncio, AD-17). No livro, cada efeito é **uma linha por carteira + CPF + corretora** com ativo, tipo, `com_date`, proporção e, quando houver, custo atribuído — **sem delta**. Como cada CPF + corretora + ativo vive numa única carteira (AD-9), a linha equivale ao cálculo da corretora; uma carteira com o ativo em dois CPFs recebe duas linhas. Dono: `api` para `MANUAL` e `IMPORTADO` (a carteira é sempre a do vínculo da posição na corretora, AD-9), motor para `AUTOMATICO` (um por carteira + CPF + corretora com posição no fim da data-com e anúncio raiz). Trava e lápide congelam só o fato.
    - **Um fato aplicado por grupo de evento:** o grupo é regra de seleção do replay, nunca chave persistida, sempre dentro de (CPF, corretora, `asset_id`, tipo, proporção):
      - fatos pareados formam o grupo do seu anúncio raiz (vários fatos podem casar com o mesmo anúncio);
      - um fato sem par entra no grupo do anúncio cuja data-com fica em [âncora − 30 dias corridos, âncora + 5 dias úteis B3], em que a âncora é a `com_date` declarada (manual) ou, sem ela, a data do extrato; com mais de um anúncio na janela, vale a data-com mais próxima da âncora (desempate por raiz);
      - os demais fatos sem par se agrupam em ordem de âncora e `id`: um fato entra no grupo aberto se a sua âncora está a até 30 dias corridos da âncora do primeiro fato do grupo; senão, abre outro.

      O replayer aplica **um único fato vivo por grupo**, com precedência travado > `MANUAL` > `IMPORTADO` > `AUTOMATICO` (desempate por `id`). Lápides não são fatos vivos: só impedem a geração de `AUTOMATICO` no grupo (AD-11) e nunca suprimem um `MANUAL` ou `IMPORTADO`. Os demais fatos do grupo (fusão de corretoras, manual depois de um importado igual) não se aplicam e geram aviso de duplicata.
    - **Aplicação:** o motor aplica a proporção do fato vivo sobre a posição **daquela carteira + CPF + corretora** e grava o resultado em `event_applications` (`user_id`, `profile_id`, linha do fato, delta de quantidade e de custo; uma por fato aplicado), recalculado a cada replay. Delta persistido em linha do livro é proibido. Não há rateio entre carteiras.
    - **Data efetiva:** quantidade e custo mudam em `position_intervals` na **data-ex** (primeiro dia útil B3 após a data-com, `B3CalendarPort`). Fato pareado em `ledger_matches` usa a data-ex do anúncio; sem par, a data-ex da `com_date` declarada ou, sem ela, a data do extrato, com aviso. A `com_date` define só quem tinha posição.
    - **Proporção:** fração reduzida novo/antigo (por exemplo, bonificação de 10% = 11/10; grupamento 10:1 = 1/10). Todo parser (Kinvo, agenda, manual) normaliza para essa forma antes de comparar.
  - **Fração de evento:** a fração que não forma ação inteira sai da quantidade **e do custo**. O custo proporcional (custo total × fração ÷ quantidade antes do arredondamento) vai para `pending_fractions` (`user_id`, `wallet_id`, `profile_id`, corretora, `asset_id`, data-ex, quantidade fracionária, custo), gravada só pelo motor. O lançamento manual do leilão (`LEILAO_FRACAO`, na carteira da posição na corretora, AD-9) consome, em ordem de data-ex (FIFO), as frações pendentes dessa posição na corretora com data-ex ≤ data do leilão, até a quantidade vendida. É uma venda contra o custo das frações consumidas; não reduz a quantidade inteira e não passa pela pré-validação de venda da FR-2.12. Sem fração pendente suficiente, a parte sem fração entra como ganho realizado com custo zero, com aviso `INCONSISTENTE`. A fração sem leilão lançado continua pendente.
  - **Modos:** o modo gerencial calcula por combinação e alimenta a projeção. O modo fiscal agrega por CPF + ativo, somando carteiras e corretoras, e alimenta os relatórios de IR:
    - aplica os mesmos fatos de evento, com a mesma função de aplicação e frações do gerencial, por carteira + CPF + corretora, e só depois agrega por CPF + ativo para PM e ganho;
    - segue o contrato do dry-run acima, com a mesma seleção de um fato vivo por grupo (lápides só suprimem automáticos, como no gerencial);
    - os endpoints de IR devolvem `recalculating` e `status` como as leituras de projeção (AD-13);
    - um teste de propriedade garante que a quantidade fiscal por CPF + ativo = Σ quantidades gerenciais das combinações, em qualquer data.
  - **Corte da migração:** por CPF, em `profile_migration_cutoff`. É o primeiro dia útil B3 depois da **última data coberta**, que é a data de movimento mais recente do arquivo (provisionados com data futura não contam), da primeira importação daquele CPF de uma fonte que traz proventos e eventos (Kinvo). A planilha B3 de negociações e o Open Finance não definem corte. CPF sem corte não tem limite inferior. A prévia mostra o corte calculado, e desfazer recalcula pela mesma regra.
    - Proventos automáticos nascem com data de pagamento ≥ corte.
    - Eventos automáticos nascem com data-com ≥ corte − 5 dias úteis B3. A janela cobre o evento com data-com antes do corte, mas creditado depois da cobertura do extrato. O casamento abaixo impede a reaplicação.
    - **Mudança de corte** (primeira sessão Kinvo depois de lançamentos existentes, ou desfazer dela): o `api` grava pendência para **todos** os ativos do CPF, com D = min(corte antigo, corte novo) − 5 dias úteis B3. Automáticos travados e lápides que ficam antes do novo corte não são tocados; o motor gera um aviso de possível duplicata com o histórico importado.
  - **Casamento de evento importado × anúncio:** um fato de evento importado (ou manual) casa com o anúncio do mesmo `asset_id`, tipo e proporção, na **mesma posição na corretora** (CPF + corretora), quando a data do extrato cai em [data-com, data-com + 5 dias úteis B3]. O par fica fixo em `ledger_matches` e suprime a `event_key` daquele anúncio raiz nessa posição na corretora. Um evento importado sem anúncio na janela bloqueia o automático do mesmo `asset_id`, CPF, corretora, tipo e proporção com data-com entre a data do extrato − 30 dias corridos e a data do extrato (crédito tardio, comum em grupamento com leilão), e gera um aviso.
  - **Anúncio:** todo provento ou evento automático nasce de um anúncio do ativo (`dividend_announcements.id`, AD-17). O motor gera, para provento e para evento, uma linha por carteira + CPF + corretora que tinha posição no fim da **data-com**. A linha guarda o anúncio vigente e o anúncio raiz da cadeia de correções. A data-com é a data canônica; o livro a guarda em `com_date`.
  - Duas colunas geradas **VIRTUAL**, calculadas dos valores correntes da linha:
    - `event_key` = `root_announcement_id` + CPF + corretora (a carteira decorre da posição na corretora, AD-9), para provento e evento (FR-4.9); nula sem anúncio. Usa o anúncio raiz para que uma correção (taxa, data de pagamento) atualize o mesmo automático, em vez de criar outro;
    - `payment_key` = ativo + tipo + data de pagamento + CPF + corretora, **só para proventos** de qualquer origem. Eventos corporativos não têm `payment_key`.
  - `origin_event_key` e `origin_payment_key`: cópias da `event_key` e da `payment_key` gravadas na criação da linha e **imutáveis** depois, mesmo que a linha seja editada. As únicas exceções são a fusão de corretoras e a união de ativos (AD-9). O upsert do motor usa `origin_event_key`. O índice único fica numa coluna gerada que vale `origin_event_key` só em `AUTOMATICO` não travado, e nula nos demais. A `payment_key` não tem índice único, porque vários proventos legítimos podem compartilhá-la.
  - **Casamento de linha sem anúncio × anúncio:** vale para importado ou manual, que não trazem data-com. Por grupo de `payment_key`, N linhas sem anúncio e M anúncios elegíveis formam min(N, M) pares (um anúncio é **elegível enquanto não tiver par** em `ledger_matches`, mesmo que já tenha `AUTOMATICO` materializado), pareados pelo valor líquido mais próximo (desempate por `root_announcement_id`). Um par formado é estável: fica em `ledger_matches(ledger_entry_id, root_announcement_id)`, escrita só pelo motor, e só é desfeito quando uma das pontas deixa de existir. O replay pareia apenas o que ainda está sem par.
    - Cada par é o mesmo provento. **Só é substituível** o `IMPORTADO` visível, não travado, com par em `ledger_matches` e `payment_date` ≥ corte do CPF (FR-4.5, FR-4.7); antes do corte o importado nunca é reescrito. Nunca ficam os dois: se o anúncio já tem `AUTOMATICO` não travado, a substituição o preserva (mesmo id) e apaga o importado, ou, quando vale o importado, apaga o automático. Com o automático travado, ficam os dois e o motor gera aviso de possível duplicata.
    - Anúncios que sobram geram automático. Se o grupo tinha linha sem anúncio, também geram aviso de possível duplicata (FR-4.12).
  - **Supressão:** um automático não é gerado se casa com uma linha travada ou lápide (AD-11), seja por `origin_event_key` igual (mesmo anúncio raiz e posição na corretora), seja por par registrado em `ledger_matches`.
  - Toda parte das chaves é NOT NULL quando a chave se aplica. A expressão canônica de cada chave fica num só lugar em `common`, com teste de igualdade entre Java e a coluna gerada no MySQL.
  - O automático tem identidade estável: o replay faz upsert condicional (AD-11) por `origin_event_key` e preserva o id.
  - O provento automático só materializa com data de pagamento ≤ hoje. O evento corporativo automático materializa na data-ex (primeiro dia útil B3 após a data-com) ≤ hoje.
  - Venda acima da posição detectada no replay gera aviso `INCONSISTENTE` em `ledger_notices`.
  - As fontes da agenda e sua reconciliação estão na AD-17.
  - As chaves são cobertas por teste de integração em MySQL (Testcontainers), não em H2.

### AD-15 — Precisão, tempo e calendário

- **Binds:** F4, F5, F7, F8, NFR-2, NFR-3
- **Prevents:** D+1, "dia útil" e "semana" calculados de jeitos diferentes; arredondamento divergente.
- **Rule:** `BigDecimal` com `HALF_EVEN`, nas escalas:
  - valor monetário de um lançamento: `NUMERIC(19,4)`; provento por posição na corretora (uma linha) = quantidade × valor por ação, arredondado a centavos uma única vez;
  - quantidade e custo total acumulado, e os deltas de `event_applications`: `NUMERIC(24,8)`. O PM nunca é persistido: é derivado na leitura (custo ÷ quantidade);
  - valor por ação de provento: `NUMERIC(24,10)`;
  - proporção de evento: par de inteiros numerador/denominador, nunca um decimal;
  - cota e rentabilidade: `NUMERIC(24,10)`; patrimônio e fluxos de `wallet_quota_daily` e `wallet_monthly_summary`: `NUMERIC(19,4)`.
  - Na agenda, um changelog incremental amplia `dividend_announcements.rate` e `net_value` para `NUMERIC(24,10)` e cria `ratio_num`, `ratio_den` e o custo atribuído (`NUMERIC(24,8)`) de bonificação.
  - **Determinismo:** o replayer arredonda só nos mesmos pontos (por lançamento, na escala persistida), de modo que o estado persistido é igual ao estado em memória. Um teste de propriedade garante que o replay do zero é igual ao replay a partir de qualquer D, com `ledger_matches`, lápides e travas fixados como entrada. Igualdade de valores em chaves e deduplicação usa `compareTo`, nunca `equals` com escala.
  - Entradas não finitas são rejeitadas; divisão por zero vira estado explícito. Datas de negócio são `LocalDate` no calendário B3 (`America/Sao_Paulo`); timestamps em UTC. `B3CalendarPort` (`common`) é a única fonte de dia útil e D+1. O app Dart só exibe resultados do livro; nunca recalcula replay, PM ou TWR.

### AD-16 — Cerrado e metas por carteira

- **Binds:** F3, FR-2.6
- **Prevents:** a tela do Cerrado e a sugestão de aporte usando metas e notas diferentes para a mesma carteira.
- **Rule:** Preferências do Cerrado, metas por macroclasse, notas por ativo e `graham_recommendations` são chaveadas por `wallet_id`. O mesmo ativo pode ter notas diferentes em carteiras diferentes. Metas por tag deixam de existir. Nota padrão **10** (substitui o 6 do pai AD-2 e `DEFAULT_QUALITY_GRADE`). A sugestão de aporte aplica a FR-3.7 e, por cima dela, o bloqueio N<5, o filtro Graham e a quarentena de cotação anômala (AD-19), com o excedente em spillover.
  - **Teto por nota:** a meta de cada ativo, vinda das notas, nunca é cortada. O teto (8–10: 10%; 5–7: 6%; isenções do pai) só limita quanto excedente redistribuído um ativo pode receber: a posição final de um ativo que recebe excedente fica ≤ max(meta, teto) × P', em que P' é o patrimônio da carteira depois do aporte.
  - **Ordem do excedente:** o valor que um ativo não pode receber (bloqueado, mal avaliado ou em quarentena) vai primeiro aos demais ativos elegíveis **da mesma classe**, até max(meta, teto) da posição final de cada um, por nota. O que não couber segue o spillover da FR-3.7 para a próxima classe, até a meta dela. O que ainda sobrar aparece na sugestão como valor sem destino, nunca é descartado em silêncio.
  - **N<5:** a meta 0 do ativo bloqueado não é corte de meta. A nota dele sai do denominador das notas da classe, e a meta da classe se divide entre os demais.
  - **Casos de teste obrigatórios:**
    - Carteira pequena: 3 ativos em Ações BR (meta 60%, nota 10, meta de 20% cada, teto 10%) e RF (meta 40%). Patrimônio de R$ 80 mil (R$ 18 mil em cada ação, R$ 26 mil em RF), aporte de R$ 20 mil, P' = R$ 100 mil, com A3 mal avaliado. A1 e A2 recebem R$ 2 mil cada e chegam a 20% = max(20%, 10%), sem espaço para excedente. Os R$ 2 mil de A3 vão para RF, que recebe R$ 14 mil até a meta de R$ 40 mil. Sobram R$ 2 mil sem destino.
    - Classe com 10 ações nota 10 (meta de 6% cada, teto 10%): o excedente de um ativo bloqueado vai aos outros 9, até 10% de P' cada, antes de passar à próxima classe.
  - O `CerradoAllocationEngine` muda junto (hoje corta o alvo em `min(ceiling, metaC)`), na mesma história do GPS, para que tela do Cerrado e sugestão usem a mesma regra. A quarentena por evento corporativo do pai deixa de existir.

### AD-17 — Agenda de mercado

- **Binds:** FR-4.3, FR-4.14, FR-5.1, NFR-2, NFR-5
- **Prevents:** duas rotinas consultando a agenda; eventos e pagamentos perdidos quando a fonte, o publicador ou o broker cai; parcelas fundidas num anúncio; o mesmo provento em dois anúncios por fontes com precisões diferentes; troca de ticker cancelando e recriando anúncios.
- **Rule:** Uma única rotina no `api` (`CorporateEventsScheduler`, ShedLock), às **05h `America/Sao_Paulo` em dia útil B3** (hoje 21h; o cron muda e é espelhado no Helm):
  - sincroniza as fontes de proventos e eventos em `dividend_announcements`, estendida para GRUPAMENTO, AMORTIZACAO e RESTITUICAO_CAPITAL;
  - grava em `market_event_outbox`, **na mesma transação** da mudança, uma linha por anúncio alterado (anunciado, corrigido, cancelado) e uma por **vencimentos do dia** (proventos com data de pagamento = D e eventos com data-ex = D), montada a partir de `dividend_announcements` local, sem depender da saúde das fontes. Os vencimentos geram uma linha para cada dia útil B3 desde o último dia já gravado (cursor na própria tabela), então uma rodada perdida é recuperada na seguinte. O fechamento do dia e o upload do COTAHIST gravam no outbox a linha de `CotacoesAtualizadas` (AD-19);
  - um publicador envia o outbox a `market-events` depois do commit. O fan-out percorre os usuários em ordem crescente de `user_id`, uma transação por usuário (AD-25, `user_ledger_state` antes da linha do outbox), e na mesma transação grava as pendências e avança o cursor `fanout_last_user_id` da linha; ao terminar, marca `fanned_out_at`. Uma reexecução continua do cursor, sem tocar de novo quem já foi atendido.
  - **Varredor:** republica só linhas sem progresso há mais de X minutos (Helm). Depois de 3 tentativas, a linha passa a `FALHOU`, gera um único alerta no `TeamAlertPort` e sai do varredor até a ação do time. Donos por coluna: o `api` escreve tentativas e estado; o `valuation-service` escreve o cursor e `fanned_out_at`.

  **Fontes:** a CVM é a fonte-alvo. O `CvmOfficialCrawlerAdapter` atual não tem prova de funcionar (rota não documentada, só HTML sintético, um `rate` decimal, sem proporção, custo atribuído nem grupamento). Por isso, **antes** de remover qualquer fonte, um spike com fixture real avalia, nesta ordem: IPE "Aviso aos Acionistas" da CVM (exige extração de PDF), informe mensal estruturado de FII, `/api/v2/stocks/dividends` da Brapi (eventos em ações) e dados licenciados de eventos da B3. Critério de saída, antes do início do épico F5: uma fonte que cubra proventos de ações, rendimentos de FII, proporção, custo atribuído e grupamento. Até lá, a Brapi segue como fonte secundária de proventos, registrada em `announcement_source_presence` como qualquer fonte. Se nenhuma candidata cobrir eventos com proporção, **eventos automáticos ficam fora deste ciclo**: eventos entram só como importado ou manual (FR-5.6), com aviso de "evento não acompanhado pela agenda", e proventos seguem pela Brapi. Só depois de um spike aprovado o `BrapiCorporateEventsAdapter` e a fusão do `CompositeCorporateEventsCrawler` saem.

  **Identidade e reconciliação do anúncio:** o anúncio pertence ao ativo, e sua identidade é o `id` interno. As fontes não trazem ID estável. Cada adapter resolve o ticker para `asset_id` na borda (AD-9), e a unicidade passa a ser (`asset_id`, data-com, tipo, data de pagamento, taxa normalizada) para provento e (`asset_id`, data-com, tipo, proporção) para evento, só entre anúncios vigentes (coluna gerada nula em `SUBSTITUIDO` e `CANCELADO`). Parcelas com a mesma data-com e taxa e datas de pagamento diferentes são anúncios distintos. O changelog derruba `uq_dividend_announcements_ticker_com_type_rate` antes de criar a nova unicidade, em changesets com `preConditions`.
  - **Mesmo anúncio entre fontes:** casa por (`asset_id`, data-com, tipo, taxa igual por `compareTo` depois de `HALF_EVEN` em 8 casas, ou proporção). A data de pagamento só desempata quando há mais de um candidato (parcelas); data nula ou divergente liga ao mesmo anúncio. Em qualquer divergência (taxa fora da tolerância, data de pagamento), nunca nasce um segundo anúncio: prevalece a fonte de maior prioridade (CVM > Brapi), e a divergência vira alerta no `TeamAlertPort`. A fusão por `BigDecimal.equals` do `CompositeCorporateEventsCrawler` sai.
  - **Presença por fonte:** cada fonte que devolve um anúncio é registrada em `announcement_source_presence(announcement_id, source, last_seen_at, missing_streak)`.
  - **Sync saudável:** o port de crawler devolve, por fonte e ativo, os anúncios **e** se a consulta foi saudável, com teste do contrato. Falha de fonte ou de ativo nunca conta como "sumiu" e nunca é engolida em silêncio (o adapter atual faz `catch` → log e segue). Uma consulta vazia de um ativo cuja cotação também falhou é sync não saudável (sinal de ticker trocado e ainda não registrado).
  - **Correção:** num sync saudável, por fonte e ativo, os anúncios que sumiram e os que surgiram dentro da janela da fonte são pareados pela menor distância (data-com, depois data de pagamento, depois taxa ou proporção; desempate por `id`). Isso também cobre a correção de data-com e de tipo. Cada par é uma correção: o novo grava `supersedes_id` e herda o anúncio raiz, e o antigo passa a `SUBSTITUIDO`. Um anúncio que surge sem par é novo.
  - **Cancelamento:** um anúncio que sumiu sem par passa a `CANCELADO` só quando todas as fontes que o registravam o perderam por 2 syncs saudáveis seguidos, e só com a data-com ainda dentro da janela das fontes. Com o pagamento já passado, nunca é cancelado automaticamente: vira alerta no `TeamAlertPort`.
  - O anúncio raiz é o primeiro da cadeia de `supersedes_id`.

  O fan-out de corrigido/cancelado alcança os usuários com linha automática daquele anúncio, quem tinha intervalo aberto do ativo na data-com (consultado em `position_intervals`) e quem tem `ledger_pending` do `asset_id` ainda não processada. O motor atualiza os automáticos não travados para o anúncio novo, preservando o id (mesmo anúncio raiz). Um automático travado não é tocado e recebe o aviso "ajustado pela agenda" (AD-11). Com a fonte indisponível, a rotina avisa via `TeamAlertPort` e tenta de novo no próximo ciclo; os pagamentos do dia saem mesmo assim, da tabela local. O motor nunca chama fontes externas.

### AD-18 — Importação

- **Binds:** F1, NFR-1, NFR-7, NFR-6
- **Prevents:** importação calculando posição por um caminho próprio; estado de prévia preso a um pod; xlsx retido; motor gravando `IMPORTADO` ao desfazer; linhas B3 em voo reinseridas numa sessão já desfeita; execuções iguais legítimas do mesmo arquivo descartadas como duplicata; venda recusada porque chegou antes da compra; reentrega duplicando posição; edição seguida de reimportação duplicando; sessão presa em `RECEBENDO`.
- **Rule:** Toda importação é uma `import_sessions` com fonte ∈ {`KINVO`, `B3`, `OPEN_FINANCE`} e estado `RECEBENDO` → `CONCLUIDA` → `DESFEITA`.
  - **Kinvo:** upload e parse síncronos no `api`, com limite de tamanho, tipo e descompressão (proteção contra zip bomb) e nome sanitizado com `Paths.get(filename).getFileName()`. As linhas parseadas ficam em `import_session_rows`, cada uma com o `profile_id` resolvido (FK para `family_profiles`). O xlsx é descartado logo após o parse. A confirmação roda sob a trava da AD-25, grava as linhas `IMPORTADO`, passa a sessão para `CONCLUIDA` e publica `ImportacaoConfirmada`.
  - **Todas as fontes, receber e depois aplicar:** nenhuma fonte grava no livro linha a linha. Cada linha vai primeiro para `import_session_rows`, com chave única (`import_session_id`, `row_no`) e `outcome` ∈ {`PENDENTE`, `GRAVADA`, `DUPLICADA`, `RECUSADA` com motivo, `NAO_RECEBIDA`}. A **aplicação** é uma única função em `common`, numa transação sob a AD-25: confere o estado da sessão sob a trava, deduplica, ordena o conjunto junto com o livro pela ordem canônica (AD-14), valida plano e vendas e grava as aceitas. `ledger_entries.import_row_id` é único, então reentrega ou dupla confirmação não duplica. A sessão passa a `CONCLUIDA` na mesma transação, sem nenhuma linha `PENDENTE`.
  - **B3:** a sessão nasce `RECEBENDO` no `file-uploaded`; o extrator grava `expected_rows` (todas as linhas do arquivo) e registra cada linha ilegível, que vai para a DLQ sem virar `trade-extracted`, como `RECUSADA` na sessão; cada `trade-extracted` leva o `row_no` e só grava a linha na sessão. A aplicação roda quando as linhas registradas somam `expected_rows` (condição conferida tanto ao registrar uma linha quanto ao gravar `expected_rows`) ou, por um varredor (ShedLock), quando a sessão passa do prazo declarado no Helm: aplica o que chegou e marca as ausentes como `NAO_RECEBIDA`. Repetição do mesmo `row_no`: uma linha com conteúdo substitui a `RECUSADA` por ilegível ou a `NAO_RECEBIDA` e volta a `PENDENTE`; nos demais casos a repetição é ignorada. Sessão `DESFEITA` descarta a linha e registra um `ledger_notices`. Uma linha reprocessada da DLQ numa sessão `CONCLUIDA` roda a aplicação de novo sobre as linhas `NAO_RECEBIDA` e `RECUSADA` da sessão, então a venda recusada por falta daquela compra é reavaliada. No Open Finance, cada sync é uma sessão e o retorno inteiro é o conjunto.
  - **Desfazer:** só em `CONCLUIDA`, executado pelo `api` de forma síncrona numa transação sob a AD-25. Apaga as linhas `IMPORTADO` da sessão. A partir de `import_session_rows`, reaplica, pela mesma função de aplicação, as linhas de sessões posteriores não desfeitas que tinham sido ignoradas por duplicata, recontando a multiplicidade sob a trava. Depois recalcula `profile_migration_cutoff`, grava a pendência (D = data mais antiga afetada) e marca `DESFEITA`. O comando no `ledger` só dispara o replay.
  - **Duplicata:** contra o livro, usa a chave da FR-1.14, por multiplicidade, contada dentro da trava da AD-25. O parser numera com um ordinal k as linhas iguais pela chave dentro do arquivo; a contagem exclui as linhas da **própria sessão**; a linha de ordinal k é duplicata só se o livro, fora da sessão, já tem ≥ k linhas com a mesma chave. Assim, linhas B3 gravadas uma por transação dão o mesmo resultado do Kinvo, que confirma numa só. Toda linha `IMPORTADO` guarda `source_signature`, os campos da chave como vieram da fonte, **imutável** (só fusão de corretoras e união de ativos a reescrevem). Uma linha do livro conta (uma vez) se a assinatura **ou** os valores correntes casam, e lápides contam. A regra fica em `common` e vale para Kinvo, B3, Open Finance e edição em lote. Fatos de evento seguem a mesma regra pela chave (CPF, corretora, ativo, tipo, proporção, `com_date` ou, sem ela, a data do extrato), e as lápides contam na multiplicidade: reimportar o mesmo extrato não ressuscita um fato que o usuário excluiu.

### AD-19 — Cotações históricas persistidas

- **Binds:** FR-1.12, FR-7.2
- **Prevents:** consumo de API externa a cada replay; coleta automatizada vedada pelos termos da B3; preço ajustado contando provento e desdobramento duas vezes no TWR; dois escritores de cotação.
- **Rule:** O fechamento **bruto (não ajustado)** diário por ativo fica em `market_price_daily` (`asset_id`, data, `NUMERIC(19,4)`, ticker de origem informativo); o ticker do COTAHIST e da Brapi é resolvido para `asset_id` na borda pela vigência do alias (AD-9), então o histórico atravessa trocas de ticker. O `api` é o único escritor. Duas origens:
  - **Histórico:** o **COTAHIST da B3** (zips anuais, mensais e diários; layout `SeriesHistoricas_Layout.pdf`; ações, FIIs, ETFs, BDRs). Os termos da B3 vedam a coleta automatizada, então o admin baixa os zips à mão e faz upload no dashboard. O `api` só lê o arquivo enviado, com as mesmas proteções de upload da AD-18 (tamanho, tipo, descompressão, nome sanitizado), e nunca baixa nada da B3. O parser é testado com uma amostra real como fixture.
  - **Daqui em diante:** o fechamento é gravado a partir da cotação corrente que o `MarketDataScheduler` já busca na Brapi, com a **data do pregão** da cotação, e só em dia útil do `B3CalendarPort` (o cron atual roda `MON-FRI` sem calendário B3 e passa a consultá-lo). A Brapi fica para cotação corrente e fundamentos (LPA, VPA, P/L, P/VP), pela rota `/api/quote` atual, e para proventos enquanto o spike da AD-17 não passa. Um cabeçalho `Sunset` na resposta gera alerta no `TeamAlertPort`.
  - **Quarentena de cotação anômala:** o circuit breaker de variação > 40% do `SyncMarketDataUseCase` passa a dividir a variação pelo fator do evento da agenda com data-ex naquele pregão (desdobramento, grupamento, bonificação). Só dispara num salto que o evento não explica. O status `QUARENTENA_EVENTO_CORPORATIVO` vira `QUARENTENA_COTACAO_ANOMALA`. Cotação em quarentena não entra em `market_price_daily`: o dia fica "sem cotação" até o override do admin.
  - Ativo fora do COTAHIST (cripto) ou dia sem upload cai em "sem cotação" e segue a regra de valorização da AD-10. Concluir o fechamento do dia ou processar um upload grava `CotacoesAtualizadas` no outbox (AD-17), e o fan-out grava pendências `COTACAO` (AD-10), sem incrementar `ledger_version`: só o motor grava `wallet_quota_daily` e `wallet_monthly_summary`.

### AD-20 — Push nativo

- **Binds:** F8
- **Prevents:** um push por pod; push repetido em replays; vários pushes para o mesmo anúncio em carteiras ou CPFs diferentes; provento de sexta lançado no sábado sem push; histórico importado notificado como renda da semana; enxurrada de pushes de eventos antigos; app e servidor configurando o Firebase nativo de jeitos diferentes.
- **Rule:** FCM via `PushGatewayPort` → `FcmPushAdapter` (`firebase-admin`, HTTP v1, envio por `sendEach*`) no `api`; no app, `firebase_messaging`. Os identificadores de dispositivo ficam em `push_device_tokens` com o tipo (`FID` preferido, `TOKEN` como fallback enquanto o app antigo existir) e são removidos quando o FCM os declara inválidos; o opt-out é por tipo de push.
  - **Pré-requisito do F8:** a primeira história do épico é o upgrade do Firebase no app (`firebase_core` 5.1, `firebase_auth` 7.0.1, `firebase_messaging` 17.0.1, com regressão do login Google), que inclui migrar o iOS de CocoaPods para Swift Package Manager e usar Xcode ≥ 26.2 (o Firebase Apple SDK 13 não sai mais por CocoaPods). Aceite: `flutter build ios` e `flutter build apk` verdes.
  - **Setup nativo:** opções do Firebase por plataforma, geradas no build a partir de secrets e nunca versionadas; chave APNs (.p8) só no console do Firebase; capability de push no iOS; esquema `kerno://` registrado em `AndroidManifest.xml` e `Info.plist`; pedido de permissão (Android 13+ e iOS) no primeiro opt-in. O push é verificado em dispositivo real antes do merge. Todo envio grava antes em `push_dispatches`, com chave única (usuário + tipo + anúncio ou semana), e envia só se a inserção passar. O envio ao FCM acontece depois do commit, fora da trava da AD-25.
  - **Semanal:** sexta 18h `America/Sao_Paulo` (ShedLock). Entram só proventos `AUTOMATICO` e `MANUAL` com `payment_date` na semana do push (da sexta anterior, exclusive, até esta sexta, no calendário B3). Também precisam ter sido criados depois do push semanal anterior do usuário; sem push anterior, vale só a semana corrente. Nunca entram:
    - linhas `IMPORTADO`;
    - automáticos que substituíram um `IMPORTADO` (FR-4.7), que herdam a marca `historical`;
    - lápides;
    - os tipos da FR-4.11 (amortização, restituição de capital).
  - **Itens do push semanal:** cada item notificado é registrado em `push_dispatch_items` com `user_id`, `profile_id` NOT NULL, um retrato (ativo, tipo, valor, data), `origin_event_key`/`origin_payment_key` e `ledger_entry_id` anulável (`ON DELETE SET NULL` só para a exclusão comum de um lançamento; o expurgo de CPF apaga os itens do perfil, AD-21). Nenhum item entra em dois pushes: a chave é anúncio raiz + CPF + corretora para automáticos, e `ledger_entry_id` para manuais. Semana vazia não gera push.
  - **Evento corporativo:** consumido no grupo compartilhado `api-push`. Só sai push quando o `PosicoesRecalculadas` traz a causa `AGENDA` naquele ativo (AD-13), o automático é o fato aplicado do seu grupo (AD-14) **e** a data-ex do anúncio está em [hoje − N dias úteis B3, hoje], com N declarado no Helm (padrão 5). Replays causados por lançamento retroativo, importação, fusão ou desfazer nunca notificam. Um push por usuário e anúncio raiz (AD-17), não importa quantas carteiras, CPFs ou corretoras ele atinja; uma correção do anúncio não repete o push.
  - **Deep link:** `kerno://renda/push/<dispatch_id>` (mostra os itens daquele push) e `kerno://eventos/<announcement_id>`. Deep links nunca carregam `profile_id` nem chave composta.

### AD-21 — LGPD

- **Binds:** FR-2.5, FR-2.14, FR-2.15, NFR-7
- **Prevents:** tabela nova esquecida no expurgo; CPF expurgado ressuscitado por consumidor atrasado; caminhos de expurgo de CPF com protocolos diferentes; retrato de dado expurgado visível por deep link; teste de expurgo verde sobre um esquema que não é o de produção.
- **Rule:** Entram no expurgo de conta (`UserDataPurgeAdapter` + `AccountDeletionIT`): `wallets`, `ledger_entries`, `ledger_notices`, `ledger_pending`, `ledger_matches`, `event_applications`, `broker_position_wallets`, `position_intervals`, `pending_fractions`, `wallet_quota_daily`, `wallet_monthly_summary`, `realized_gains`, `import_sessions`, `import_session_rows`, `fixed_income_details` (pendências de RF da FR-1.15, escritas só pelo `api`), `profile_migration_cutoff`, `user_ledger_state`, `assets` com `owner_user_id`, `asset_aliases`, `push_device_tokens`, `push_dispatches`, `push_dispatch_items`, preferências de push e a tabela de `eventId` processados. Toda tabela nova tem `user_id`; as que guardam ou derivam dado de um CPF têm também `profile_id` (`ledger_matches`, `event_applications`, `broker_position_wallets`, `pending_fractions`, `push_dispatch_items`, `fixed_income_details`, `import_session_rows` por linha, e `ledger_notices` quando o assunto é de um CPF) e entram no `purgeProfileData`, que as **apaga** (nunca anula referências).
  - **Cobertura provada:** um `PurgeCoverageIT` em MySQL com Testcontainers roda o `db.changelog-master.yaml` e varre o `information_schema` por `user_id`, `owner_user_id`, `master_user_id`, `overridden_by_user_id` e `profile_id`, falhando para qualquer tabela fora de uma lista explícita de isenções (`purged_subjects` e tabelas globais). O `AccountDeletionIT` em H2 segue para o fluxo, mas não prova cobertura.
  - **Expurgo de CPF — procedimento único:** `purgeProfileData` é **o** procedimento, chamado por todo gatilho: desvincular perfil (`UnlinkFamilyProfileUseCase`), backfill de inativos (`AccountPurgeScheduler.purgeInactiveFamilyProfiles`, que passa a usar `owner_user_id`) e exclusão por CPF entre contas (FR-2.14). É **síncrono no `api`**, numa transação sob a AD-25, que trava `user_ledger_state` **antes** de `family_profiles`. O tombstone é por `profile_id`. Para desvincular e backfill, o conjunto do passo 1 é a própria conta.
    1. Enumera as contas com aquele CPF (leitura simples). Uma conta em que esse CPF é o `TITULAR` fica de fora: os dados do titular só saem pela exclusão da própria conta.
    2. Trava essas contas em ordem crescente de `user_id` (AD-25) e só então as linhas de `family_profiles` do CPF.
    3. Reenumera. Se o conjunto cresceu, aborta e repete.
    4. Apaga os dados do CPF em todas as origens, inclusive a projeção (exceção explícita às AD-10 e AD-11).
    5. Em cada conta, incrementa `ledger_version`, o que invalida qualquer replay em curso, e insere em `ledger_pending` os ativos do CPF com a data mais antiga. Antes de apagar (passo 4), registra as carteiras com dado do CPF; apaga as séries inteiras delas em `wallet_quota_daily` e `wallet_monthly_summary` e insere uma pendência `COTACAO` a partir da data mais antiga dessas carteiras, para o motor recompô-las só com o que restou.
    6. Grava o tombstone em `purged_subjects`.
    7. Depois do commit, publica um `CpfExpurgado` por usuário afetado.
  - **Expurgo de conta:** começa travando a linha de `user_ledger_state` do usuário e a apaga junto com o resto. Qualquer escritor que chegue depois não acha a linha e descarta o trabalho (AD-25).
  - Os cenários de concorrência (expurgo com replay em andamento, com confirmação de importação concorrente e dois expurgos simultâneos, para os três gatilhos) rodam num IT de expurgo em MySQL com Testcontainers, porque o H2 não reproduz os locks do InnoDB.

### AD-22 — Planos

- **Binds:** FR-2.9, FR-2.10, FR-2.11
- **Prevents:** proventos ou eventos deixando de ser aplicados em carteira somente leitura.
- **Rule:** Limites de plano são checados só na escrita, no `api` (inclusive nas linhas de importação, pela regra do plano gratuito da AD-9). O motor ignora plano: automáticos e eventos são aplicados em todas as carteiras.

### AD-23 — Métricas de produto pelo domínio

- **Binds:** SM-2..SM-7, CM-1..CM-4
- **Prevents:** métricas fora dos dados que o usuário vê; dado de uso enviado a terceiros.
- **Rule:** As métricas saem de carimbos do domínio: `import_sessions` (`uploaded_at`, `confirmed_at`, `recalculated_at`, estado, ignorados), livro e `ledger_notices`, preferências de push e `users.last_active_at` (no máximo uma escrita por dia). São expostas em `GET /api/v1/admin/product-metrics` (agregados, sem PII) e na seção "Métricas do produto" do dashboard admin. SM-1 e SM-8 são testes de aceitação com extratos de referência.

### AD-24 — Envelope operacional

- **Binds:** NFR-1, NFR-2, NFR-5, deploy
- **Prevents:** fila única no broker atrasando a importação; perda silenciosa de mensagens; alertas para lugar nenhum; rollout quebrado da troca `trades` → livro; produção com metade dos leitores no livro e metade em `trades`; app móvel sem caminho de build.
- **Rule:** O broker sobe para **Kafka 4.x (KRaft) com persistência em PVC**. Tópicos novos são **criados explicitamente** (com partições e retenção declaradas no Helm), nunca por auto-criação. Mesmo assim, a correção não depende da durabilidade do broker (AD-13).
  - **Alertas:** `TeamAlertPort` é o único caminho de "alerta ao time" (falha da agenda, cancelamento após pagamento, DLQ, outbox não confirmado, `FAILED`, `Sunset` da Brapi, divergência entre fontes). É implementado sobre o `WhatsappGatewayPort` existente, com o número do time em secret, migrado para a Graph API v26.0 e enviando por **template de utilidade aprovado** (texto livre é recusado fora da janela de 24 h). A migração é uma história de higiene, fora de F1–F8, concluída antes de 21/01/2027 (fim da v21.0). Ela também troca o `WHATSAPP_PROVIDER=mock` do `values.yaml` pelo provider real; com o mock em produção, o `TeamAlertPort` registra cada alerta em `ERROR` em vez de reportar sucesso. Falha de envio é registrada em `ERROR` e nunca engolida.
  - **App móvel:** neste ciclo, o build e a distribuição Android/iOS são manuais, feitos pelo Alex, com a configuração nativa do Firebase injetada a partir de secrets locais (AD-20); o CI segue gerando só o web.
  - **Deploy suspenso durante o épico do livro:** a primeira história do épico da troca `trades` → livro tira o gatilho `push` do `deploy.yml`, que passa a rodar só por `workflow_dispatch`, e marca com tag o último commit em produção. A **mesma história** leva para o `build.yml` o que hoje só roda no job `validate` do `deploy.yml` (ITs da `api`, lint e template do Helm) e acrescenta os ITs do `valuation-service` com Testcontainers, antes de o gatilho sair. As histórias entram na `main` normalmente, com o CI. Uma correção urgente de outra área sai de uma branch criada a partir dessa tag e é publicada por `workflow_dispatch` com esse ref, nunca a partir da `main`. O deploy manual da `main` com o épico completo é a release única abaixo, e a mesma entrega religa o gatilho `push`.
  - Não há staging: o E2E de replay e chaves roda no CI com Testcontainers (MySQL + Kafka), e o SM-8 roda localmente com `docker-compose` antes do merge. Rollout da troca `trades` → livro em **release única**: backup lógico do MySQL → changelog do livro (inclui `user_ledger_state`, conversão de `family_profiles.master_user_id` e `trades` somente leitura) → deploy de `api` e `valuation-service` já lendo e escrevendo só no livro, com toda escrita em `trades` removida no mesmo release. Rollback = restaurar o backup e voltar as imagens anteriores. A remoção física de `trades` é um changelog posterior. Mudanças de cálculo financeiro seguem a NFR-3 (aprovação humana + E2E antes do merge).

### AD-25 — Trava por usuário em toda escrita

- **Binds:** F1, F2, F4, F5, F6, FR-2.12, FR-1.14, NFR-4, NFR-7
- **Prevents:** duas fontes (Kinvo, B3, Open Finance, edição) contando "0 duplicatas" e inserindo a mesma linha; duas vendas simultâneas passando na pré-validação; dois replays do mesmo usuário intercalando escritas num rebalanceamento de partição; dados de um usuário ou CPF expurgado regravados por uma transação que leu o tombstone num snapshot antigo.
- **Rule:** Toda transação que grava dado de um usuário começa com `SELECT … FROM user_ledger_state WHERE user_id = ? FOR UPDATE`. Isso vale para lançamento manual, edição em lote, confirmação e desfazer de importação, linha B3, sync Open Finance, fan-out, a fase de escrita do motor e os expurgos. Transações que tocam várias contas travam em ordem crescente de `user_id`.
  - Consumidores assíncronos (motor, fan-out, B3) que não acham a linha tratam a conta como expurgada e descartam o trabalho. Escritas REST respondem com erro explícito.
  - Depois da trava, os escritores, exceto os expurgos, leem o tombstone do perfil (`PurgedSubjectPort`, por `profile_id`) com leitura travante (`FOR SHARE`). Um perfil expurgado aborta a escrita das suas linhas. Os expurgos só gravam o tombstone, sem lê-lo antes.
  - Ordem de travas: `user_ledger_state` sempre antes de qualquer outra linha (inclusive `family_profiles` nos expurgos, AD-21).
  - Toda transação sob esta trava tem retry em deadlock.
  - I/O externo (FCM, CVM, Brapi) nunca roda sob a trava. Corretoras e ativos novos são resolvidos ou criados antes dela (AD-9).
  - A contagem de duplicatas (FR-1.14) e a pré-validação de venda (FR-2.12) rodam dentro dessa transação, contra o livro, não contra a projeção.
  - Cálculos longos (replay, parse) rodam fora da trava. Só a escrita final a segura.
  - A linha `user_ledger_state` dos usuários existentes nasce no próprio changelog do livro (`INSERT … SELECT FROM users`, idempotente), antes de qualquer deploy com escrita nova. A de usuários novos nasce na mesma transação do `OAuth2UserProvisioningConverter`.

## Consistency Conventions

| Concern | Convention |
| --- | --- |
| Nomes de tabela | Sem prefixo, inglês snake_case (`wallets`, `ledger_entries`, `ledger_notices`, `import_sessions`, `market_price_daily`, `push_dispatches`). |
| IDs | Entidades novas: UUID em `CHAR(36)`. Usuário: `user_id BIGINT` com FK para `users.id` em toda tabela nova (nunca `google_sub`). CPF sempre via `profile_id`, nunca o número no livro. |
| Enums | `origin` {`MANUAL`,`IMPORTADO`,`AUTOMATICO`}; fonte de importação {`KINVO`,`B3`,`OPEN_FINANCE`}; tipos estendem `CorporateEventType`; macroclasses = `MacroClass`. |
| Eventos Kafka | Envelope da AD-12; `type` em PascalCase pt-BR (`LancamentoAlterado`, `ImportacaoConfirmada`, `CpfExpurgado`, `PosicoesRecalculadas`, `CotacoesAtualizadas`). |
| Erros REST | `ApiErrorResponse` herdado; venda > posição → 422 com a posição por carteira; conflito de versão → 409. |
| Agendadores | `@Scheduled(zone = "America/Sao_Paulo")` + `@SchedulerLock`, cron em propriedade espelhada no Helm. |
| Frontend | `provider` + `go_router` + `ApiClient` (dio); features novas `wallets`, `ledger`, `kinvo_import`. |

## Stack

| Name | Version |
| --- | --- |
| Java | 25 |
| Spring Boot | 4.2.0 (kafka-clients 4.4.0) |
| MySQL | 8.0 (upgrade em Deferred) |
| Apache Kafka (broker) | 4.x estável mais recente no upgrade (≥ 4.3.1; hoje 3.7.0) |
| ShedLock | 7.12.0 (alinhar `shedlock-provider-jdbc-template`, hoje 5.13.0) |
| Flutter / Dart | 3.41.1 / ^3.11.0 |
| firebase_messaging / firebase_core / firebase_auth | 17.0.1 / >=5.1.0 <5.2.0 / 7.0.1 (min Dart 3.6; 17.1.0, 5.2.0 e 7.1.0 exigem Dart 3.12) |
| firebase-admin (Java) | 9.12.0 |
| WhatsApp Cloud API (Graph) | v26.0 (hoje v21.0, que expira em 21/01/2027) |
| Xcode (build iOS) | ≥ 26.2, iOS via Swift Package Manager |

## Structural Seed

```mermaid
erDiagram
  users ||--o{ wallets : possui
  wallets ||--o{ broker_position_wallets : "única carteira de cada CPF+corretora+ativo"
  users ||--o{ family_profiles : "cadastra (inclui titular)"
  wallets ||--o{ ledger_entries : contém
  family_profiles ||--o{ ledger_entries : titular
  import_sessions ||--o{ ledger_entries : originou
  import_sessions ||--o{ import_session_rows : parseou
  family_profiles ||--o| profile_migration_cutoff : corte
  wallets ||--o{ position_intervals : "posição no tempo por CPF+corretora+ativo"
  ledger_entries ||--o| event_applications : "efeito do fato de evento na sua carteira"
  family_profiles ||--o{ fixed_income_details : "pendências de RF"
  dividend_announcements ||--o{ market_event_outbox : "alterado / pagamento do dia"
  assets ||--o{ market_price_daily : "fechamento por asset_id"
  assets ||--o{ dividend_announcements : anúncios
  wallets ||--o{ wallet_quota_daily : "série de cota"
  wallets ||--o{ wallet_monthly_summary : "visão mensal"
  wallets ||--o{ cerrado_wallet_settings : "metas e notas"
  users ||--|| user_ledger_state : "versão e trava"
  users ||--o{ ledger_pending : "pendências"
  brokers ||--o{ broker_aliases : apelidos
  brokers ||--o{ ledger_entries : corretora
  assets ||--o{ ledger_entries : ativo
  users ||--o{ assets : "ativos sem ticker (owner_user_id)"
  users ||--o{ asset_aliases : "produto → ativo"
  users ||--o{ ledger_notices : avisos
  users ||--o{ push_device_tokens : dispositivos
  users ||--o{ push_dispatches : enviados
  push_dispatches ||--o{ push_dispatch_items : "itens notificados (retrato)"
  dividend_announcements ||--o{ ledger_entries : "gera AUTOMATICO"
  market_price_daily }o--o{ wallet_quota_daily : "alimenta"
```

```mermaid
graph TD
  subgraph OKE["OKE (Helm graham-select) — produção única, deploy na main (manual durante o épico do livro)"]
    API["api (N pods)"]
    VAL["valuation-service"]
    K["Kafka 4.x + PVC (helm/kafka)"]
    DB[("MySQL 8.0")]
  end
  API --> K
  VAL --> K
  API --> DB
  VAL --> DB
  API --> FCM["Firebase Cloud Messaging"]
  API --> CVM["CVM (crawler)"]
  API --> BRAPI["Brapi /api/quote (cotação, fundamentos; proventos até o spike CVM)"]
  ADMIN["Admin (upload manual)"] --> B3["COTAHIST B3 (zip)"] --> API
  API --> ALERT["TeamAlertPort → WhatsApp do time (Graph v26.0, template)"]
  DEV["Alex: build manual Android/iOS"] --> STORES["lojas / distribuição"]
```

## Capability → Architecture Map

| Capability / Area | Lives in | Governed by |
| --- | --- | --- |
| F1 Importação Kinvo (e B3/Open Finance como sessões) | `api` (upload, parse, prévia), `common` (parser, replayer dry-run), app `kinvo_import` | AD-9, AD-13, AD-14, AD-18, AD-21, AD-25 |
| F2 Carteiras, CPFs, planos | `api` + `common/wallets`, app `wallets` | AD-9, AD-11, AD-21, AD-22, AD-25 |
| F3 Metas, Cerrado, aporte | `common/cerrado`, `common/gps` | AD-16, pai AD-1 |
| F4 Proventos | motor (`valuation-service`), agenda no `api` | AD-10, AD-11, AD-14, AD-17 |
| F5 Eventos corporativos | idem F4 | AD-10, AD-14, AD-17, AD-20 |
| F6 Tela de lançamentos | `api` REST + app `ledger` | AD-9, AD-11, AD-13, AD-25 |
| F7 Visão de carteiras / TWR | motor (cotas, valorização) + `api` (leitura) | AD-10, AD-15, AD-19 |
| F8 Notificações | `api` (`FcmPushAdapter`, schedulers) + app (Firebase nativo) | AD-15, AD-20, AD-24 |
| Renda fixa (FR-1.15, FR-1.16) | motor (valor contábil) + `api` (`fixed_income_details`) | AD-10, AD-21 |
| IR / ganho de capital existente | `common/tax` via modo fiscal sobre o livro (no `api`, sob demanda) | AD-9, AD-14 |
| Métricas SM/CM | `api/admin` + app `admin` | AD-23 |
| Operação e rollout | Helm, CI | AD-24 |

## Deferred

- **Fonte dos feriados B3** do `B3CalendarPort`: a interface está fixada; a fonte não muda o contrato.
- **Esquema físico detalhado** além do que as ADs fixam: fica com as histórias.
- **Saída da Brapi da agenda:** depois do spike da fonte CVM (AD-17).
- **Remoção física de `trades`** (e de `manual_trade_audits` e `b3_import_status`): changelog posterior à release do livro.
- **Substituição completa da Brapi** (cotação corrente e fundamentos, por exemplo LPA e VPA a partir dos DFP/ITR da CVM): quando o custo ou a cobertura do plano atual não servirem mais.
- **Licença de market data da B3** (coleta automatizada do histórico): quando o upload manual do admin deixar de escalar.
- **Migração dos tópicos legados** para por-domínio: fora deste ciclo.
- **MySQL 8.0 → 8.4 LTS:** obrigatório antes de abr/2027 (fim do suporte OCI HeatWave); junto, subir `mysql-connector-j` 8.2.0.
- **Pipeline de build e distribuição móvel no CI** (assinatura, TestFlight, Play): quando o build manual da AD-24 deixar de escalar.
- **Flutter > 3.41 / Dart 3.12** (habilita `firebase_messaging` 17.1+, `firebase_core` 5.2+ e `firebase_auth` 7.1+): upgrade de toolchain separado.
- **Benchmarks CDI/Ibovespa e TWR por CPF/tag** no painel: além da FR-7.2; entram quando a UX os exigir.
- **Analytics de funil (Firebase Analytics):** se SM-6 < 70%. **Metabase/Grafana:** quando as perguntas excederem os cards.
- **Agente de IA de diagnóstico, juros de RF, PM fiscal por CPF nas telas, exportação, transferência entre carteiras:** backlog do PRD.
- **Base legal do CPF de outro adulto:** questão jurídica do PRD (owner Alex); não altera a arquitetura.
