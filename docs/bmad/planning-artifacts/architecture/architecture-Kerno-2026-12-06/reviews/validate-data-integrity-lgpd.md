# Revisão independente — Integridade de dados financeiros + LGPD/Segurança

- **Alvo:** `ARCHITECTURE-SPINE.md` (Kerno — Gestão Operacional de Carteiras, 2026-12-06)
- **Lente:** migração brownfield, precisão monetária, idempotência do replay, LGPD, segurança, concorrência `api` × motor
- **Fontes conferidas:** changelogs `13`, `16`, `29`, `39`, `40` e `46` em `backend/common/src/main/resources/db/changelog/`; `UserDataPurgeAdapter.java`; `AccountPurgeScheduler.java` (TTL do tombstone); `FamilyProfileController`/`FamilyProfileJpaAdapter` (identidade de `master_user_id`); PRD `prd.md` (FR-1.14, FR-2.14, FR-2.15, FR-4.7, FR-5.2..5.5, NFR-3, NFR-7).
- **Data:** 2026-12-06

## Veredito

O núcleo (livro + pendência durável + replay determinístico com CAS de versão) é sólido, mas a spine ainda não é segura para virar substrato: falta um plano verificável de migração `trades` → livro (identidade, CPF titular, origem, paridade, rollback), há lacunas de precisão que quebram o determinismo e o IR, e três corridas (expurgo × motor, upsert × trava, dedup por `eventId` × republicação) podem ressuscitar dados ou perder recálculos.

## Contagem

| Severidade | Qtde |
| --- | --- |
| Crítico | 3 |
| Alto | 9 |
| Médio | 10 |
| Baixo | 4 |

---

## Achados

### 1. [CRÍTICO] Migração `trades` → `ledger_entries` não define tradução de identidade, CPF titular nem origem

- **Local:** AD-9, AD-24, Convenções (IDs)
- **Evidência:** `13-create-trades-table.yaml`: `trades.user_id VARCHAR(255)` sem coluna de origem nem custos; os controllers legados (`TradeManualController`, `B3UploadController`, `OpenFinanceController`, `FamilyProfileController`) usam `jwt.getSubject()`, logo `trades.user_id` e `family_profiles.master_user_id` guardam `google_sub`. `29-...yaml`: `trades.profile_id` é **nullable** e `family_profiles.cpf_digits` é **NOT NULL** com `uq_family_profiles_master_cpf`. A spine exige `ledger_entries.user_id = users.id`, `profile_id NOT NULL` ("o titular ganha um registro explícito em `family_profiles`"), `origin` e `import_session_id` obrigatório quando `IMPORTADO`.
- **Cenário de falha:** (a) linhas com `profile_id IS NULL` (todo o histórico anterior à Story do Holding Familiar) não têm para onde ir: o titular pode não ter CPF cadastrado, e criar um `family_profiles` sem CPF viola `cpf_digits NOT NULL`; (b) sem a tradução `google_sub → users.id`, o livro nasce com `user_id` misto e as queries por `Authentication.getName()` não encontram os lançamentos migrados; (c) não há como distinguir `MANUAL` de `IMPORTADO` (B3/Open Finance) em `trades`, e `IMPORTADO` sem sessão viola a própria regra da AD-9; (d) os "valores líquidos" não podem ser reconstruídos porque `trades` não tem corretagem/emolumentos.
- **Correção:** acrescentar à AD-9 (ou a um AD-25 de migração) um mapeamento explícito: `trades.user_id` → `users.id` via `users.google_sub` (com relatório de órfãos); titular com `family_profiles` de `cpf_digits` nulo/pendente (exige migration nova relaxando a constraint ou coluna `is_holder`) ou "CPF pendente" bloqueante; origem inferida (`manual_trade_audits` → `MANUAL`; `b3_import_status`/`open_finance_connections` → `IMPORTADO`) com uma `import_sessions` sintética `LEGACY_B3`/`LEGACY_OPEN_FINANCE` por usuário; valores migrados marcados como brutos. Decidir também se `family_profiles.master_user_id` migra para `users.id` (ver achado 13).
- **Disposição:** discutir

