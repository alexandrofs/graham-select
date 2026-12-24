---
review: validate-adversarial
target: docs/bmad/planning-artifacts/architecture/architecture-Kerno-2026-12-06/ARCHITECTURE-SPINE.md
parent: docs/bmad/planning-artifacts/architecture/architecture-graham-select-2026-11-21/ARCHITECTURE-SPINE.md
lens: "Duas unidades um nível abaixo, cada uma obedecendo aos ADs ao pé da letra, que ainda assim constroem de forma incompatível"
date: 2026-12-06
---

# Revisão adversarial: spine Kerno, Gestão Operacional de Carteiras

## Veredito

A spine fixa bem quem escreve o quê e por qual caminho a projeção muda, mas deixa sem dono a **identidade** dos fatos: de quem é o anúncio, de que data vale o evento importado, que data é o corte, quem é o usuário e qual a corretora. Também não define a **serialização por usuário** entre os vários escritores do livro. Com isso, histórias que cumprem cada AD ao pé da letra ainda podem dobrar desdobramentos, perder proventos, ressuscitar CPF expurgado e manter o motor em laço. Não está pronta para fatiar em histórias antes de fechar os 4 críticos e os itens altos de identidade e concorrência.

**Contagem:** 4 críticos · 10 altos · 10 médios · 1 baixo (25 pares).

| # | Par | Severidade | Disposição | ADs |
|---|---|---|---|---|
| 1 | Agenda × motor: a chave de evento não identifica o anúncio | crítico | discutir | AD-14, AD-17, AD-18 |
| 2 | Importação Kinvo × rotina de eventos: evento importado sem data-com é aplicado de novo | crítico | discutir | AD-14, AD-18 |
| 3 | Fan-out da agenda × projeção: "quem tinha posição na data-com" lido da posição atual | crítico | autofix | AD-17, AD-10, AD-13 |
| 4 | Expurgo por CPF × motor e confirmação de importação: o tombstone é lido num snapshot velho | crítico | autofix | AD-21, AD-10, AD-11, AD-18 |
| 5 | Motor × pendência: escrita de AUTOMATICO incrementa `ledger_version` e gera laço | alto | autofix | AD-13, AD-11 |
| 6 | API × fan-out × motor: pendência numa linha única com conjunto e menor D | alto | autofix | AD-13, AD-10 |
| 7 | Escritores concorrentes do livro (Kinvo, Open Finance, B3, edição) × deduplicação por multiplicidade | alto | autofix | AD-9, AD-11, AD-13, AD-18 |
| 8 | Titular explícito em `family_profiles` × CRUD legado e expurgo: dois IDs de usuário | alto | autofix | AD-9, AD-12, AD-21, BROWNFIELD-1 |
| 9 | Importação B3/Open Finance × Kinvo: o corte da migração não tem semântica nem fonte definidas | alto | discutir | AD-14, AD-18 |
| 10 | Push semanal × importação histórica: "renda ainda não notificada" sem janela | alto | autofix | AD-20, AD-18 |
| 11 | Edição de AUTOMATICO × motor: a chave muda e o motor recria o original | alto | autofix | AD-11, AD-14 |
| 12 | Motor (unidade usuário+ativo) × cota/TWR por carteira | alto | discutir | AD-10, AD-19 |
| 13 | Deduplicação FR-1.14 entre importadores: escala e igualdade de `BigDecimal` | alto | autofix | AD-15, AD-18 |
| 14 | Normalização de corretora sem dono: base CPF+corretora e chaves divergem | alto | autofix | AD-9, AD-14, AD-18 |
| 15 | Granularidade da `event_key` × push de evento e deep link | médio | autofix | AD-14, AD-20 |
| 16 | Replayer em dry-run no `api` × motor: AUTOMATICO como entrada ou como saída | médio | autofix | AD-14, AD-10 |
| 17 | Data efetiva do evento (data-com × ex) × COTAHIST bruto | médio | autofix | AD-14, AD-15, AD-19 |
| 18 | Arredondamento de provento: taxa com 6 casas, HALF_EVEN × truncamento, rateio sem sobra | médio | discutir | AD-15, AD-14 |
| 19 | Datas de negócio por fonte: Open Finance em UTC, data de liquidação no Kinvo, "hoje" do motor | médio | autofix | AD-15 |
| 20 | `ledger_notices` regenerados pelo motor × resolução pelo `api` | médio | autofix | AD-11 |
| 21 | Retry/varredor × dedupe por `eventId`; `schemaVersion` sem regra de compatibilidade | médio | autofix | AD-12, AD-13, AD-24 |
| 22 | Sessão B3 assíncrona (splitter) × desfazer e `confirmed_at` | médio | discutir | AD-18, BROWNFIELD-2, AD-13 |
| 23 | Ativo sem ticker (RF) × unidade de replay, notas do Cerrado e duplicata | médio | discutir | AD-9, AD-10, AD-16 |
| 24 | Cerrado/aporte por carteira × projeção `recalculating` e dono de `graham_recommendations` | médio | discutir | AD-16, pai AD-1, AD-13 |
| 25 | Rollout `trades` → livro × consumidores de `trades` fora da tabela da AD-9 | baixo | autofix | AD-9, AD-24 |

