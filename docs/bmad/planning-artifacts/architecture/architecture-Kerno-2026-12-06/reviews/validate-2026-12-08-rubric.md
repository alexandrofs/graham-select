# Validação da spine — lente Rubric Walker (2026-12-08)

- **Alvo:** `ARCHITECTURE-SPINE.md` (altitude feature, `updated: 2026-12-07`)
- **Contexto lido:** `.memlog.md`, spine pai `architecture-graham-select-2026-11-21`, PRD `prd-Kerno-2026-12-05` (prd.md + addendum.md), `AGENTS.md`, código em `backend/`, `frontend/`, `helm/`, `.github/workflows/`, e as revisões anteriores em `reviews/` (para separar achados novos dos que persistem).
- **Revisor:** independente, passada nova. Nenhum arquivo do projeto foi alterado.

## Veredito

**Aprovada com ressalvas: não pronta para quebrar em épicos sem uma rodada curta de emendas.** O núcleo (livro, replay, dono por origem, versão, trava por usuário, chaves de evento) amadureceu bem: os achados críticos das rodadas anteriores estão fechados, e não encontrei nenhum achado crítico novo. Mas a spine ainda deixa **seis pontos de divergência de severidade alta** entre unidades:

1. a release única do livro contradiz o deploy contínuo na `main`;
2. desvincular CPF (`purgeProfileData`) fica fora do protocolo de trava, versão e pendência;
3. `market-events` não tem pendência durável, e os "pagamentos do dia" não têm cursor;
4. renda fixa (FR-1.15/FR-1.16) não tem nenhuma AD;
5. o mapa de consumidores de `trades` se contradiz sobre IA e alertas;
6. o ambiente de build e distribuição móvel do push nativo (F8) não está decidido.

Também há médios recorrentes de identidade (`ticker` × `asset_id`) e de ratificação do brownfield.

**Contagem:** crítico 0 · alto 6 · médio 10 · baixo 6.

## Resultado por item da rubrica

| # | Item | Resultado |
| --- | --- | --- |
| 1 | Fixa os pontos reais de divergência para épicos e histórias | Parcial. Faltam: carteira de destino das linhas B3 e Open Finance (RB-8), carteira padrão × titular (RB-9), chave `ticker` × `asset_id` nas tabelas brownfield (RB-10), renda fixa (RB-4). |
| 2 | Toda Rule é aplicável e impede o seu Prevents | Parcial. A AD-20 não impede "provento de sexta lançado no sábado sem push" (RB-13). O paradigma ("todo comando deixa pendência antes de publicar") não vale para `market-events` (RB-3). |
| 3 | Nada em Deferred deixa unidades divergirem | Parcial. O upgrade do Firebase está em Deferred, mas é pré-requisito do F8 (RB-7). "TWR por CPF/tag" segue adiado contra a FR-7.3 (RB-14). |
| 4 | Tecnologia verificada e atual | OK no que dá para conferir no repositório: Spring Boot 4.2.0, Java 25 e ShedLock 7.12.0/5.13.0 batem com o `pom.xml`; Kafka 3.7.0 em `helm/kafka/values.yaml:5`; `firebase_core ^3.11.0` em `pubspec.yaml:40`. A verificação de versões externas é da lente tech-currency. |
| 5 | Ratifica o brownfield (classes, tabelas, migrations) | Parcial. Quase todas as classes citadas existem. `ApiErrorResponse` não existe (RB-15). `cerrado_wallet_settings` é um nome fictício (RB-16). Dois caminhos brownfield ficam de fora: `UnlinkFamilyProfileUseCase` e `purgeInactiveFamilyProfiles` (RB-2). `stock_price` também fica de fora (RB-11). |
| 6 | Cobre F1–F8 e as NFRs | Parcial. FR-1.15, FR-1.16 (RB-4), FR-4.13 (RB-12), FR-2.7 (RB-9) e FR-7.3 (RB-14) estão sem governança. SM-3/NFR-5 nos pagamentos do dia (RB-3). |
| 7 | Nenhuma AD nova enfraquece ou contradiz uma AD herdada | OK em geral (o pai AD-2 foi emendado para casar com a AD-16). Ressalvas: a AD-7 do pai sumiu da tabela de herdados, e a AD-3 (cache e rate limit da IA) não foi ajustada ao escopo por carteira (RB-17). A emenda do pai segue sem commit (RB-22). |
| 8 | Toda dimensão da altitude está decidida, adiada ou aberta | Parcial. Faltam o ambiente móvel do F8 (RB-6), a estratégia de branch da release única (RB-1), a recuperação de `market-events-dlq` (RB-3) e a observabilidade e o backup contínuo (RB-19). |
| 9 | Coerência interna (ADs × ERD × mapa de capacidades) e ausência de inchaço | Parcial. O mapa da AD-9 se contradiz (RB-5). O ERD está incompleto ou fictício (RB-16). Há inchaço (RB-21). |