### 2. [CRÍTICO] Ordem de rollout expõe janela sem dados e não tem paridade nem rollback

- **Local:** AD-24 (ordem de rollout), AD-9
- **Evidência:** "changelog do livro → `api` e `valuation-service` com leitura nova → job de migração e primeiro replay → remoção das escritas em `trades`". Não há menção a dupla escrita, feature flag, verificação de paridade, nem caminho de volta.
- **Cenário de falha:** entre o deploy com leitura nova e o fim do job + primeiro replay, todo usuário vê carteira vazia, IR zerado e GPS/Cerrado calculando sobre patrimônio zero (o que pode disparar push/WhatsApp de alerta com dado errado). Enquanto "as escritas em `trades`" não são removidas, não está dito se novas operações vão para `trades`, para o livro ou para ambos — operações feitas na janela podem ficar só em `trades` e nunca chegar ao livro. Se o replay revelar divergência de PM/IR, não há volta: a leitura antiga já foi desligada e edições novas existem só no livro.
- **Correção:** (1) escrita dupla (livro + `trades`) desde o primeiro deploy, com leitura atrás de flag por usuário (`user_ledger_state.status = OK` e `projected_version ≥ 1` liberam a leitura nova; senão cai no legado); (2) job idempotente e retomável por usuário (checkpoint em `user_ledger_state`), nunca dentro do changelog Liquibase (ambos os serviços o executam no boot e um `INSERT … SELECT` grande mata as probes); (3) verificação de paridade automática por usuário — quantidade e PM por (CPF, ativo), proventos por ano e ganho de capital por mês contra os use cases legados — com relatório e bloqueio do corte se divergir além de tolerância; (4) rollback = desligar a flag enquanto `trades` continua recebendo escrita dupla; só remover escritas em `trades` após N dias de paridade.
- **Disposição:** discutir

### 3. [CRÍTICO] Expurgo × motor: escrita concorrente pode ressuscitar dados de usuário/CPF expurgado

- **Local:** AD-12 ("checam `PurgedSubjectPort` dentro da transação de escrita"), AD-13, AD-21
- **Evidência:** a checagem do tombstone é uma leitura dentro da transação do consumidor. No InnoDB (REPEATABLE READ), uma leitura não-locking não vê o tombstone gravado por uma transação de expurgo ainda não commitada. `UserDataPurgeAdapter.purgeAllUserData` apaga tabela a tabela e grava o tombstone no fim.
- **Cenário de falha:** o motor inicia o replay do usuário U, lê o tombstone (ainda ausente), calcula; o expurgo apaga `ledger_entries`/projeção e commita; o motor faz upsert de `AUTOMATICO`, `wallet_positions` e `wallet_quota_daily` e commita depois — linhas de um usuário expurgado sobrevivem sem dono, fora do alcance de qualquer expurgo futuro (o `user_id` não tem mais conta para disparar). O mesmo vale para o fan-out que grava pendência e para o expurgo por CPF entre contas.
- **Correção:** serializar expurgo e escritores numa linha-trava por usuário: o expurgo começa com `SELECT … FROM user_ledger_state WHERE user_id = ? FOR UPDATE` (e, no expurgo por CPF, trava todas as contas afetadas em ordem de `user_id` para evitar deadlock); o motor e o fan-out abrem a transação de escrita com o mesmo `FOR UPDATE` (ou CAS `UPDATE user_ledger_state … WHERE projected_version = ?`) e abortam se a linha não existir ou o tombstone existir em leitura locking (`SELECT … FOR SHARE`). Incluir esse cenário no `AccountDeletionIT` (expurgo com replay em andamento).
- **Disposição:** autofix (regra na AD-21/AD-13)

### 4. [ALTO] IR passa a ler ganho por carteira+CPF+ativo — regressão fiscal

