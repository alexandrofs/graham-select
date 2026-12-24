# Recheck adversarial — emendas C1 e C5 (2026-12-06)

Alvo: `ARCHITECTURE-SPINE.md` (AD-9, AD-11, AD-14, AD-17, AD-20, AD-24, Consistency Conventions, Deferred), após as entradas C1/C5 do `.memlog.md`.
Fora de escopo, conforme pedido: C2, C3, A3, A4, A5.

**Veredito:** C5 está quase fechada, com dois furos de transição e de ciclo de vida do titular. C1 ainda não fecha. A reconciliação do anúncio não se apoia no que o código e o esquema atuais oferecem, e a identidade nova (`announcement_id` na chave) cria quatro caminhos de duplicata ou ressurreição: correção de anúncio, fusão de corretoras, pareamento recalculado e eventos sem data de pagamento.

---

## Achados

### R1 — Correção de anúncio ressuscita o que o usuário excluiu ou editou (ALTA)

- **ADs:** AD-11 (linha travada, lápide), AD-14 (supressão), AD-17 (correção), AD-20.
- **Problema:** a supressão da AD-14 casa por `origin_event_key` igual ou por par de `origin_payment_key`. Uma correção cria o anúncio B com `supersedes_id = A`, e a `event_key` de B é diferente da de A. Se a correção muda a data de pagamento, a `payment_key` também muda. Nesse caso, uma lápide ou um automático editado do anúncio A não suprime o automático de B:
  - na lápide, o provento que o usuário excluiu volta;
  - no automático travado, a mesma carteira, CPF e corretora ficam com duas linhas.

  A AD-17 promete o contrário: o automático travado "não é tocado e recebe o aviso". Esse aviso só faz sentido se B não gerar linha.
- **Correção:** a supressão por `origin_event_key` deve comparar pelo **anúncio raiz** (cadeia de `supersedes_id`). Uma opção é guardar `root_announcement_id` na linha e usá-lo na chave de supressão. Assim, a linha travada ou a lápide de qualquer elo suprime todos os elos da mesma cadeia.

### R2 — A reconciliação "por fonte" não é implementável sobre o esquema e o crawler atuais (ALTA)

- **ADs:** AD-17, AD-14 ("CVM prevalece").
- **Fatos do código:**
  - `dividend_announcements` tem unicidade **global** `(ticker, com_date, type, rate)`, não por fonte (`32-create-dividend-announcements-and-relevant-facts.yaml`). Também guarda um único `source` por linha.
  - `CompositeCorporateEventsCrawler.mergeDividends` funde a Brapi **primeiro** e a CVM depois. O registro da Brapi só é trocado pelo da CVM quando não tem `payment_date`. Hoje, portanto, um anúncio que existe nas duas fontes fica gravado como `BRAPI`, e não é a CVM que prevalece.
  - As falhas são engolidas por fonte (`catch` no composite) e por ticker (`catch` em `CvmOfficialCrawlerAdapter` e `BrapiCorporateEventsAdapter`). O port devolve uma lista única, sem nenhum sinal de saúde. Não há como saber que houve um "sync saudável da fonte".
  - A Brapi (`dividends=true` em `/quote`) e a página da CVM devolvem uma janela que a fonte controla. Um anúncio antigo que sai dessa janela "sumiu". Depois de 2 syncs, ele vira `CANCELADO`, e o motor apaga automáticos de proventos já pagos.
- **Pares que divergem mesmo seguindo a regra ao pé da letra:**
  - anúncio presente na CVM e na Brapi, gravado como `BRAPI`: a Brapi o tira da janela e ele é cancelado, embora a CVM ainda o tenha;
  - CVM fora do ar para um ticker: a lista volta "saudável", só com dados da Brapi.
- **Correção:**
  - Criar uma tabela de presença por fonte (`announcement_sources(announcement_id, source, last_seen_at, missing_streak)`).
  - Fazer o port devolver o resultado por fonte e por ticker, com status `OK`/`FALHA`.
  - Só contar ausência para um ticker que respondeu OK e cuja janela cobre a data-com.
  - Só cancelar quando **todas** as fontes que já viram o anúncio o perderam.
  - Nunca cancelar depois de `payment_date` passada sem revisão humana (`TeamAlertPort`).

### R3 — Fusão de corretoras colide com o índice único de `origin_event_key` (ALTA)

- **ADs:** AD-9 (fusão), AD-14 (índice único dos automáticos), AD-11.
- **Problema:** com C1, o provento e o evento automáticos têm uma linha por corretora, e `origin_event_key` inclui a corretora. Se o usuário tinha posição nas corretoras X e Y, e X e Y se fundem, o job reescreve as duas chaves para o mesmo valor. Isso viola o índice único, e o job aborta para esse usuário. O caso se repete com lápides e travados de X e Y no mesmo anúncio. O resultado esperado do replay (uma linha com a posição somada) também não bate com duas linhas reescritas.
- **Correção:** a fusão não deve reescrever a chave dos automáticos não travados. Ela os apaga e deixa o replay regerá-los. Para travados e lápides que colidirem, a regra precisa ficar explícita, por exemplo:
  - manter uma linha e transformar as outras em lápide com chave sufixada;
  - ou emitir um aviso `INCONSISTENTE` para o usuário resolver.