---

## Pares

### 1. Agenda × motor: a chave de evento não identifica o anúncio, crítico, discutir

- **Unidade A (agenda, AD-17):** estende `SyncCorporateEventsUseCase`. Hoje a identidade de `dividend_announcements` é `(ticker, com_date, type, rate)`, conferida em `32-create-dividend-announcements-and-relevant-facts.yaml` (`uq_dividend_announcements_ticker_com_type_rate`) e em `existsByTickerAndComDateAndTypeAndRate`. A fonte não entra na chave. Uma correção de taxa vira linha nova, e CVM e Brapi com taxas arredondadas de forma diferente viram duas linhas. A história cumpre a AD-17: sincroniza, guarda o estado e publica "o que mudou".
- **Unidade B (motor, AD-14):** materializa um AUTOMATICO por `event_key = ativo + tipo + data-com + carteira + CPF + corretora`, com índice único, e faz upsert pela chave.
- **Colisão:** a chave da AD-14 não tem o discriminador do anúncio, e a identidade da agenda inclui a taxa, que muda numa correção.
- **Cenários de falha:**
  1. ITUB4 declara dois JCP com a mesma data-com (taxas 0,0150 e 0,0350). A agenda grava duas linhas. O motor gera dois AUTOMATICO com a mesma `event_key`. Ou o índice único rejeita o segundo (replay vai para a DLQ e o usuário fica em `FAILED`), ou o upsert funde os dois e o usuário recebe R$ 15 em vez de R$ 50 por 1.000 ações.
  2. A CVM corrige a taxa de 0,523412 para 0,52: a agenda cria uma linha nova e mantém a antiga. O motor vê dois anúncios para a mesma chave.
  3. A correção muda a data-com: a `event_key` do automático muda. O fan-out de "corrigido" busca "usuários com linha automática daquela chave" pela chave nova e não encontra ninguém, então o automático antigo fica órfão. O id estável também se perde.
  4. Pela `payment_key`, duas linhas idênticas de JCP do mesmo dia no extrato Kinvo violam o índice único, embora a FR-1.14 mande importar as duas por multiplicidade.
- **AD a apertar (AD-14 + AD-17):** `dividend_announcements` ganha um id canônico (`announcement_id`) estável entre correções e entre fontes: a fonte autoritativa CVM é dona, a Brapi só complementa, e a taxa e a data-com deixam de ser identidade. A `event_key` do AUTOMATICO passa a ser `announcement_id + carteira + CPF + corretora`. A `payment_key` só se aplica a AUTOMATICO e à conciliação, nunca como índice único sobre IMPORTADO (que segue a multiplicidade da FR-1.14). O fan-out de correção ou cancelamento busca por `announcement_id`.

### 2. Importação Kinvo × rotina de eventos: evento importado sem data-com é aplicado de novo, crítico, discutir

- **Unidade A (importação, AD-18 + addendum):** o extrato traz só **Data** e **Descrição** ("Desdobramento 1:2"), sem data-com. A história grava o evento IMPORTADO com `trade_date = Data`. A `event_key` exige todas as partes NOT NULL "quando a chave se aplica", então a história deixa a chave nula (a única fallback na AD-14 é a `payment_key`, e só para proventos) ou usa `Data` como data-com.
- **Unidade B (motor):** aplica o evento da agenda com data-com ≥ corte e confia na chave para não reaplicar (FR-5.7).
- **Colisão:** não há regra de correspondência para evento importado. A `Data` do Kinvo costuma ser a data de crédito ou a data ex, não a data-com.
- **Cenário:** o usuário tem 100 MGLU3, e o Kinvo traz "Desdobramento 1:4" em 2026-11-18, enquanto a data-com na agenda é 2026-11-14. As chaves não coincidem, então o motor também aplica o evento da agenda: 100 → 400 (importado) → 1.600. O preço médio cai para 1/16. O ganho de capital fica errado em qualquer venda futura.
- **AD novo (AD-14):** "Evento corporativo importado casa com o anúncio da agenda por ticker + tipo + proporção + data dentro de [data-com, data-com + N dias úteis B3]. Com casamento, grava o `announcement_id` na linha importada e a chave fica completa. Sem casamento, o evento importado bloqueia qualquer automático do mesmo ticker e tipo na janela e gera um aviso." Isso deve ter teste com extrato de referência (SM-1).