- **Local:** AD-9 (tabela de consumidores, linha `GetTax*UseCase`), Deferred (IR por CPF)
- **Evidência:** "ler o ganho de capital por combinação da projeção; PM fiscal por CPF segue no backlog (FR-2.13)". A unidade de posição da AD-14 é carteira + CPF + ativo.
- **Cenário de falha:** o mesmo ativo comprado a preços diferentes em duas carteiras do mesmo CPF gera dois PMs; uma venda numa carteira calcula ganho com PM da carteira, não com o PM único do CPF exigido pela Receita. O relatório de IR/DARF e a declaração que hoje existem passam a dar valores errados para quem usar mais de uma carteira — mudança de cálculo financeiro silenciosa (NFR-3).
- **Correção:** manter o IR calculado por CPF a partir do livro (o `CombinationReplayer` pode projetar uma segunda visão agregando carteiras do CPF, ignorando `wallet_id`), ou bloquear/avisar na UI de IR quando o CPF tiver o ativo em mais de uma carteira até a FR-2.13 existir. Cobrir com vetor de teste.
- **Disposição:** discutir

### 5. [ALTO] Replay "a partir de D" não é determinístico se o estado em D-1 for persistido arredondado

- **Local:** AD-10, AD-15
- **Evidência:** a unidade é replay a partir de D com projeção persistida; dinheiro `NUMERIC(19,4)` `HALF_EVEN`. Não há regra para escala intermediária (`MathContext`), nem dos pontos de arredondamento.
- **Cenário de falha:** PM e custo em memória têm escala maior que 4; um replay completo carrega a precisão cheia, mas um replay a partir de D parte do PM gravado com 4 casas. Após desdobramentos/grupamentos (ex.: grupamento 100:1 seguido de compras) os dois caminhos divergem em centavos de ganho de capital — viola "determinístico e idempotente" e faz a prévia (dry-run no `api`) diferir do motor.
- **Correção:** fixar na AD-15: (a) estado acumulado persistido em escala canônica alta (custo total `NUMERIC(24,8)`, PM derivado na leitura) ou checkpoint em escala cheia; (b) arredondamento só nos mesmos pontos em ambos os caminhos (por lançamento, em escala canônica); (c) teste de propriedade "replay do zero ≡ replay a partir de D" para qualquer D.
- **Disposição:** autofix

### 6. [ALTO] Escalas insuficientes para valor por ação de provento, proporções de evento e cota

- **Local:** AD-15, AD-19, AD-14
- **Evidência:** só há duas escalas: dinheiro `NUMERIC(19,4)` e quantidade `NUMERIC(24,8)`. `market_price_daily` em `NUMERIC(19,4)`.
- **Cenário de falha:** proventos (sobretudo JCP) são anunciados por ação com 8–11 casas (ex.: R$ 0,01234567); armazenado com 4 casas, a renda de 10 mil ações erra em reais. Proporções de bonificação/desdobramento (7,5 %, 1:3,5) gravadas como decimal truncado mudam a quantidade. A cota/TWR encadeada diariamente com 4 casas acumula erro relevante ao longo de anos.
- **Correção:** acrescentar tipos: valor por ação `NUMERIC(24,10)`; proporção de evento como par numerador/denominador inteiro (ou `NUMERIC(24,12)`); cota `NUMERIC(24,10)` ou fator acumulado; dinheiro agregado mantém `(19,4)`. Declarar retenção de IR do JCP (15 %) arredondada uma vez, no total por pagamento.
- **Disposição:** autofix

### 7. [ALTO] Índice único em `event_key`/`payment_key` rejeita casos legítimos