## Achados

### RB-1 — A release única do livro contradiz o deploy contínuo na `main` — **alto** (novo)

- **Local:** AD-24 ("Rollout da troca `trades` → livro em **release única**"); AD-9 ("Não há job de migração, escrita dupla, flag nem verificação de paridade"); Structural Seed ("produção única, deploy na main").
- **Evidência:** `.github/workflows/deploy.yml:3-6` faz deploy em produção a cada `push` na `main`. A troca exige que todos os leitores do mapa da AD-9 (cerca de 20 use cases, B3, Open Finance, IR, IA, alertas) e todas as escritas em `trades` mudem no mesmo deploy. O `AGENTS.md` pede histórias de cerca de 20–25 arquivos, e cada história mergeada vai para produção.
- **Por que importa:** sem uma regra, cada história do épico do livro, ao entrar na `main`, publica um estado misto: parte dos leitores no livro, parte em `trades`. Isso viola a própria AD-24. Times diferentes vão escolher saídas diferentes (segurar PRs, branch longa, `workflow_dispatch`, flag escondida).
- **Correção proposta:** na AD-24, fixar o mecanismo. Uma opção é um branch de integração `release/ledger` com CI completo, mergeado na `main` uma única vez. A outra é suspender o gatilho `push` do `deploy.yml` durante o épico (só `workflow_dispatch`) e registrar a reativação. Declarar que nenhuma história do épico do livro entra na `main` isoladamente.

### RB-2 — Desvincular CPF e o backfill de perfis inativos ficam fora do protocolo de expurgo — **alto** (novo)

- **Local:** AD-21 ("As que têm `profile_id` (…) entram também no `purgeProfileData`"; protocolo de 7 passos só para o "Expurgo por CPF"); AD-25; AD-10 ("A única exceção é o expurgo").
- **Evidência:** `common/.../family/application/usecase/UnlinkFamilyProfileUseCase.java:33` chama `userDataPurgePort.purgeProfileData(...)`. `api/.../AccountPurgeScheduler.java:78` (`purgeInactiveFamilyProfiles`) faz o mesmo todo dia para `is_active = false`. A AD-21 só descreve trava, incremento de `ledger_version`, `ledger_pending` e `CpfExpurgado` para o expurgo **entre contas** (FR-2.14).
- **Por que importa:** desvincular um dependente apaga as linhas dele no livro e na projeção de uma conta. Sem a regra explícita, o caminho apaga sem trava, sem versão e sem pendência. O resultado:
  - carteiras compartilhadas ficam com cota e visão mensal velhas;
  - um replay em curso pode regravar intervalos do CPF apagado;
  - o motor pode regerar `AUTOMATICO` antes do tombstone.

  A história do perfil e a história do livro vão implementar caminhos diferentes.
- **Correção proposta:** na AD-21, declarar que **todo** caminho que chama `purgeProfileData` segue o mesmo protocolo dos passos 2 e 4–7 numa única conta: o CRUD de perfis (`UnlinkFamilyProfileUseCase`) e o `AccountPurgeScheduler.purgeInactiveFamilyProfiles`. Ou seja: trava da AD-25, apagar livro e projeção, incrementar a versão, `ledger_pending` com os ativos do CPF e a data mais antiga, e comando `ledger` depois do commit. Decidir também se `is_active = false` continua existindo, já que o titular não pode ser desvinculado.

### RB-3 — `market-events` sem pendência durável; pagamentos do dia sem cursor; DLQs sem recuperação — **alto** (persiste da rodada anterior, achado 11, e foi ampliado)