### 3. Fan-out da agenda × projeção: "quem tinha posição na data-com" lido da posição atual, crítico, autofix

- **Unidade A (fan-out em `valuation-service`, AD-17):** para "pagamentos do dia" de PETR4, grava pendência para quem tem posição. A única tabela de posição da spine é `wallet_positions`, que é estado corrente. Hoje o universo de tickers da agenda é `CustodyTickerRepositoryImpl.findDistinctActiveTickers()`, que lê `trades`.
- **Unidade B (motor):** materializaria corretamente o provento para quem tinha posição no fim da data-com, mas só recebe comando de quem o fan-out alcançou.
- **Colisão:** a AD-17 diz quem deve ser alcançado, mas não diz que fonte o fan-out lê. `wallet_positions` não tem histórico.
- **Cenário:** o usuário compra 1.000 PETR4, que ficam em carteira na data-com 2026-11-21, e vende tudo em 2026-11-24. O pagamento é em 2026-12-20. Às 05h de 2026-12-20, o fan-out consulta `wallet_positions`, onde a posição é 0, e não grava pendência. O provento de R$ 1.450 nunca aparece. A renda recebida e o TWR ficam errados, sem nenhum alerta. Esse é o padrão de "vender depois da data-com", que é comum.
- **AD a apertar (AD-17):** "O fan-out seleciona os usuários pelo **livro** (`ledger_entries` com o ticker e `trade_date ≤ data-com`, mais quem tem AUTOMATICO daquele `announcement_id`), nunca pela projeção corrente. O universo de tickers da agenda vem do livro, não de `trades`."

### 4. Expurgo por CPF × motor e confirmação de importação: o tombstone é lido num snapshot velho, crítico, autofix

- **Unidade A (expurgo, AD-21):** numa transação no `api`, apaga as linhas com `profile_id`, inclusive a projeção, e grava `purged_subjects(PROFILE, id)`. Depois publica `CpfExpurgado`.
- **Unidade B (motor, AD-10/AD-12):** "checa `PurgedSubjectPort` dentro da transação de escrita". A transação do replay começou antes (MySQL em REPEATABLE READ, o padrão), e a checagem é um `SELECT count(*)` não travante (`PurgedSubjectJdbcAdapter.exists`). Ela vê o snapshot anterior ao tombstone e regrava `wallet_positions` e AUTOMATICO do CPF expurgado.
- **Unidade C (confirmação Kinvo, AD-18):** é REST, não consumidor. Pela letra da AD-21, não precisa checar o tombstone. Uma prévia aberta antes do expurgo, com o CPF atribuído em `import_session_rows`, confirmada depois, grava linhas IMPORTADO com o `profile_id` apagado (não há FK declarada). "Desfazer", que reavalia sessões posteriores a partir de `import_session_rows`, faz o mesmo.
- **Colisões extras:**
  - A AD-10 diz "só o motor grava a projeção", e a AD-21 manda o `api` apagar projeção. A exceção está na AD-11, mas não na AD-10.
  - A AD-21 só põe em `purgeProfileData` "as que têm `profile_id`", e a atribuição da FR-1.4 é em três níveis. Se `import_session_rows` guardar a atribuição só na sessão ou no nível da corretora, as linhas escapam do expurgo por CPF.
  - O tombstone tem TTL de 30 dias (`AccountPurgeScheduler.TOMBSTONE_TTL_DAYS`), mas "Tentar de novo" e o varredor não têm prazo.
- **Cenário:** um replay de 8 s começa às 10:00:00 e o expurgo do CPF X commita às 10:00:03. Às 10:00:08 o motor checa o tombstone no snapshot (não está lá) e grava a posição de X. Os dados pessoais do CPF X voltam depois do expurgo, o que é uma violação da LGPD.
- **AD a apertar (AD-21 + AD-13):**
  - Todo escritor de dados de usuário (motor, confirmação, desfazer, fan-out, expurgo) trava `user_ledger_state` com `SELECT … FOR UPDATE` antes de ler.
  - O expurgo incrementa `ledger_version` de cada conta afetada, o que invalida o CAS do motor.
  - A checagem do tombstone é uma leitura travante feita depois do lock.
  - `import_session_rows` guarda o `profile_id` resolvido por linha.
  - Uma linha com `profile_id` inexistente em `family_profiles` é rejeitada por FK.
  - O TTL do tombstone fica ≥ a retenção do tópico e da DLQ, ou a retentativa é bloqueada após o expurgo.

### 5. Motor × pendência: escrita de AUTOMATICO incrementa `ledger_version` e gera laço, alto, autofix