- **Local:** AD-14 (chaves), AD-18 (FR-1.14 por multiplicidade)
- **Evidência:** `event_key = ativo + tipo + data-com + carteira + CPF + corretora` com índice único, aplicado também a `IMPORTADO`. A FR-1.14 manda importar por multiplicidade ("duas linhas iguais no arquivo e uma no Kerno importam uma").
- **Cenário de falha:** (a) JCP/dividendo declarado com mesma data-com e pago em parcelas (datas de pagamento distintas) — o segundo pagamento colide no `event_key`; (b) duas declarações do mesmo tipo com mesma data-com e valores diferentes; (c) a multiplicidade da FR-1.14 importa duas linhas iguais de provento — violação de unicidade e a confirmação da importação falha inteira (ou descarta linha em silêncio).
- **Correção:** para proventos, a identidade deve ser `payment_key` + discriminador (id do anúncio em `dividend_announcements` para `AUTOMATICO`; ordinal de multiplicidade para `IMPORTADO`); restringir `event_key` único a eventos corporativos. Explicitar o comportamento quando a chave colide (nunca descartar sem `ledger_notices`).
- **Disposição:** discutir

### 8. [ALTO] Upsert pela chave pode sobrescrever linha travada; 0 linhas afetadas não tem semântica

- **Local:** AD-11, AD-14 ("o replay faz upsert pela chave e preserva o id")
- **Evidência:** a guarda é `WHERE user_edited = false AND version = ?` para UPDATE/DELETE, mas o upsert natural no MySQL (`INSERT … ON DUPLICATE KEY UPDATE`) não respeita `WHERE`. Nada diz o que o motor faz quando o UPDATE condicional afeta 0 linhas.
- **Cenário de falha:** o usuário trava/edita um `AUTOMATICO` (api) entre a leitura e a escrita do motor; o `ON DUPLICATE KEY UPDATE` sobrescreve o valor editado. Ou o UPDATE condicional afeta 0 linhas e o motor segue e grava `wallet_positions` calculada com o valor automático antigo — projeção inconsistente com o livro, marcada `OK`.
- **Correção:** proibir `ON DUPLICATE KEY UPDATE` incondicional (usar `col = IF(user_edited, col, VALUES(col))` ou SELECT … FOR UPDATE + UPDATE condicional); qualquer escrita condicional com 0 linhas aborta a transação do replay inteira e re-enfileira (pendência fica). Mesma regra para o delete + insert da FR-4.7, que também precisa de `version`/`user_edited` no DELETE.
- **Disposição:** autofix

### 9. [ALTO] Dedup por `eventId` engole republicações do varredor e do "Tentar de novo"

- **Local:** AD-12, AD-13
- **Evidência:** "Consumidores deduplicam por `eventId`"; "Um varredor republica pendências antigas"; "o app oferece 'Tentar de novo', que republica".
- **Cenário de falha:** se a republicação reaproveita o `eventId` original (natural ao "republicar a pendência"), o motor a descarta como duplicada — a pendência nunca é processada e o usuário fica em `PENDING`/`FAILED` para sempre. Se gera `eventId` novo, a dedup é inútil. Além disso, a tabela de `eventId` processados não tem TTL nem entra no expurgo.
- **Correção:** para o tópico `ledger`, a idempotência é a versão: o motor processa se `user_ledger_state.ledger_version > projected_version`, independentemente de `eventId`; dedup por `eventId` só para efeitos externos (push). Republicação sempre gera `eventId` novo. Tabela de dedup com TTL ≤ retenção do tópico e coberta pelo expurgo (contém `user_id`).
- **Disposição:** autofix

### 10. [ALTO] Rebalanceamento/zumbi: dois replays do mesmo usuário podem intercalar escritas na projeção

- **Local:** AD-10, AD-12, AD-13
- **Evidência:** a exclusividade por usuário depende só da partição; o CAS (`projected_version = versão lida`) é descrito como passo de conclusão, sem dizer se precede as escritas da projeção nem se elas estão na mesma transação.
- **Cenário de falha:** durante um rebalanceamento (ou aumento de partições do tópico, que remapeia chaves), o consumidor antigo ainda conclui um replay enquanto o novo começa outro do mesmo usuário; ambos apagam/regravam `wallet_positions` e `wallet_quota_daily` de faixas sobrepostas; se o CAS só é checado no fim e falha para um deles, as linhas já escritas por ele (em transação separada) ficam misturadas.
- **Correção:** um replay = uma transação que começa travando `user_ledger_state` (`FOR UPDATE`) ou valida o CAS **antes** de escrever, e grava projeção, automáticos, avisos e `projected_version` juntos; fora da trava, o cálculo é feito sem lock (não bloquear o `api` durante o cálculo). Declarar que o número de partições de `ledger`/`portfolio` é fixo no Helm e que mudá-lo exige drenagem.
- **Disposição:** autofix