### R4 — Evento corporativo sem data de pagamento nunca materializa (ALTA)

- **ADs:** AD-14 ("o automático só materializa com data de pagamento ≤ hoje"), AD-17, AD-20 (push de evento), FR-5.x.
- **Problema:** desdobramento, grupamento e bonificação não têm data de pagamento. A coluna `payment_date` é anulável em `dividend_announcements`, e a Brapi só processa `cashDividends`. Pela regra literal, o motor nunca aplica o evento. Com isso, o push "evento corporativo aplicado pela agenda" nunca dispara. A `payment_key` também não se aplica a eventos, mas o texto não diz isso.
- **Correção:** separar o gatilho por tipo:
  - provento materializa com `payment_date ≤ hoje`;
  - evento corporativo materializa com a data-ex (primeiro dia útil B3 após `com_date`) ≤ hoje;
  - AMORTIZACAO e RESTITUICAO_CAPITAL seguem o provento.

  Também é preciso declarar que a `payment_key` vale só para proventos.

### R5 — O pareamento recalculado a cada replay troca a identidade dos automáticos e duplica o push semanal (MÉDIA)

- **ADs:** AD-14 (pareamento "recalculado a cada replay"; *Prevents* "ids de automáticos mudando a cada replay"), AD-20 (semanal).
- **Problema:** com M ≥ 2 anúncios e N linhas sem anúncio no mesmo grupo de `payment_key`, o par vem do valor líquido mais próximo. Esse valor depende da posição, que muda quando se lança uma compra retroativa ou entra uma nova linha manual ou importada. O par pode então migrar de A para B:
  - o automático de A é apagado e nasce o de B, com outro `origin_event_key` e outro `id`;
  - B foi "criado depois do push anterior", então entra de novo no semanal se a data de pagamento cair na semana.

  A correção de anúncio (R1) tem o mesmo efeito no semanal. Lá a deduplicação é pela chave de origem, não pelo anúncio raiz como no push de evento.
- **Correção:**
  - Tornar o par pegajoso depois de materializado: gravar `matched_announcement_id` na linha sem anúncio e só repará-la se um dos lados sumir.
  - No `push_dispatch_items`, deduplicar pelo anúncio raiz + carteira + CPF + corretora, e não pelo `origin_event_key` da linha.

### R6 — O push semanal deduplica por `origin_payment_key`, que a AD-14 declarou não única (MÉDIA)

- **ADs:** AD-20 ("nenhuma chave de origem entra em dois pushes"), AD-14 ("a `payment_key` não tem índice único, porque vários proventos legítimos podem compartilhá-la").
- **Problema:** dois proventos legítimos com o mesmo ativo, tipo, data de pagamento, carteira, CPF e corretora têm a mesma `origin_payment_key`. Se o segundo for criado depois do push do primeiro (por exemplo, um manual lançado em outra semana com data retroativa dentro da janela), ele nunca é notificado.
- **Correção:** deduplicar itens por `origin_event_key` quando houver; sem anúncio (manual), usar o `ledger_entry_id` original. A `origin_payment_key` fica só como retrato.

### R7 — Correção que muda a data-com ou o tipo vira cancelamento + novo, e grupos com várias trocas são ambíguos (MÉDIA)

- **ADs:** AD-17, AD-20.
- **Problema:** a correção só é detectada dentro de (fonte, ticker, data-com, tipo). Uma retificação da data-com ou de DIVIDENDO → JCP (comum) aparece como um anúncio novo, que gera automático e push de evento na hora. O antigo só cai depois de 2 syncs. Enquanto isso, há automático em dobro e um segundo push, porque a raiz é outra. O texto também não diz como parear quando, no mesmo grupo, **vários** somem e **vários** surgem (por exemplo, dividendo ordinário + extraordinário com a mesma data-com).
- **Correção:**
  - Parear dentro do grupo pela menor distância de taxa, com desempate determinístico.
  - Para mudanças fora do grupo, segurar a geração de um anúncio novo de (ticker, tipo) enquanto houver um anúncio do mesmo ticker em "sumindo". Outra opção é aceitar a duplicata e emitir um aviso de possível duplicata, não um push.

### R8 — Conversão de `family_profiles.master_user_id` ignora os dados existentes (MÉDIA)