- **Unidade A (motor, AD-10/AD-11):** grava e atualiza linhas AUTOMATICO em `ledger_entries` (upsert pela chave).
- **Unidade B (pendência, AD-13):** "**Toda** escrita no livro, e todo fan-out, incrementa `ledger_version` e grava a pendência na mesma transação."
- **Colisão:** pela letra, a escrita do motor também incrementa a versão. O CAS `projected_version = versão lida` termina abaixo de `ledger_version`, e uma nova pendência dispara outro replay, que faz upsert e incrementa de novo.
- **Cenário:** um usuário com 30 proventos automáticos confirma a importação. O replay grava 30 upserts, a versão sobe e o motor publica um comando. O replay seguinte faz os mesmos upserts (idempotentes no conteúdo, mas ainda são escritas) e a versão sobe outra vez. O `status` nunca chega a `OK`, `recalculating` fica verdadeiro para sempre e o NFR-1 nunca é medido.
- **AD a apertar (AD-13):** as escritas do motor (AUTOMATICO, avisos, projeção) não incrementam `ledger_version`. Elas commitam na mesma transação do CAS. Só escritas do `api` e fan-outs geram versão.

### 6. API × fan-out × motor: pendência numa linha única com conjunto e menor D, alto, autofix

- **Unidade A (`api`, AD-13):** atualiza `user_ledger_state.pending_assets` (conjunto) e `recalc_pending_from = min(atual, D)` lendo e reescrevendo a linha.
- **Unidade B (fan-out no `valuation-service`, AD-13):** faz o mesmo na mesma linha, a partir de outro serviço.
- **Unidade C (motor):** "conclui com CAS, limpando só o que processou". Com uma única data por usuário, não há como saber se o D foi rebaixado depois da leitura.
- **Colisão:** dois escritores fazem leitura-modificação-escrita no mesmo registro sem lock declarado. A AD-10 também deixa ambíguo se a fonte do trabalho é o payload (ativos e D) ou o banco.
- **Cenário:**
  - O motor lê `{PETR4}` com D = 2026-06-01. Enquanto isso, o usuário edita uma compra de PETR4 de 2024-01-10 (D = 2024-01-10). O motor conclui e limpa PETR4. A pendência de 2024 some e a posição fica errada até outra edição.
  - Em paralelo, a API grava `{A, B}` e o fan-out grava `{A, C}`, e o B se perde.
- **AD a apertar (AD-13):**
  - A pendência vira linhas `ledger_pending(user_id, asset, from_date, version)`.
  - O motor apaga só `version ≤ versão lida`.
  - O comando Kafka é só um "sino": o motor sempre lê o trabalho do banco.
  - Todo escritor trava `user_ledger_state` (`FOR UPDATE`), o que também cobre o rebalanceamento de partição com dois pods no mesmo usuário.

### 7. Escritores concorrentes do livro × deduplicação por multiplicidade, alto, autofix

- **Unidades:** confirmação Kinvo (AD-18, lock só na sessão Kinvo), `SyncOpenFinanceConnectionUseCase` (06h, IMPORTADO/`OPEN_FINANCE`), `KafkaTradeExtractedConsumer` (B3) e edição em lote (F6). Todas gravam IMPORTADO ou MANUAL pelo `api` (AD-11) e deduplicam pela FR-1.14 por multiplicidade, o que impede índice único.
- **Colisão:** a AD-18 só serializa Kinvo contra Kinvo. Sob REPEATABLE READ, duas transações contam "0 iguais" e ambas inserem. O item M8 do addendum do PRD (concorrência entre rotina, importação e edição em lote) ficou sem resposta.
- **Cenário:** o usuário confirma o Kinvo às 06:00:02 enquanto o Open Finance sincroniza. A compra de 200 BBAS3 em 2026-10-03 entra duas vezes, a posição fica em 400 e a venda seguinte gera ganho de capital errado.
- **AD a apertar (AD-11/AD-18):** toda escrita no livro, de qualquer fonte, começa com `SELECT … FOR UPDATE` em `user_ledger_state` do usuário. A contagem de duplicata acontece depois do lock. Uma regra única serve para Kinvo, B3, Open Finance e edição.

### 8. Titular explícito em `family_profiles` × CRUD legado e expurgo: dois IDs de usuário, alto, autofix