### 11. [ALTO] Frações de evento corporativo: custo da fração não é baixado

- **Local:** AD-14 ("A fração sai da quantidade"), FR-5.3..5.5
- **Evidência:** a spine só remove a fração da quantidade; o PRD diz que o custo total não muda no desdobramento/grupamento e que o leilão da fração é lançado à mão.
- **Cenário de falha:** em grupamento 10:1 com 15 ações, a fração 0,5 sai da quantidade, o custo total fica todo nas ações inteiras (PM inflado) e o valor do leilão lançado depois entra como receita sem custo — ganho de capital duplamente distorcido (NFR-3).
- **Correção:** regra explícita: a fração removida baixa o custo proporcional (custo × fração / quantidade pós-evento) para uma conta "fração pendente de leilão"; o lançamento manual do leilão é uma venda contra esse custo. Teste com vetor de grupamento com sobra e redistribuição entre carteiras. Fixar também o desempate da "maior parte fracionária" (ex.: menor `wallet_id`) e o tratamento de carteira com posição negativa/inconsistente no rateio.
- **Disposição:** discutir

### 12. [ALTO] Pré-validação de venda e lock de importação não serializam escritas do mesmo usuário

- **Local:** AD-14 (dry-run "pré-validação de venda"), AD-18 ("lock na sessão"), AD-11
- **Evidência:** o lock da importação é "na sessão", não no usuário; a pré-validação roda em dry-run sem regra de serialização.
- **Cenário de falha:** duas vendas simultâneas (app + importação, ou dois toques) passam ambas na pré-validação contra o mesmo estado e o livro fica com venda acima da posição (FR-2.12 violada; vira só aviso `INCONSISTENTE`). Duas sessões Kinvo distintas confirmadas em paralelo não se excluem, porque o lock está em cada sessão.
- **Correção:** toda escrita no livro de um usuário começa com `SELECT … FROM user_ledger_state WHERE user_id = ? FOR UPDATE` (a mesma transação que incrementa `ledger_version`, AD-13); a pré-validação de venda roda dentro dessa transação contra o livro (não contra a projeção, que pode estar `PENDING`). A exclusividade de confirmação Kinvo vira essa mesma trava por usuário.
- **Disposição:** autofix

### 13. [MÉDIO] Autorização por objeto não está fixada; `family_profiles` usa outro ID de usuário

- **Local:** Inherited AD-BROWNFIELD-1, AD-9, AD-18, Convenções
- **Evidência:** a spine diz como obter o usuário, mas não que todo `wallet_id`, `profile_id`, `import_session_id`, id de lançamento/aviso recebido do cliente deve ser validado contra `users.id`. `FamilyProfileJpaAdapter.findActiveByIdAndMasterUserId` compara com `master_user_id` (`google_sub`), enquanto o livro usa `users.id`.
- **Cenário de falha:** um endpoint novo que filtra só por `wallet_id`/`profile_id` permite IDOR (ler/escrever lançamentos de outra conta; o mesmo CPF pode existir em várias contas, FR-2.15). A checagem de posse do `profile_id` feita com `users.id` contra `master_user_id` falha (falso negativo) ou alguém "conserta" relaxando o filtro.
- **Correção:** regra: todo acesso a recurso filho valida `(id, user_id = Authentication.getName())` na mesma query; `ledger_entries` e projeção carregam `user_id` e todas as queries filtram por ele. Decidir a migração de `family_profiles.master_user_id` para `users.id` (com nova coluna e backfill) ou um adapter único de posse. Teste de IDOR por endpoint novo.
- **Disposição:** autofix