- **Local:** Design Paradigm ("todo comando deixa uma pendência no banco antes de ser publicado"); AD-17 ("publica em `market-events` o que mudou e os **pagamentos do dia**"; "cursor `processed_at`"); AD-12 ("Cada tópico tem `<tópico>-dlq`"); AD-14 ("O provento automático só materializa com data de pagamento ≤ hoje").
- **Evidência:**
  - Só o fan-out grava `ledger_pending`, e só **depois** de consumir `market-events`. A publicação do `api` no `market-events` não deixa nada no banco.
  - A spine não diz se `processed_at` é marcado ao publicar ou depois do fan-out.
  - "Pagamentos do dia" não tem cursor nenhum.
  - Só o consumidor de `ledger-dlq` está definido (AD-13). `market-events-dlq` e `portfolio-dlq` não têm dono nem recuperação.
- **Por que importa:** um provento cujo único gatilho é o pagamento do dia nunca materializa se a publicação das 05h se perder (crash entre commit e envio) ou se o fan-out cair na DLQ. Isso quebra SM-3 (D+1 útil) e NFR-5 ("sem perder eventos"), e o paradigma declarado não vale para esse fluxo.
- **Correção proposta:** na AD-17:
  - a rotina registra no banco um cursor por (data de pagamento) e por anúncio alterado, e o marca **só depois** que o fan-out gravou as pendências (o fan-out confirma por id), com reprocessamento pelo varredor da AD-13;
  - a publicação dos pagamentos do dia lê a tabela local e não depende da saúde das fontes.

  Na AD-12, dar dono e destino a `market-events-dlq` (reprocessar e alertar via `TeamAlertPort`) e a `portfolio-dlq` (descartar com log, porque o SSE e o push são efeitos não críticos).

### RB-4 — Renda fixa (FR-1.15, FR-1.16) sem AD: valor, patrimônio e pendências — **alto** (novo)

- **Local:** ausente. Só aparece como "pendências de RF" na lista da AD-21 e como "Ativo sem ticker (RF, previdência)" na AD-9.
- **Evidência:**
  - A FR-1.16 fixa o valor de RF como "aplicações + rendimentos que ficam na aplicação (ex.: aniversário da poupança) − resgates − amortizações", e diz que juros pagos em conta são renda e não alteram o valor.
  - A AD-10 calcula patrimônio como "intervalos × `market_price_daily`", e RF não tem cotação.
  - A FR-7.2 tira a RF só do TWR, não do patrimônio (FR-7.1, FR-1.12).
- **Por que importa:** o motor (projeção), o painel (leitura), a sugestão de aporte (desbalanceamento em reais da classe RF) e o FR-1.12 (diferença por macroclasse) vão calcular o valor de RF cada um do seu jeito. Ninguém decide se "rendimento que fica na aplicação" é provento (renda) ou incremento de valor (fluxo interno). A tabela de pendências de RF não tem nome nem dono.
- **Correção proposta:** criar uma AD curta (ou um item na AD-10) dizendo que:
  - o valor de RF é calculado pelo motor e guardado no intervalo como custo/valor contábil, pela fórmula da FR-1.16;
  - o subtipo do provento decide se ele capitaliza (poupança, aniversário) ou é renda paga em conta;
  - `wallet_quota_daily` inclui o patrimônio de RF, mas a cota exclui a RF (FR-7.2), ou declarar a alternativa;
  - a tabela de pendências se chama `fixed_income_details` (nome a definir), é escrita só pelo `api` e entra no expurgo por `profile_id`.

### RB-5 — O mapa de consumidores de `trades` se contradiz sobre IA e alertas — **alto** (novo)

- **Local:** AD-9, tabela "Hoje → Passa a", linhas 94 e 95 da spine.
- **Evidência:**
  - Linha 94: "`PortfolioSnapshotJpaAdapter` (valuation, IA), Cerrado, GPS, **alertas** | ler a projeção **por carteira**".
  - Linha 95: "`NotifyDividendAlertsUseCase`, `EvaluateGrahamBuyZoneAlertsUseCase`, `EvaluateRebalanceAndGoalAlertsUseCase`, (…) `AiPortfolioSnapshotAssembler` | ler a projeção **somando todas as carteiras** (…); só Cerrado, GPS e **o snapshot da IA** leem por carteira".
  - No código, `PortfolioSnapshotJpaAdapter` alimenta o `GenerateGrahamRecommendationsUseCase` (valuation-service), e `AiPortfolioSnapshotAssembler` é o snapshot da IA (api).