- **Unidade A (migração de carteiras, AD-9):** cria o registro do titular em `family_profiles` com `master_user_id = users.id`, como mandam a AD-12 e a BROWNFIELD-1.
- **Unidade B (código existente):** `FamilyProfileController` usa `jwt.getSubject()` (google_sub) como `master_user_id`, e `purgeProfileData(masterUserId, profileId)` apaga com `master_user_id = ?`. `trades.user_id` e `allocation_goals.user_id` são `VARCHAR(255)`, e `tb_cerrado_*.user_id` e `users.id` são `BIGINT`. A convenção da spine "IDs UUID em CHAR(36); usuário = `users.id`" não diz o tipo da coluna `user_id` nas tabelas novas.
- **Cenário:** o titular, criado com "42", não aparece na lista de CPFs (filtrada por google_sub). O usuário cadastra o próprio CPF de novo, a `uq_family_profiles_master_cpf` não pega porque as chaves de usuário diferem, e surgem dois `profile_id` para o mesmo CPF. O expurgo por CPF apaga um e mantém o outro (o log "não encontrou vínculo" já existe para esse caso).
- **AD novo (Consistency Conventions + AD-9):** `user_id` das tabelas novas é `BIGINT` (FK `users.id`). Um changelog migra `family_profiles.master_user_id` para `users.id` (ou acrescenta `owner_user_id BIGINT` e torna-o a chave). O CRUD legado de perfis é convertido na mesma história do titular explícito.

### 9. Importação B3/Open Finance × Kinvo: o corte da migração não tem semântica nem fonte definidas, alto, discutir

- **Unidade A (sessão B3/Open Finance, AD-14):** "corte pela primeira importação de **qualquer fonte**". Grava o corte na primeira sessão, com data = `confirmed_at`.
- **Unidade B (Kinvo):** interpreta o corte como o fim da cobertura do extrato.
- **Colisões:**
  - A planilha B3 só traz negociações, sem proventos, e o Open Finance sincroniza diariamente.
  - A primeira sessão de qualquer uma das duas fixa o corte cedo. A importação Kinvo posterior, com todo o histórico de proventos, não move o corte.
  - Data da importação ≠ data de cobertura do arquivo.
- **Cenários:**
  1. O extrato Kinvo foi exportado em 2026-11-30 e importado em 2026-12-06, com corte = 2026-12-06. Os proventos pagos entre 12-01 e 12-05 não estão no arquivo, e o motor não os gera porque são anteriores ao corte. Perdem-se R$ 380.
  2. O usuário importou a B3 em 2025-03 e depois importa o Kinvo com histórico desde 2019. O corte fica em 2025-03, e o motor gera os automáticos de 2025-03 em diante, que coincidem com os importados apenas se o pareamento do par 1 funcionar. Fora dele, há duplicatas.
- **AD a apertar (AD-14):** o corte é por CPF e **por fonte que traz proventos e eventos** (Kinvo, sim; planilha B3 de negociação, não). Ele vale a data máxima coberta pelo extrato + 1 dia útil B3, ou é declarado na prévia. Desfazer recalcula pela mesma regra.

### 10. Push semanal × importação histórica: "renda ainda não notificada" sem janela, alto, autofix

- **Unidade A (push, AD-20):** sexta às 18h envia a "renda recebida **ainda não notificada** (pagamento ≤ sexta e não incluída em push anterior)".
- **Unidade B (importação Kinvo, AD-18):** grava 7 anos de proventos IMPORTADO no sábado.
- **Colisão:** pela letra, todo provento histórico é "renda ainda não notificada".
- **Cenário:** na primeira sexta depois da importação, o push diz "Você recebeu R$ 48.312,77 esta semana" com 1.400 ativos. O mesmo acontece depois de desfazer e reimportar, se os ids mudarem, e depois de um replay que apague e recrie um AUTOMATICO.
- **AD a apertar (AD-20):** o push semanal inclui só AUTOMATICO e MANUAL criados após a sexta anterior, com `payment_date` na semana (ou atrasados até N dias úteis). Nunca inclui IMPORTADO. A marca de "já notificado" fica por `announcement_id`/linha em `push_dispatch_items`, não implícita.

### 11. Edição de AUTOMATICO × motor: a chave muda e o motor recria o original, alto, autofix

- **Unidade A (tela de lançamentos, AD-11):** o usuário edita um AUTOMATICO e move o provento da carteira A para a B (FR-6.3). O `api` liga `user_edited`. A `event_key` virtual é recalculada com `carteira = B`.
- **Unidade B (motor):** "nunca cria automático para uma chave com linha travada". A chave da carteira A não tem linha travada, e a carteira A tinha a posição, então o motor cria o automático de A.
- **Cenário:** R$ 320 de dividendos de TAEE11 aparecem duas vezes, travados em B e automáticos em A. A renda recebida dobra.
- **AD a apertar (AD-11/AD-14):** a linha guarda `origin_event_key`, imutável desde a criação. A supressão "chave com linha travada" usa a `origin_event_key`, e a `event_key` corrente só vale para unicidade entre não travados.

### 12. Motor (unidade usuário+ativo) × cota/TWR por carteira, alto, discutir