- **ADs:** AD-9 (dono do perfil), AD-24 (release única), C5.
- **Fato do código:** `FamilyProfileController` grava `jwt.getSubject()`, ou seja, o `google_sub` (`OAuth2UserProvisioningConverter` linha 44; o `getName()` é `users.id`, linha 140). A coluna é `VARCHAR(255)` (`29-create-family-profiles-and-link-trades.yaml`). `family_profiles` **não** está na lista de dados descartados da C5. Um `ALTER … BIGINT` direto falha ou trunca, e a FK para `users.id` não fecha. O backfill `purgeInactiveProfiles` também lê `master_user_id` como string.
- **Correção:** o changelog faz `UPDATE family_profiles fp JOIN users u ON u.google_sub = fp.master_user_id SET …` para uma coluna nova. Órfãos são apagados, ou o changelog declara que `family_profiles` também é descartada. O backup da AD-24 cobre o rollback.

### R9 — Ciclo de vida do titular sem regra (MÉDIA)

- **ADs:** AD-9 (titular), AD-21 (expurgo por CPF entre contas), LGPD.
- **Problemas:**
  1. `relationship` é texto livre (`LinkFamilyProfileUseCase`, até 50 caracteres). Hoje, qualquer `POST /api/v1/family-profiles` pode criar outro "TITULAR". Com o MySQL 8.0, um índice único parcial exige uma coluna gerada.
  2. `DELETE /api/v1/family-profiles/{id}` faz hard-delete de qualquer perfil, inclusive o do titular. Depois disso, a conta passa a responder 422 em toda escrita, e o livro fica com `profile_id` órfão.
  3. A AD-21 enumera "as contas com aquele CPF". Como o titular agora é um `family_profiles`, o expurgo de um CPF cadastrado como dependente na conta A apaga também os dados do titular da conta B que tem esse CPF. O `purgeProfileData` atual é por `profile_id` e não tem esse alcance.
- **Correção:**
  - Reservar `TITULAR`, com unicidade por coluna gerada.
  - Proibir o unlink do titular: a saída é a exclusão de conta.
  - Definir quem pode disparar o expurgo por CPF entre contas. Se não for o próprio titular verificado, limitar o expurgo à conta solicitante.

### R10 — Mapa de consumidores de `trades` com afirmações erradas ou incompletas (BAIXA)

- **ADs:** AD-9 (mapa), AD-20.
- **Afirmações a corrigir:**
  - `SendPortfolioUpdateNotificationUseCase` não lê posição nem `trades`. Ele só chama `NotificationPort.sendPortfolioUpdate(userId)`, então a linha "ler a projeção somando todas as carteiras" está errada. Quem lê o resumo são `EvaluateGoalHealthUseCase`, `SimulateGoalProjectionUseCase` e também `CalculateGoalProjectionUseCase`, que falta no mapa.
  - `ListManualTradeUseCase` não existe; o nome real é `ListManualTradesUseCase`.
- **Consumidores de `GetCustodyPositionsUseCase`/`GetPortfolioSummaryUseCase` ausentes do mapa:** `GetDividendScheduleUseCase`, `NotifyDividendAlertsUseCase`, `EvaluateGrahamBuyZoneAlertsUseCase`, `EvaluateRebalanceAndGoalAlertsUseCase`, `UserCustodyTickerAdapter` e `AiPortfolioSnapshotAssembler`. A cobertura é transitiva, mas falta decidir o escopo de cada um (por carteira ou usuário inteiro).
- **Conflito com a AD-20:** o caminho legado `SyncCorporateEventsUseCase` → `DividendAlertPublisherPort` → `NotifyDividendAlertsUseCase` alerta todo anúncio com chave natural nova. Uma correção de taxa gera linha nova, e com ela um novo alerta. Isso contradiz "uma correção do anúncio não repete o push".
- **Correção:** corrigir as linhas do mapa e decidir se o alerta legado de anúncio morre ou se passa a deduplicar pelo anúncio raiz.

---

## Verificações sem achado

- `dividend_announcements.id VARCHAR(36)`, a unicidade `(ticker, com_date, type, rate)` e o `DividendKey` de `CompositeCorporateEventsCrawler` conferem com o memlog.
- A AD-10 (unidade usuário × `asset_id`) comporta C1: pareamento, correção e cancelamento ficam dentro do mesmo ativo. O fan-out de correção alcança "quem tem automático" + "quem tinha posição na data-com".
- A AD-13 e a AD-25 não são afetadas: a agenda grava `dividend_announcements` (dado global) fora da trava, e o fan-out grava a pendência sob a trava.
- A AD-18 (desfazer) × FR-4.7: o automático que substituiu o importado é reavaliado pelo replay depois do desfazer. Não há contradição nova.
- Cancelamento × automático travado: coerente (não tocado + aviso). O aviso "valor anterior → novo" precisa de uma variante sem valor novo, mas isso é detalhe de história.
- Observação ligada a C3 (não reportada como achado): a AD-14 ainda diz que a "unidade de posição" é carteira + CPF + ativo. Gerar um automático por corretora exige que o replay conheça a posição por corretora na data-com.