- **Por que importa:** a IA aparece nas duas linhas, uma vez por carteira e uma vez somando. Os alertas também. O caso mais grave é o `EvaluateRebalanceAndGoalAlertsUseCase`: o rebalanceamento compara posição com meta, e a meta agora é por carteira (AD-16). Somar as carteiras contra metas por carteira não tem definição. Duas histórias vão escolher escopos opostos.
- **Correção proposta:** reescrever as duas linhas com uma classe por linha e um escopo único:
  - `GenerateGrahamRecommendationsUseCase`/`PortfolioSnapshotJpaAdapter`: por carteira (AD-16);
  - `AiPortfolioSnapshotAssembler`: decidir entre por carteira e usuário inteiro, e ajustar a AD-3 (RB-17);
  - alerta de rebalanceamento: por carteira;
  - alertas de dividendo e zona Graham: usuário inteiro, com deduplicação por ticker.

### RB-6 — O F8 nativo não tem ambiente de build, distribuição e credenciais móveis — **alto** (novo)

- **Local:** AD-20; AD-24 (envelope operacional); Structural Seed (deploy).
- **Evidência:**
  - O CI só gera web: `deploy.yml:177` (`flutter build web --release`). Não há workflow Android/iOS.
  - O Firebase do app é configurado por `--dart-define` com opções de web (`frontend/lib/main.dart:151-159`).
  - Não há `google-services.json` nem `GoogleService-Info.plist`.
  - A spine cita só a credencial FCM do servidor (herdado AD-BROWNFIELD-4).
- **Por que importa:** o push nativo exige:
  - `appId` por plataforma;
  - uma chave APNs (.p8) registrada no Firebase;
  - capability de push e entitlements no iOS;
  - assinatura e canal de distribuição (lojas, TestFlight, Firebase App Distribution).

  Sem decisão, a história do FCM e a do app vão divergir (opções por `dart-define` × arquivos nativos, segredos no repositório × no CI), e o SM-8/E2E do push não tem onde rodar.
- **Correção proposta:** na AD-24 (ou numa AD-20 operacional), decidir:
  - de onde vem a configuração nativa do Firebase (arquivos gerados no CI a partir de secrets, nunca versionados, conforme o AD-8 do pai);
  - quem guarda a chave APNs;
  - o pipeline de build e distribuição móvel (ou declarar "build manual pelo Alex" como decisão explícita);
  - que o push é verificado num dispositivo real antes do merge.

### RB-7 — O upgrade do Firebase está em Deferred, mas é pré-requisito do F8 — **médio** (novo)

- **Local:** Stack ("firebase_messaging 17.0.1 / firebase_core >=5.1.0 <5.2.0 / firebase_auth 7.0.1"); Deferred ("**Upgrade do Firebase no app** (`firebase_core` 3.x → 5.1, `firebase_auth` 5.x → 7.0.1): história própria").
- **Evidência:** `frontend/pubspec.yaml:40-41` tem `firebase_core: ^3.11.0` e `firebase_auth: ^5.4.4`. O `firebase_messaging` 17.0.1 exige o `firebase_core` 5.x.
- **Por que importa:** Deferred quer dizer "fora deste ciclo", mas o F8 está dentro. Quem planeja os épicos não sabe se o upgrade entra antes do F8 ou se o F8 espera.
- **Correção proposta:** tirar o item do Deferred. Na AD-20, declarar "o upgrade do Firebase (core 5.1, auth 7.0.1, com regressão do login Google) é a primeira história do épico F8".

### RB-8 — A carteira das linhas B3 e Open Finance não está definida — **médio** (novo)