- **Unidade A (motor, AD-10):** replay mínimo = (usuário, ativo) desde D. Reescreve `wallet_positions` daquele ativo e "só o replay grava `wallet_quota_daily`" (AD-19).
- **Unidade B (cota, AD-19/FR-7.2):** a cota diária de uma carteira depende do valor diário de **todos** os ativos dela. A spine não tem posição histórica por dia; `wallet_positions` é o estado atual.
- **Colisões:**
  - Para recalcular a cota desde D a partir de um replay de PETR4, a história usa as posições atuais dos outros ativos em todos os dias, ou faz o replay da carteira inteira, contrariando a unidade mínima.
  - Mover um lançamento da carteira A para a B leva no comando os "ativos antes e depois", mas não as carteiras. Se o motor descobrir as carteiras pelo livro atual, a linha de A fica órfã em `wallet_positions`.
- **Cenário:** uma carteira com PETR4 e VALE3. O usuário corrige uma compra de PETR4 de 2024, e a cota desde 2024 é recalculada com a quantidade de VALE3 de hoje. O TWR de 12 meses passa de +8% para +31%.
- **AD a apertar (AD-10/AD-19):**
  - O replay de (usuário, ativo) reescreve **todo** o conjunto de linhas de projeção daquele par em todas as carteiras (apagar e inserir), inclusive as que perderam o ativo.
  - A cota é recalculada por carteira afetada, a partir de uma série `wallet_position_daily` (ou equivalente) mantida pelo motor.

### 13. Deduplicação FR-1.14 entre importadores: escala e igualdade de `BigDecimal`, alto, autofix

- **Unidade A (Kinvo):** monta um multiset em memória (`HashMap<DupKey, count>`) com `BigDecimal` do arquivo: preço "32,5" (escala 1) ou derivado de Valor Total ÷ Quantidade (escala 8).
- **Unidade B (B3 legado, SQL):** `trades.price` e `quantity` são `DECIMAL(19,4)`. A AD-15 fixa quantidade `NUMERIC(24,8)` e dinheiro `NUMERIC(19,4)`, mas não define a escala do preço unitário nem como comparar.
- **Colisão:** `BigDecimal.equals`/`hashCode` levam a escala em conta (32.50 ≠ 32.5000), enquanto a comparação em SQL não leva. Um preço derivado tem dízima.
- **Cenário:** a planilha B3 traz 100 × 32,5000, e o Kinvo traz Valor 32,50 (ou 32,49870000 = 3.249,87 ÷ 100). A linha não casa, a compra entra duas vezes e a posição dobra.
- **AD a apertar (AD-15/AD-18):**
  - Um único `LedgerDedupKey` em `common` normaliza (`setScale(8, HALF_EVEN)` na quantidade, `setScale(4)` no preço unitário, comparação por `compareTo`).
  - O preço unitário vem da coluna Valor e nunca é derivado.
  - Uma tolerância explícita (ex.: |Δ total| ≤ R$ 0,01) leva a linha a "possível duplicata".

### 14. Normalização de corretora sem dono: base CPF+corretora e chaves divergem, alto, autofix

- **Unidades:** a FR-1.8 normaliza "Clear Corretora" e "Clear CTVM S/A" no Kinvo. O Open Finance usa `connection.getInstitutionName()`. O B3 usa a string da planilha. O job da AD-9 normaliza o legado. Cada história cria o próprio mapeamento.
- **Colisão:** a AD-9 cria `broker_id`, mas não define a tabela e o port únicos de resolução. Eventos (AD-14) somam por CPF + corretora, e `event_key`/dedupe incluem a corretora.
- **Cenário:** 6 MGLU3 via Kinvo ("XP") e 5 via Open Finance ("XP INVESTIMENTOS CCTVM S/A") viram dois `broker_id`. Num grupamento 10:1, o cálculo separado dá 0 + 0 e o somado daria 1, então o usuário perde 1 ação. A dedupe Kinvo × Open Finance também falha.
- **AD a apertar (AD-9):** `brokers` + `broker_aliases` (por CNPJ quando houver), com `BrokerResolverPort` em `common` usado por **todos** os escritores. Um alias novo desconhecido vira pendência, nunca um `broker_id` novo silencioso.

### 15. Granularidade da `event_key` × push de evento e deep link, médio, autofix

- **Unidade A (push, AD-20):** dedupe "usuário + tipo + chave de evento" e deep link `kerno://eventos/<event_key>`.
- **Unidade B (AD-14):** a `event_key` inclui carteira + CPF + corretora.
- **Cenário:** um desdobramento de ITSA4 atinge 3 carteiras e 2 CPFs, e o usuário recebe 6 pushes. O deep link carrega uma chave composta com `profile_id`, com formato de serialização indefinido entre a coluna gerada no MySQL e o Java.
- **Fix:** a dedupe e o deep link do push usam `announcement_id` (par 1). A expressão da coluna gerada e o formato canônico da chave ficam num só lugar, com teste de igualdade Java × MySQL.