### 14. [MÉDIO] Lista de expurgo incompleta e sem coluna de expurgo definida

- **Local:** AD-21, AD-16
- **Evidência:** a lista da AD-21 não cita `cerrado_wallet_settings`/metas por carteira/`graham_recommendations` re-chaveadas por `wallet_id` (hoje `tb_cerrado_*` são expurgadas por `user_id BIGINT`; se perderem `user_id`, saem do expurgo), a tabela de dedup de `eventId`, `dlq_messages` dos tópicos novos e as linhas `CpfExpurgado` pendentes. Também não fixa que toda tabela nova tem `user_id BIGINT = users.id` (o adapter atual itera `google_sub` e `users.id` como string) e qual ordem respeita as FKs (`ledger_entries` → `import_sessions`/`wallets`/`family_profiles`).
- **Cenário de falha:** dados de metas/notas por carteira e cargas de DLQ com valores sobrevivem ao expurgo de conta; uma FK sem `ON DELETE` faz o `purgeAllUserData` falhar no meio (o adapter relança e aborta a exclusão).
- **Correção:** regra: toda tabela nova com dado de usuário tem `user_id BIGINT NOT NULL` (mesmo as chaveadas por `wallet_id`) e, se referir CPF, `profile_id`; lista completa e ordem de deleção (filhos → pais) no AD-21; `AccountDeletionIT` itera o `information_schema` e falha se existir tabela com `user_id`/`profile_id` fora da lista (teste de regressão contra esquecimento).
- **Disposição:** autofix

### 15. [MÉDIO] Expurgo por CPF não alcança dados derivados e textuais

- **Local:** AD-21, AD-11 (`ledger_notices`), AD-18 (`import_session_rows`), AD-20 (`push_dispatches`)
- **Evidência:** "As que têm `profile_id` entram também no `purgeProfileData`". `ledger_notices` guarda "valor anterior → novo"; `push_dispatches` tem chave com `event_key` (que inclui CPF/perfil); `import_session_rows` guarda linhas parseadas inclusive ignoradas/inválidas, que podem não ter `profile_id` resolvido; `wallet_quota_daily` é por carteira e agrega o CPF expurgado até o replay.
- **Cenário de falha:** após o expurgo por CPF (FR-2.14, todas as contas), sobram avisos, linhas de importação não vinculadas e a série de cota calculada com os lançamentos do CPF; se o replay pós-`CpfExpurgado` cair em `FAILED`, a projeção derivada do CPF permanece indefinidamente.
- **Correção:** exigir `profile_id` (nullable só quando realmente sem CPF) em `ledger_notices`, `import_session_rows`, `push_dispatches` e projeção; linhas de importação com CPF não resolvido são removidas no expurgo de conta e têm retenção curta (achado 16); apagar a projeção das carteiras afetadas na própria transação do expurgo (deixando `PENDING`), em vez de esperar o replay.
- **Disposição:** autofix

### 16. [MÉDIO] `import_session_rows` sem retenção e sem minimização

- **Local:** AD-18, AD-21, NFR-7
- **Evidência:** o xlsx é descartado, mas "as linhas parseadas, inclusive as ignoradas por duplicata, ficam em `import_session_rows`" sem prazo.
- **Cenário de falha:** a tabela vira cópia integral e permanente do extrato (incluindo linhas inválidas com texto bruto), contrariando o espírito do descarte da NFR-7 e ampliando o raio de vazamento.
- **Correção:** guardar só colunas normalizadas necessárias à reavaliação (ativo, CPF via `profile_id`, corretora normalizada, data, tipo, quantidade, preço, motivo), nunca a linha bruta; texto de erro sem conteúdo da célula; retenção definida (ex.: linhas ignoradas/inválidas apagadas após N dias ou após a próxima sessão confirmada).
- **Disposição:** discutir