- **Local:** AD-9 (`wallet_id` é coluna obrigatória do livro); AD-18 (B3: sessão nasce no `file-uploaded`; Open Finance grava `IMPORTADO`).
- **Evidência:** a AD-18 detalha estado e duplicata das sessões B3 e Open Finance, mas não diz como cada linha recebe `wallet_id`. O Open Finance sincroniza sozinho todo dia às 06h (`api/src/main/resources/application.yml:71`), sem interação do usuário. A FR-1.4 (atribuição em três níveis) só vale para o Kinvo.
- **Por que importa:** cada história vai escolher uma regra diferente: carteira padrão, carteira escolhida no upload, ou carteira ligada à conexão Open Finance. Isso afeta o rateio, a duplicata FR-1.14 (que não inclui carteira) e o plano gratuito (AD-22).
- **Correção proposta:** na AD-18:
  - o upload B3 recebe `wallet_id` e `profile_id` como parâmetros da sessão;
  - a conexão Open Finance guarda `wallet_id` e `profile_id` de destino, escolhidos ao conectar, com a carteira padrão como default;
  - mudar de carteira depois é feito pela edição em lote (FR-6.8).

### RB-9 — Carteira padrão (FR-2.7) × titular obrigatório antes da primeira carteira — **médio** (novo)

- **Local:** AD-9, Titular ("o CPF do titular é coletado antes de criar a primeira carteira, lançamento ou importação (…). Sem titular, essas escritas respondem 422").
- **Evidência:** a FR-2.7 diz "Todo usuário começa com uma carteira padrão ('Minha carteira') (…) não pode ser excluída". A spine não diz quem cria essa carteira (provisioning, changelog para usuários existentes ou primeira ação), nem como se marca "padrão / não excluível". A AD-25 fala de `user_ledger_state` no `OAuth2UserProvisioningConverter`, mas não da carteira.
- **Por que importa:**
  - se o provisioning cria a carteira, contradiz "titular antes da primeira carteira";
  - se for criada na primeira escrita, o changelog do livro e o provisioning divergem;
  - sem uma coluna canônica (`is_default`), a AD-22 ("só a carteira padrão pode ser editada") e a FR-2.8 vão ser implementadas com heurísticas diferentes.
- **Correção proposta:** na AD-9, decidir:
  - a carteira padrão nasce junto com `user_ledger_state`, no changelog (usuários existentes) e no provisioning (novos), e a regra do titular vale só para escritas no livro e carteiras adicionais; ou a carteira nasce na mesma transação que grava o titular;
  - `wallets.is_default` com índice único por usuário (coluna gerada) como a marca canônica.

### RB-10 — Identidade do ativo: `ticker` × `asset_id` nas tabelas brownfield e novas — **médio** (persiste parcialmente do achado 18)

- **Local:** AD-9 ("A troca de ticker vira alias em `assets` e não muda o `asset_id` (…) Fan-out por ticker e `ledger_pending` usam sempre o `asset_id`"); AD-12 (`market-events` chave = ticker); AD-17 (chave natural do anúncio = ticker, data-com, tipo, taxa); AD-19 (`market_price_daily (ticker, data, …)`); AD-16.
- **Evidência:** são chaveadas por `ticker`:
  - `dividend_announcements` (`32-create-dividend-announcements-and-relevant-facts.yaml`);
  - `tb_cerrado_asset_grade` (`39-create-cerrado-tables.yaml:108`);
  - `graham_recommendations` (`20-…yaml`);
  - a nova `market_price_daily`.

  A AD-14 casa evento com anúncio "do mesmo `asset_id`".
- **Por que importa:** depois de uma troca de ticker:
  - a série de preço e a cota (`intervalos × market_price_daily`) quebram ou exigem um alias com validade no tempo;
  - os anúncios do ticker novo precisam ser resolvidos para o mesmo `asset_id`;
  - as notas do Cerrado por ticker não cobrem RF sem ticker (`assets` com `owner_user_id`).

  A história do COTAHIST, a da agenda e a do Cerrado vão fazer o join de formas diferentes.
- **Correção proposta:** na AD-9, decidir que:
  - `dividend_announcements`, `market_price_daily` e as notas do Cerrado ganham `asset_id`, que passa a ser a chave de junção. O ticker fica só como dado de origem;
  - quem resolve ticker → `asset_id` é o `AssetResolverPort`, que considera a data;
  - a chave do `market-events` passa a ser o `asset_id`, ou continua o ticker com resolução no fan-out (declarar qual).

### RB-11 — `stock_price` × `market_price_daily` sem dono de leitura — **médio** (persiste do achado 9)