### 16. Replayer em dry-run no `api` × motor: AUTOMATICO como entrada ou como saída, médio, autofix

- **Unidade A (motor):** entrada = MANUAL + IMPORTADO + agenda; os AUTOMATICO não travados são **saída**.
- **Unidade B (pré-validação de venda no `api`, AD-14):** passa ao `CombinationReplayer` "o livro" inteiro, AUTOMATICO incluídos, mais a agenda.
- **Cenário:** uma bonificação de 10% já materializada é contada duas vezes no dry-run. A venda de 1.100 ações com 1.100 em custódia passa como 1.210 disponíveis, ou, no caso contrário, o 422 bloqueia indevidamente.
- **Fix (AD-14):** fixar o contrato de entrada do replayer. AUTOMATICO não travado nunca é entrada, e AUTOMATICO travado é fato. O dry-run usa o mesmo carregador de entradas do motor (um port em `common`).

### 17. Data efetiva do evento (data-com × ex) × COTAHIST bruto, médio, autofix

- **Unidade A (motor):** aplica o desdobramento na posição na data-com (a regra da AD-14 é "sobre a posição no fim da data-com").
- **Unidade B (cota, AD-19):** usa o fechamento **bruto**, que só cai pela metade na data ex (o pregão seguinte).
- **Cenário:** no dia da data-com, a quantidade 2× é multiplicada pelo preço cheio, e o patrimônio aparece dobrado no painel naquela noite. A cota do dia dá +100% e −50% no seguinte, o que distorce o retorno do mês quando a virada cai entre meses.
- **Fix (AD-15):** a mudança de quantidade e de preço médio vale a partir da data ex (`B3CalendarPort.nextBusinessDay(dataCom)`), e o direito é apurado na data-com. A regra é única para posição, cota e prévia.

### 18. Arredondamento de provento, médio, discutir

- **Unidade A (motor):** valor = quantidade × `net_value` (`DECIMAL(16,6)`), arredondado para `NUMERIC(19,4)` HALF_EVEN **por combinação** carteira + CPF + ativo (FR-4.3).
- **Unidade B (importação):** grava o Valor Total do extrato, que a corretora calculou sobre o total de CPF + corretora e truncou em centavos.
- **Colisão:** a AD-15 fixa HALF_EVEN, mas não fixa a base (total ou combinação), a escala final (centavos ou 4 casas) nem a regra de sobra para proventos. A sobra só existe para quantidade de evento.
- **Cenário:** 3 carteiras com 333/333/334 ações e JCP líquido de 0,123457 dão 41,1111 + 41,1111 + 41,2346 = 123,4568, contra 123,45 creditados. Quando a FR-4.7 substitui o importado pelo automático, a renda "muda" centavos sem ação do usuário, e o conciliador da FR-1.12 nunca fecha.
- **Fix:** o total por CPF + corretora é `qty_total × taxa` com a regra da B3 (truncar em centavos, a validar), rateado entre combinações pelo maior resto. A taxa fica armazenada com ≥ 8 casas.

### 19. Datas de negócio por fonte, médio, autofix

- **Fatos no código:** `SyncOpenFinanceConnectionUseCase` usa `tx.tradeDate() != null ? tx.tradeDate() : LocalDate.now(ZoneOffset.UTC)`, o que dá o dia seguinte entre 21h e 24h em Brasília. O AGENTS.md manda `ZoneOffset.UTC` em tudo, exceto no calendário B3.
- **Colisões:**
  - O motor que materializa "pagamento ≤ hoje" pode calcular "hoje" em UTC, cumprindo o AGENTS.md, enquanto o `api` calcula em `America/Sao_Paulo`, cumprindo a AD-15.
  - Se a "Data" do Kinvo for de liquidação (D+2), a elegibilidade na data-com fica deslocada em 2 dias.
- **Fix (AD-15):** "hoje" de negócio vem só de `B3CalendarPort.today()` (`America/Sao_Paulo`). Todo adaptador de fonte declara a semântica da data (negociação ou liquidação) e converte para a data de negociação antes de gravar. Data ausente é rejeitada, nunca substituída pelo "now".

### 20. `ledger_notices` regenerados pelo motor × resolução pelo `api`, médio, autofix

- **Colisão:** o motor regenera `INCONSISTENTE` e "ajustado pela agenda" a cada replay, e só o `api` resolve. Sem chave natural, o aviso resolvido reaparece no replay seguinte ou se duplica a cada replay.
- **Fix (AD-11):** chave única `(user_id, tipo, subject_key)`. O motor faz upsert e apaga só os seus avisos que deixaram de valer. Um aviso resolvido não é reaberto enquanto o conteúdo (hash) não mudar.