### 17. [MÉDIO] Upload Kinvo: faltam XXE, limites de linhas/células, parse em streaming e limpeza garantida

- **Local:** AD-18, AD-24 (limites de upload no Helm)
- **Evidência:** a spine cobre tamanho, tipo, zip bomb e nome sanitizado.
- **Cenário de falha:** xlsx com shared strings gigantes ou milhões de células vazias derruba o pod do `api` por OOM (parse síncrono); tipo validado por `Content-Type`/extensão é falsificável; falha no parse deixa arquivo temporário em disco (descarte "logo após o parse" só no caminho feliz).
- **Correção:** POI em streaming (`XSSF` event/SAX) com `ZipSecureFile` (razão mínima de inflação, tamanho máximo de entrada) e parser XML com DTD/entidades externas desabilitados; teto de linhas (ex.: 10 mil) e de células; validação por magic bytes; processamento em memória ou temp em diretório dedicado com remoção em `finally`; rate limit por usuário.
- **Disposição:** autofix

### 18. [MÉDIO] Retenção do Kafka/DLQ versus TTL de 30 dias do tombstone

- **Local:** AD-12, AD-13, AD-21, AD-24
- **Evidência:** `AccountPurgeScheduler.TOMBSTONE_TTL_DAYS = 30`; a AD-24 manda declarar retenção no Helm, sem amarrá-la ao TTL. "Tentar de novo" republica a partir da DLQ.
- **Cenário de falha:** mensagem na DLQ ou em tópico com retenção > 30 dias é reprocessada depois que o tombstone expirou — o consumidor não sabe que o usuário/CPF foi expurgado e recria linhas/pendência.
- **Correção:** invariante: retenção de `ledger`, `portfolio`, `market-events` e `*-dlq` (e de `dlq_messages`) < TTL do tombstone, com folga; "Tentar de novo" republica a partir da pendência no banco (que o expurgo apagou), nunca do payload da DLQ.
- **Disposição:** autofix

### 19. [MÉDIO] Varredor sem limite de tentativas e DLQ sem bloqueio de cabeça de fila

- **Local:** AD-13, AD-24
- **Evidência:** "Um varredor (ShedLock) republica pendências antigas. Mensagem na DLQ marca `FAILED`".
- **Cenário de falha:** uma pendência que sempre falha (replay com dado venenoso) é republicada em loop pelo varredor; com partição por usuário, as retentativas bloqueiam os demais usuários da mesma partição até ir para a DLQ, estourando o NFR-1.
- **Correção:** varredor ignora `FAILED`; contador de tentativas em `user_ledger_state`; backoff com limite curto antes da DLQ; `FAILED` dispara `TeamAlertPort` uma vez.
- **Disposição:** autofix

### 20. [MÉDIO] Tokens FCM: o mesmo dispositivo em duas contas e conteúdo financeiro no push

- **Local:** AD-20, AD-21
- **Evidência:** `push_device_tokens` só remove token inválido; nada sobre unicidade nem logout.
- **Cenário de falha:** dispositivo compartilhado (troca de conta no app) mantém o token nas duas contas; a conta B recebe "você recebeu R$ X" da conta A. O corpo do push com valores aparece na tela bloqueada e transita pela FCM (Google).
- **Correção:** `UNIQUE(token)` com reatribuição ao último usuário autenticado; remoção no logout e no expurgo; payload sem valores (ou valores só após abrir o app), deep link resolvido com checagem de posse.
- **Disposição:** autofix

### 21. [MÉDIO] Cota/TWR a partir de D precisa de histórico diário de posições; guardas de zero não especificadas