- **Local:** AD-19.
- **Evidência:** `GetCustodyPositionsUseCase` e `GetPortfolioSummaryUseCase` leem hoje `StockPricePort`/`stock_price` (`04-create-stock-price-table.yaml`, `StockPriceJpaAdapter`). A spine cria `market_price_daily` e não menciona `stock_price`.
- **Por que importa:** o patrimônio "atual" (projeção × `stock_price`) e o patrimônio da cota (intervalos × `market_price_daily`) podem divergir no mesmo dia. Isso afeta SM-1 e FR-1.12, e o GPS pode usar uma fonte diferente da cota.
- **Correção proposta:** na AD-19, dizer qual tabela é a fonte de "preço atual" para patrimônio, GPS e cota. Por exemplo: o fechamento mais recente de `market_price_daily`, com a cotação intradiária de `stock_price` só para exibição, ou o inverso. Dizer também se `stock_price` passa a ser derivada ou se é aposentada.

### RB-12 — FR-4.13 (BDR fora da rotina) e o escopo de classes da FR-4.3 não estão vinculados — **médio** (novo)

- **Local:** AD-14 ("todo provento ou evento automático nasce de um anúncio do ativo"); AD-17; AD-9 (universo da agenda = "tickers de `assets` presentes no livro").
- **Evidência:** a FR-4.3 limita os automáticos a ações (com ETFs) e FIIs, e a FR-4.13 exclui os dividendos de BDR. O addendum explica que o valor da agenda difere do valor líquido em reais. Nenhuma AD cita BDR nem restringe classe. A Brapi segue como fonte secundária e pode devolver anúncios de BDR.
- **Por que importa:** o motor pode gerar dividendos de BDR com valor bruto em moeda errada. Pela AD-11, eles substituiriam importados (FR-4.7). Não está decidido se o filtro fica na rotina, no fan-out ou no motor.
- **Correção proposta:** na AD-17 (ou AD-14), definir que a elegibilidade para automático é por macroclasse e subtipo (`ACOES_BR` com ETF, `FIIS`; proventos de BDR nunca), aplicada **no motor** como regra do `CombinationReplayer`, para que a prévia e o motor concordem. Validar no `api` a tabela de tipos por classe da FR-4.2.

### RB-13 — A janela do push semanal não impede o próprio Prevents e contradiz o addendum M4 — **médio** (novo ângulo sobre N4)

- **Local:** AD-20, Prevents ("provento de sexta lançado no sábado sem push") × Rule ("`payment_date` na semana do push (da sexta anterior, exclusive, até esta sexta)" e "criados depois do push semanal anterior").
- **Evidência:** um provento pago na sexta 5 e lançado no sábado 6 (manual, ou automático atrasado pela agenda, já que a FR-4.4 admite D+1 útil) tem `payment_date` fora da janela (5, 12] do push de 12. Ele nunca é notificado. O addendum (M4) decidiu: "pagamentos de sexta lançados no sábado entram no push da semana seguinte".
- **Por que importa:** a Rule produz exatamente o caso que o Prevents diz impedir. A história do push vai seguir uma das duas fontes.
- **Correção proposta:** trocar o filtro por "`created_at` depois do push anterior **e** `payment_date` ≤ esta sexta (sem limite inferior além do corte da migração e da exclusão de `IMPORTADO`)". A deduplicação por `push_dispatch_items` já impede repetição. Ou então remover o item do Prevents e emendar o addendum.

### RB-14 — FR-7.3 (agrupar por CPF ou tag) × Deferred "TWR por CPF/tag" — **médio** (persiste do achado 19)

- **Local:** Deferred ("Benchmarks CDI/Ibovespa e TWR por CPF/tag no painel: além da FR-7.2"); AD-10 (cota só por carteira).
- **Evidência:** a FR-7.3 está no escopo ("O usuário agrupa o painel por carteira, por CPF ou por tag"), e a FR-7.1 inclui "desempenho" no painel.
- **Por que importa:** o Deferred corta uma capacidade do PRD sem emenda. A história do painel não sabe o que mostrar como desempenho ao agrupar por CPF ou tag: nada, só saldo e renda, ou uma soma ponderada de cotas.
- **Correção proposta:** declarar na AD-10 que o agrupamento por CPF ou tag mostra saldo e renda (de intervalos e do livro) e "desempenho indisponível", e emendar a FR-7.3 no PRD. Ou então incluir cota por CPF em `wallet_quota_daily`.