### 21. Retry/varredor × dedupe por `eventId`; `schemaVersion` sem regra de compatibilidade, médio, autofix

- **Colisões:**
  - "Tentar de novo" e o varredor republicam. Se a republicação reusar o `eventId` e a dedupe tiver registrado o id na primeira tentativa (fora da transação do efeito), a retentativa é descartada e o usuário fica preso em `FAILED`.
  - A AD-24 sobe `api` e `valuation-service` juntos, e a AD-12 tem `schemaVersion` sem política: o produtor novo (v2) pode chegar antes do consumidor antigo, e a mensagem cai na DLQ.
- **Fix (AD-12/AD-13):** o registro de `eventId` processado fica na mesma transação do efeito. Toda republicação gera um `eventId` novo. Consumidores toleram campos desconhecidos e aceitam N e N+1. O produtor só emite N+1 depois que todos os consumidores estão em N+1.

### 22. Sessão B3 assíncrona (splitter) × desfazer e `confirmed_at`, médio, discutir

- **Colisão:** a sessão B3 nasce no `file-uploaded`, e as linhas chegam uma a uma por `trade-extracted`, com DLQ. Não há "confirmação" nem fim definido. A AD-18 permite desfazer a sessão, e a AD-13 mede o NFR-1 a partir de `confirmed_at`.
- **Cenário:** o usuário desfaz a sessão enquanto 300 mensagens ainda estão no tópico, e elas reinserem linhas IMPORTADO numa sessão desfeita.
- **Fix:** a sessão tem uma máquina de estados (`RECEBENDO` → `CONCLUIDA` → `DESFEITA`) checada na transação de cada linha. Desfazer só é permitido em `CONCLUIDA`. O NFR-1 da B3 conta a partir de `CONCLUIDA`.

### 23. Ativo sem ticker (RF) × unidade de replay, notas do Cerrado e duplicata, médio, discutir

- **Colisão:** a FR-1.5 identifica RF "pelo nome". O lançamento manual digita o nome livremente. A AD-10 (unidade usuário+ativo), a AD-16 (nota por ativo e carteira) e a FR-1.14 dependem de uma identidade de ativo que a spine não define. O pai só fala de "identificadores canônicos imutáveis".
- **Cenário:** "CDB BANCO X 120% CDI 2027" (Kinvo) e "CDB Banco X 2027" (manual) viram dois ativos. Renomear o ativo troca a unidade de replay e perde a nota.
- **Fix:** registro `assets` (global para listados e por usuário para não listados) com `asset_id` estável, que o livro referencia, e rótulo editável.

### 24. Cerrado/aporte por carteira × projeção `recalculating` e dono de `graham_recommendations`, médio, discutir

- **Colisões:**
  - O pai AD-1 recebe o "snapshot consolidado da custódia do usuário", e a AD-16 diz que é por carteira. Uma história de GPS fiel ao pai lê o consolidado e aplica as metas da carteira, e assim sugere comprar o que já está sobrando em outra carteira.
  - A sugestão é calculada sobre uma projeção com `status = PENDING` sem indicar isso.
  - `graham_recommendations` passa a ser por `wallet_id`, mas o valor intrínseco é por ticker. Não está dito quem grava por carteira, nem quando: ao criar uma carteira, ao mudar o multiplicador.
- **Fix (AD-16):** a entrada do aporte é a projeção da carteira com `projected_version`. A resposta carrega `recalculating`, e o app mostra o estado. O VI fica por ticker, e só o filtro (multiplicador e decisão) é por carteira, calculado na leitura.

### 25. Rollout `trades` → livro × consumidores de `trades` fora da tabela da AD-9, baixo, autofix

- **Fatos:** a tabela da AD-9 omite `CustodyTickerRepositoryImpl` (universo de tickers da agenda e das cotações), `AdminTickerService` e `MarketDataServiceConfiguration`, que leem `trades` via `JpaTradeRepository`. A ordem da AD-24 também deixa uma janela em que o Open Finance (06h) e o consumidor B3 ainda escrevem em `trades` depois do changelog de cópia.
- **Cenário:** depois da remoção das escritas em `trades`, um ticker novo comprado só pelo livro não entra na agenda nem nas cotações, e não gera automáticos nem cota (mitigado se `company` cobrir o ticker). As escritas feitas na janela não chegam ao livro. O impacto é baixo porque não há usuários em produção.
- **Fix:** completar a tabela da AD-9 com esses três consumidores. A AD-24 congela as escritas legadas (schedulers e consumidor B3 desligados por flag) entre o changelog e o job.