- **Local:** AD-10, AD-15, AD-19
- **Evidência:** a unidade de replay é (usuário, ativo), mas `wallet_quota_daily` depende de todos os ativos da carteira; `wallet_positions` é estado corrente. "Divisão por zero vira estado explícito" é genérico.
- **Cenário de falha:** recalcular a cota de D em diante para o ativo X exige as posições diárias dos outros ativos da carteira; sem esse histórico, o motor usa posição atual em datas passadas e a série fica errada. Carteira zerada e reaberta, primeiro aporte, e dia com patrimônio inicial zero produzem divisão por zero ou cota reiniciada de forma inconsistente.
- **Correção:** declarar se o replay da cota re-executa todos os ativos da carteira a partir de D ou se existe `wallet_positions_daily`; fixar convenção de fluxo (início × fim do dia) e estados explícitos (`SEM_PATRIMONIO`, `SEM_COTACAO`) com vetores de teste.
- **Disposição:** discutir

### 22. [MÉDIO] Normalização para a chave de duplicata da FR-1.14 entre fontes

- **Local:** AD-18, AD-15
- **Evidência:** a duplicata compara quantidade e preço; Kinvo, B3 e Open Finance entregam escalas e arredondamentos diferentes, e o livro guarda dinheiro em 4 casas `HALF_EVEN`.
- **Cenário de falha:** preço 12,345 (Kinvo) vira 12,3450 e o da B3 vem 12,35; não casam, e a mesma operação entra duas vezes, dobrando posição e IR.
- **Correção:** função única de normalização da chave (escala e arredondamento por campo, ticker em maiúsculas/sem sufixo fracionário `F`, corretora normalizada) usada na importação e testada com amostras reais das três fontes.
- **Disposição:** autofix

### 23. [BAIXO] Moeda dos lançamentos internacionais não está definida

- **Local:** AD-9, AD-15
- **Evidência:** o PRD cita diferença pela cotação do dólar; o livro não tem coluna de moeda nem regra de conversão.
- **Cenário de falha:** BDR/internacional misturado em BRL e USD na mesma soma de patrimônio.
- **Correção:** declarar que o livro é sempre em BRL (com conversão na importação) ou incluir `currency` e taxa.
- **Disposição:** discutir

### 24. [BAIXO] Alertas ao time via WhatsApp podem carregar dado de usuário

- **Local:** AD-24 (`TeamAlertPort`)
- **Evidência:** falha de DLQ/`FAILED` vira alerta por WhatsApp (Meta).
- **Cenário de falha:** mensagem de alerta com `userId`, ticker e valores enviada a terceiro.
- **Correção:** alertas só com contagens e IDs de correlação opacos; detalhe fica no log interno.
- **Disposição:** autofix

### 25. [BAIXO] "Pagamentos do dia" dependem da fonte externa disponível

- **Local:** AD-17
- **Evidência:** "Com a fonte indisponível, a rotina avisa … e o cursor fica para o próximo ciclo" — não diz se os pagamentos do dia (já conhecidos em `dividend_announcements`) são publicados mesmo assim.
- **Cenário de falha:** CVM/Brapi fora às 05h de sexta: proventos do dia não materializam e o push semanal sai incompleto.
- **Correção:** separar as duas etapas: publicar os pagamentos do dia a partir da tabela local sempre; só a sincronização depende da fonte.
- **Disposição:** autofix

### 26. [BAIXO] Métricas de produto agregadas podem reidentificar com N pequeno

- **Local:** AD-23
- **Evidência:** agregados "sem PII" no dashboard admin.
- **Cenário de falha:** cortes com 1–2 usuários revelam comportamento individual.
- **Correção:** supressão de células com N < 5.
- **Disposição:** adiar

---

## Pontos fortes (para preservar)

- Banco como verdade com pendência gravada na mesma transação e publicação pós-commit (AD-13) elimina a dependência de exatamente-uma-vez do Kafka.
- Dono por origem + trava `user_edited` com versão otimista (AD-11) é o modelo certo para a convivência importado/automático/manual.
- Chaves como colunas geradas com índice único e teste em MySQL real (AD-14) — só precisam do ajuste do achado 7.
- Expurgo por CPF síncrono com tombstone e `CpfExpurgado` (AD-21) está alinhado com o `purgeProfileData` existente — falta a serialização do achado 3.