### RB-15 — "`ApiErrorResponse` herdado" não existe; o código usa `ProblemDetail` — **médio** (persiste do achado 14)

- **Local:** Consistency Conventions → Erros REST.
- **Evidência:** nenhuma ocorrência de `ApiErrorResponse` em `backend/`. `api/src/main/java/afsdigital/grahamselect/api/common/web/GlobalExceptionHandler.java:36` declara "RFC 7807 ProblemDetail responses", e os handlers devolvem `ProblemDetail` (linhas 43–69).
- **Por que importa:** a convenção manda as histórias usarem um tipo inexistente. Algumas vão criar `ApiErrorResponse`, outras vão usar `ProblemDetail`, e o app vai receber dois formatos.
- **Correção proposta:** trocar por "`ProblemDetail` (RFC 7807) via `GlobalExceptionHandler`; venda > posição → 422 com `properties.positionsByWallet`; conflito de versão → 409 com `properties.currentVersion`".

### RB-16 — ERD com nome fictício e incompleto; lista de expurgo com nomes vagos — **médio** (persiste parcialmente dos achados 20 e 23)

- **Local:** Structural Seed (ERD); AD-21.
- **Evidência:**
  - O ERD usa `cerrado_wallet_settings`, mas as tabelas reais são `tb_cerrado_preferences` e `tb_cerrado_asset_grade` (`39-create-cerrado-tables.yaml`). O `AGENTS.md` alerta contra nomes ilustrativos.
  - O ERD omite tabelas que as ADs exigem: `ledger_matches`, `pending_fractions`, `realized_gains`, `announcement_source_presence`, `market_price_daily` (só como relação), as preferências de push e a tabela de RF.
  - A AD-21 lista "pendências de RF", "preferências de push" e "a tabela de `eventId` processados" sem nome. O `AccountDeletionIT` não consegue cobrir uma tabela sem nome.
- **Por que importa:** o seed é o substrato estrutural. Nomes fictícios ou ausentes levam a migrations divergentes e a buracos no expurgo (LGPD).
- **Correção proposta:**
  - no ERD, usar os nomes reais e dizer se as tabelas `tb_cerrado_*` ganham `wallet_id` ou são substituídas;
  - acrescentar as tabelas listadas;
  - na AD-21, dar nome às três tabelas genéricas (por exemplo `fixed_income_details`, `push_preferences`, `processed_events`).

### RB-17 — A AD-7 do pai sumiu da tabela de herdados; a AD-3 não foi ajustada ao escopo por carteira — **baixo** (novo)

- **Local:** Inherited Invariants.
- **Evidência:** a tabela lista AD-BROWNFIELD-1..6, AD-1, AD-2, AD-3/4/6 e AD-8, mas não a AD-7 do pai (`MonthlyFreeBalanceProvider` como entrada do GPS). A AD-3 do pai usa cache por `portfolio_state_hash` e rate limit por usuário. Se o snapshot da IA passar a ser por carteira (AD-9, linha 95), o cache e o limite precisam de `wallet_id`.
- **Correção proposta:** incluir a AD-7 na tabela ("o GPS por carteira mantém a entrada `MonthlyFreeBalanceProvider`"). Dizer, na linha da AD-3, o escopo do snapshot e da chave de cache e de rate limit, depois de resolver o RB-5.

### RB-18 — "Divergências entre AD-3/4/6 e a UX Kerno Terminal tratadas fora desta spine" sem dono — **baixo** (persiste do achado 13)

- **Local:** Inherited Invariants, linha AD-3, AD-4, AD-6.
- **Por que importa:** as telas novas (lançamentos, importação, painel) vão nascer sob duas regras visuais possivelmente conflitantes (por exemplo, o contraste AAA e o reflow 2.0x da AD-6 × a UX nova), sem saber qual prevalece.
- **Correção proposta:** dizer qual prevalece até a reconciliação ("ADs do pai prevalecem") e quem é o dono, com prazo.

### RB-19 — Observabilidade técnica, backup contínuo e durabilidade do broker não foram decididos — **baixo** (persiste parcialmente do achado 21)

- **Local:** AD-24.
- **Evidência:**
  - Não há métrica nem alerta para a idade de `ledger_pending` ou o atraso do motor. O NFR-1 de 30 s só é medido por carimbos (AD-23).
  - O backup lógico só aparece no rollout, sem política contínua (OCI HeatWave).
  - `helm/kafka` roda com 1 réplica, e o fator de replicação dos tópicos novos não foi declarado.
- **Correção proposta:** na AD-24:
  - alerta via `TeamAlertPort` quando a pendência mais antiga passar de N minutos;
  - fator de replicação = 1, aceito por decisão (a correção depende do banco, AD-13);
  - política de backup contínuo do MySQL, ou adiamento explícito em Deferred.

### RB-20 — O módulo do job de fusão de corretoras e o mecanismo de criação de tópicos não estão fixados — **baixo** (novo)

- **Local:** AD-9 (Fusão de corretoras: "um job percorre os usuários afetados"); AD-24/AD-12 ("Tópicos novos são criados explicitamente (…) declaradas no Helm").
- **Evidência:**
  - O job reescreve linhas `AUTOMATICO` (motor) e `MANUAL`/`IMPORTADO` (`api`) sem dizer em que módulo roda.
  - O Helm de hoje não tem um Job de criação de tópicos, e o Spring Kafka pode declarar `NewTopic` em código com outra contagem de partições.
- **Correção proposta:** colocar o job de fusão no `api` (ShedLock), como exceção já declarada à AD-11. Criar os tópicos só por um Job Helm (`kafka-topics.sh`) e proibir beans `NewTopic` para os tópicos novos.

### RB-21 — Inchaço: casos numéricos, racional e itens de ação dentro das ADs — **baixo** (novo)

- **Local:**
  - AD-16 (dois casos de teste numéricos completos);
  - AD-17 ("O `CvmOfficialCrawlerAdapter` atual não tem prova de funcionar (só HTML sintético…)");
  - AD-19 ("layout `SeriesHistoricas_Layout.pdf`");
  - AD-9 (lista longa de use cases);
  - Stack ("alinhar `shedlock-provider-jdbc-template`").
- **Por que importa:** a spine fica com 418 linhas, e o que é invariante se mistura com critério de aceitação e racional, o que dificulta auditar as Rules.
- **Correção proposta:** mover os casos numéricos para o PRD ou para os critérios de aceitação da história do GPS, mantendo na AD-16 só "os casos de FR-3.7 do PRD são testes obrigatórios". Mover o racional do crawler para o memlog. Transformar o "alinhar ShedLock" numa linha da AD-24 ou numa história.

### RB-22 — A emenda do pai AD-2 e a própria spine estão fora do controle de versão — **baixo** (persiste do achado 25)

- **Local:** Inherited Invariants (AD-2 "emendada em 2026-12-06").
- **Evidência:** o `git status` mostra `M .../architecture-graham-select-2026-11-21/ARCHITECTURE-SPINE.md` e `?? .../architecture-Kerno-2026-12-06/`.
- **Por que importa:** as histórias vão referenciar uma AD herdada cuja versão emendada não está na `main`.
- **Correção proposta:** commitar a emenda do pai e a spine nova juntas, num commit `docs(architecture)`, antes da quebra em épicos.

## Pontos fortes (não exigem ação)

- AD-13 + AD-25: versão, pendência em linhas, trava por usuário e compare-and-set formam um protocolo de concorrência coerente e testável (com o IT em MySQL exigido).
- AD-11 + AD-14: dono por origem, lápides, `origin_*_key` imutáveis e índice único só em `AUTOMATICO` não travado fecham os furos de duplicata e ressurreição das rodadas anteriores.
- O mapa brownfield da AD-9 cita classes reais. Conferi `GetCustodyPositionsUseCase`, `TradePort`, `KafkaTradeExtractedConsumer`, `SyncOpenFinanceConnectionUseCase`, `CustodyTickerRepositoryImpl`, `AdminTickerService`, `PortfolioSnapshotJpaAdapter` e `GetTax*UseCase`: todas existem, e não encontrei consumidor de `trades` fora do mapa.
- As decisões de ambiente (sem staging, Testcontainers no CI, SM-8 local), de broker (Kafka 4.x KRaft + PVC, tópicos explícitos) e de alertas (`TeamAlertPort` sobre WhatsApp) estão explícitas.
