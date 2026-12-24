---
review: adversarial
target: docs/bmad/planning-artifacts/architecture/architecture-Kerno-2026-12-06/ARCHITECTURE-SPINE.md
lens: pares de unidades (épicos/histórias) que obedecem a todas as ADs e ainda assim constroem de forma incompatível
date: 2026-12-06
sources:
  - ARCHITECTURE-SPINE.md, .memlog.md
  - docs/bmad/planning-artifacts/prds/prd-Kerno-2026-12-05/prd.md
  - código brownfield (family_profiles, PurgedSubjectPort, KafkaTradeExtractedConsumer, PortfolioSnapshotJpaAdapter)
---

# Review adversarial — Spine "Kerno: Gestão Operacional de Carteiras"

## Veredito

**Não pronta para fatiar em histórias.** O núcleo (livro único + motor único + partição por usuário) é a escolha certa e fecha a maior parte das corridas óbvias. Mas a spine fixa o *quem* e o *onde* sem fixar o *formato* de três coisas que várias histórias vão tocar ao mesmo tempo: (1) a identidade da chave de partição e o alcance de um comando (`userId`, "ativos afetados", D), (2) a chave de evento como coluna única e (3) o protocolo de conclusão do recálculo (`recalc_pending_from`, `PosicoesRecalculadas`). Duas histórias podem cumprir cada AD ao pé da letra e mesmo assim gerar lançamentos duplicados, um push por pod, replay parcial de evento corporativo ou um expurgo de CPF que não fecha. Os furos abaixo são de contrato, não de implementação, e cada um pede uma AD nova ou mais estrita.

Severidade: **Crítico** = corrompe número financeiro, viola LGPD ou trava o motor; **Alto** = diverge de forma visível ao usuário ou quebra NFR; **Médio** = gera retrabalho ou inconsistência contornável.

---

## F-01 — Expurgo por CPF × particionamento do `ledger` e dono das linhas · **Crítico**

**Unidades:** história "Expurgo por CPF (FR-2.14/NFR-7)" × história "Motor de replay (consumer `ledger`)".

**Como divergem cumprindo as ADs:**
- AD-21 diz que o expurgo por CPF é *um* comando no `ledger` e remove as linhas "daquele CPF em todas as contas". AD-12 diz que o `ledger` tem chave `userId`. No código, `family_profiles` é por conta (`uq_family_profiles_master_cpf` em `master_user_id + cpf_digits`): o mesmo CPF em três contas são três `profile_id` em três usuários, ou seja, em até três partições. Não existe `userId` válido para um único comando. A história de expurgo escolhe um de dois caminhos, ambos compatíveis com a letra das ADs: (a) um comando com `userId` nulo, que cai numa partição qualquer e corre contra comandos em voo dos usuários afetados; (b) N comandos, sem atomicidade, o que permite expurgo parcial se o produtor cair no meio.
- AD-11 faz do `api` o único escritor de linhas `MANUAL`/`IMPORTADO` e do motor o único escritor de `AUTOMATICO`. "Remover as linhas daquele CPF" apaga os três tipos. Se o motor executa a remoção, viola AD-11; se o `api` executa, o "comando no `ledger`" é só o gatilho do replay, e a AD não diz isso. Duas histórias podem implementar cada uma a sua metade da remoção.
- `PurgedSubjectPort` é consultado "antes de processar" (AD-12): check-then-act. Uma confirmação de importação Kinvo em voo, já validada, grava linhas `IMPORTADO` para o `profile_id` depois do tombstone, porque a escrita do `api` não passa pelo consumer.

**Correção proposta (AD-21 mais estrita + AD nova AD-24):**
- O expurgo por CPF é executado **pelo `api`, sincronamente, numa transação**: resolve todos os `profile_id` com aquele `cpf_digits` em todas as contas, grava os tombstones de perfil, apaga as linhas do livro de qualquer origem (exceção explícita a AD-11, a única além de FR-4.7) e grava `recalc_pending_from` para cada usuário afetado. Depois do commit, publica **um comando `CpfExpurgado` por usuário afetado** (chave `userId`), via a mesma tabela de pendências de AD-13, para o varredor reemitir.
- O motor, no replay, apaga projeção e cotas da combinação do `profile_id` expurgado e nunca regenera automático para `profile_id` com tombstone.
- Toda escrita no livro (inclusive confirmação de importação e lançamento manual) verifica o tombstone **dentro da transação**, com `SELECT ... FOR UPDATE` em `family_profiles`/`user_ledger_state`, não antes dela.

---

## F-02 — Identidade da chave `userId`: `users.id` × `google_sub` · **Crítico**

**Unidades:** história "Importação B3 grava no livro (AD-BROWNFIELD-2)" × história "Tela de lançamentos / Importação Kinvo".

**Como divergem cumprindo as ADs:** AD-BROWNFIELD-1 obriga `Authentication.getName()` (= `users.id`) só em endpoints **novos**. O pipeline B3 é legado: `FamilyProfileController` usa `jwt.getSubject()`, e `family_profiles.master_user_id` guarda o `google_sub`. A história B3 grava linhas no livro e publica no `ledger` com o `userId` que já circula no evento `trade-extracted`, que é o legado. A tela de lançamentos publica com `users.id`. Mesma pessoa, duas chaves, duas partições: dois replays concorrentes do mesmo usuário (o que AD-10 diz impedir), dois `user_ledger_state`, e `ledger_entries.user_id` com dois formatos. O `UserDataPurgeAdapter` já expurga "pelos dois IDs" justamente por isso.

**Correção proposta (AD-12 mais estrita):** "`userId` no envelope, na chave de partição, em `ledger_entries.user_id`, `wallets`, `user_ledger_state` e `push_device_tokens` é **sempre `users.id`**. Adapters legados (B3, `family_profiles`) traduzem `google_sub → users.id` na fronteira antes de gravar ou publicar. `ledger_entries.profile_id` referencia `family_profiles.id`; o dono do perfil é resolvido por `users.id`." Adicionar teste de contrato: produtor B3 e produtor F6 do mesmo usuário geram a mesma chave Kafka.

---

## F-03 — Chave de evento como coluna gerada única: proventos importados sem data-com e eventos por CPF + corretora · **Crítico**

**Unidades:** "Importação Kinvo (proventos `IMPORTADO`)" × "Motor de replay (geração de `AUTOMATICO`, FR-4.7)"; e "Eventos corporativos FR-5.2" × "índice único da AD-14".

**Como divergem cumprindo as ADs:**
1. AD-14 define a chave como ativo + tipo + **data-com** + carteira + CPF, coluna gerada com índice único. FR-4.9 diz que proventos importados **não têm data-com** e casam por data de pagamento. Para um `IMPORTADO` sem data-com, a coluna gerada fica nula e o índice não protege nada. O motor gera o `AUTOMATICO` com data-com preenchida: chaves diferentes, nenhuma violação, **provento em dobro**, exatamente o que FR-4.5/4.9 proíbem. A história do importador pode até gravar uma data-com inferida, e a do motor não saberia disso.
2. FR-5.2 calcula o evento por **CPF + corretora** e redistribui entre carteiras. Se o mesmo CPF tem o ativo em duas corretoras dentro da mesma carteira, o cálculo gera duas linhas com a mesma chave (a chave não inclui corretora). O índice único derruba a transação do replay, o comando vai para a DLQ e o usuário fica preso em `recalculating: true`.
3. FR-4.7: substituir o `IMPORTADO` pelo `AUTOMATICO` exige apagar e inserir na mesma transação, e na ordem certa; a AD não diz que a substituição é delete-then-insert numa transação, nem como o motor encontra o `IMPORTADO` correspondente (por qual chave).

**Correção proposta (AD-14 reescrita na parte da chave):**
- Duas colunas geradas: `event_key_exdate` (ativo, tipo, data-com, carteira, CPF, **corretora**) e `event_key_paydate` (ativo, tipo, data de pagamento, carteira, CPF, **corretora**), ambas com índice único parcial em origem ≠ `MANUAL`. O motor casa por `exdate` quando a linha tem data-com, senão por `paydate`; a agenda sempre fornece as duas.
- Ou: a unidade da linha automática é carteira + CPF + **corretora** + ativo, e a chave inclui `broker_id`. Escolher uma das duas formas e fixar na AD.
- A substituição FR-4.7 é "apagar `IMPORTADO` não travado + inserir `AUTOMATICO`" na mesma transação do replay do usuário.

---

## F-04 — Alcance do comando e unidade do replay: "ativos afetados" × edição que muda ativo/carteira/CPF × evento somando carteiras · **Alto**

**Unidades:** "Tela de lançamentos (editar/mover em lote, FR-6.3/6.8)" × "Motor de replay".

**Como divergem cumprindo as ADs:**
- AD-10 faz o replay de "(usuário, ativos afetados) a partir da data D" e coalesce o lote "pelo menor D". Não diz que o conjunto de ativos do lote é a **união**: um consumer que coalesce por D e usa o payload do último comando cumpre a regra e perde ativos.
- Uma edição que troca o ativo (PETR3 → PETR4), a carteira ou o CPF precisa de replay do estado **antigo e do novo**. Se o comando leva só o estado novo, a combinação antiga fica com posição fantasma.
- AD-14 calcula eventos sobre CPF + corretora **somando carteiras**. Se o motor fizer replay só da combinação afetada (carteira B, para onde o lote foi movido), a quantidade pós-desdobramento da carteira A, distribuída a partir do total, fica velha, e a sobra de arredondamento pode ficar nas duas carteiras ou em nenhuma.

**Correção proposta (AD-10 mais estrita):** "A unidade mínima de replay é **(usuário, ativo)** em todas as carteiras e CPFs do usuário. Todo comando do `ledger` leva `affectedAssets` com o ativo **antes e depois** da mudança e o D = min(data antiga, data nova). O coalescimento faz união de `affectedAssets` e mínimo de D." Ativo renomeado/incorporado (mudança de ticker) entra como par de ativos ligado.

---

## F-05 — Conclusão do recálculo sem compare-and-set: `recalc_pending_from` zerado pelo replay errado · **Alto**

**Unidades:** "Tela de lançamentos (salvar → flag `recalculating`)" × "Motor (zera o campo ao concluir)" × "Varredor ShedLock".

**Como divergem cumprindo as ADs:** O motor lê `recalc_pending_from = D1`, faz o replay; enquanto isso o `api` grava uma edição nova e mantém `min(D1, D2) = D1` (nada muda no campo). O motor conclui e zera. O comando da edição nova ainda está na fila, mas a UI recebe o SSE de conclusão, lê `recalculating: false` e mostra a projeção **sem** a edição que o usuário acabou de salvar. Se esse comando se perder (o motivo de AD-13 existir), o varredor não o reemite, porque o campo já está nulo. Também não há como o app saber se o `PosicoesRecalculadas` recebido inclui a escrita dele.

**Correção proposta (AD-13 mais estrita):** `user_ledger_state` ganha `ledger_version` (incrementado pelo `api` em toda escrita, na mesma transação) e `projected_version`. O comando leva a versão; o motor grava `projected_version = versão processada` e só zera `recalc_pending_from` com **compare-and-set** (`WHERE ledger_version = :lida`). `recalculating = ledger_version > projected_version`. A resposta de escrita devolve `ledger_version`, e o SSE/`PosicoesRecalculadas` também, para o app saber quando a própria escrita já está refletida (read-your-writes).

---

## F-06 — Push de evento corporativo × consumo broadcast do `portfolio` · **Alto**

**Unidades:** "Push de evento corporativo (AD-20, FR-8.4)" × "SSE de conclusão (AD-13) com `portfolio` em broadcast (AD-12)".

**Como divergem cumprindo as ADs:** AD-12 manda o `api` consumir `portfolio` **em broadcast, um consumer group por pod**, para o SSE achar o pod da conexão. AD-20 manda o `api` disparar o push "ao consumir `PosicoesRecalculadas` com causa evento corporativo". A história de push pendura o listener no mesmo consumer: com N pods, **N pushes** iguais. Além disso, todo replay futuro que atravesse a data do evento (uma edição antiga, um desfazer importação) republica `PosicoesRecalculadas` com a mesma causa, e o push sai de novo.

**Correção proposta (AD-20 mais estrita):** "O push de evento corporativo é disparado por um consumer **de grupo compartilhado** (`api-push`), separado do broadcast do SSE, e deduplicado por tabela `push_dispatches` com único (`user_id`, `push_type`, `event_key`). O motor só marca a causa `EVENTO_CORPORATIVO` na **primeira** aplicação de uma chave de evento ao usuário." A mesma tabela serve ao semanal, com único (`user_id`, `WEEKLY_INCOME`, semana).

---

## F-07 — Fan-out de `market-events`: alvo e D de corrigido/cancelado, e projeção velha · **Alto**

**Unidades:** "Rotina de agenda 05h (`api`)" × "Fan-out (`valuation-service`)" × "Motor".

**Como divergem cumprindo as ADs:** A spine diz "fan-out por usuário com o ativo na data-com". Para `corrigido` com data-com nova, ou `cancelado`, há usuários com automáticos gravados na data-com **antiga** que não têm o ativo na nova: o fan-out não os acha e os automáticos ficam órfãos (FR-4.14 quebrada). Se o fan-out lê a **projeção** (`wallet_positions`) e a projeção do usuário está pendente, o usuário escapa; se lê o livro, precisa refazer o replay para saber a posição na data-com. Nenhuma AD diz qual D o comando de fan-out leva. E a chave `ticker` separa os eventos de um ativo que muda de ticker em duas partições sem ordem.

**Correção proposta (AD-17 + AD-12):** "O alvo do fan-out é a **união** de: usuários com qualquer linha do livro naquele ativo com data ≤ maior data-com envolvida, e usuários com linhas cuja chave de evento casa com a versão anterior do evento. O comando `EventoDeMercado` leva D = min(data-com antiga, nova). O fan-out lê só o livro (nunca a projeção). A agenda é commitada **antes** da publicação em `market-events` (outbox), para que qualquer replay posterior a veja." Mudança de ticker é tratada como evento de mercado sobre os dois tickers, com chave do ticker novo.

---

## F-08 — Cota diária e backfill de cotações: sem gatilho e com segundo escritor · **Alto**

**Unidades:** "Visão de carteiras / TWR (F7)" × "Backfill de cotações (AD-19)" × "Motor de replay".

**Como divergem cumprindo as ADs:** AD-10 só aciona o motor por comando do `ledger`, isto é, por mudança no livro. A série diária de cota precisa avançar **todo dia** com o fechamento, mesmo sem lançamento: nenhuma AD diz quem dispara o cálculo da cota de hoje, então a série para no último lançamento. AD-19 diz que "um backfill concluído dispara recálculo só das cotas", mas não por qual tópico: se for um listener por ticker no `valuation-service` fora da partição do usuário, ele grava `wallet_quota_daily` em paralelo com um replay completo do mesmo usuário. São dois escritores, e AD-10 diz que só há um. Também não está fixado quem grava `stock_price` (hoje `api` e `valuation-service` têm adapters).

**Correção proposta (AD-19 mais estrita):** "Fechamento diário e backfill de cotações publicam `CotacoesAtualizadas` (ticker, data mínima) em `market-events`; o fan-out converte em comando `RecalcularCotas` no `ledger` com chave `userId` e D = data mínima. Só o consumer do `ledger` grava `wallet_quota_daily`. O `api` é o único escritor de `stock_price`." Definir na AD se a cota do dia corrente é materializada pelo motor após o fechamento ou calculada on-read sobre a última cota materializada.

---

## F-09 — Confirmação da importação Kinvo × escritas concorrentes no livro · **Alto**

**Unidades:** "Importação Kinvo — prévia e confirmação (AD-18)" × "Importação B3 / lançamento manual / segunda aba com a mesma sessão".

**Como divergem cumprindo as ADs:** A duplicata da FR-1.14 (compras e vendas incluídas) é calculada na prévia contra o livro naquele momento. Compras e vendas não têm chave única no banco (a chave de evento só cobre proventos/eventos). Entre a prévia e a confirmação, um upload B3 ou um lançamento manual grava a mesma operação, e a confirmação grava a duplicata. Um duplo toque em "confirmar", ou retry do cliente por timeout de NFR-1, grava a sessão duas vezes. A pré-validação de venda por dry-run (AD-14) também roda sobre o estado da prévia, não sobre o do commit.

**Correção proposta (AD-18 mais estrita):** "A confirmação: (1) transita `import_sessions.state` de `PREVIEW` para `CONFIRMING` com compare-and-set (idempotente; um segundo pedido devolve o resultado do primeiro); (2) adquire o lock do usuário (`SELECT ... FOR UPDATE` em `user_ledger_state`), o mesmo usado por toda escrita do livro; (3) **refaz** a detecção de duplicatas da FR-1.14 e o dry-run de venda dentro desse lock; (4) grava linhas e `recalc_pending_from` na mesma transação." Toda escrita no livro passa pelo mesmo lock de usuário.

---

## F-10 — Desfazer importação (FR-1.11) × descarte do arquivo (AD-18) · **Alto**

**Unidades:** "Desfazer importação" × "Importação posterior que ignorou linhas por duplicata".

**Como divergem cumprindo as ADs:** FR-1.11 exige reavaliar "as importações posteriores que deixaram de importar linhas por duplicata" com a sessão desfeita. AD-18 descarta o xlsx na confirmação e guarda em `import_sessions` só o estado da prévia. Se a história de importação guardar apenas contagens de ignorados (suficiente para AD-23), a história de desfazer não tem como reimportar as linhas que tinham sido puladas: o patrimônio fica menor do que o do Kinvo, sem erro visível.

**Correção proposta (AD-18 mais estrita):** "Toda linha ignorada por duplicata é persistida estruturada (sem o arquivo) em `import_skipped_rows`, com referência ao `ledger_entry` que a causou. Desfazer a sessão A reativa, na mesma transação, as linhas puladas de sessões posteriores cujo `ledger_entry` de referência pertencia a A, como `IMPORTADO` daquela sessão posterior." A tabela entra no `UserDataPurgeAdapter` e no `purgeProfileData` (AD-21).

---

## F-11 — Escritor único violado por estados derivados: `INCONSISTENTE`, avisos de duplicata e corte da migração · **Médio**

**Unidades:** "Motor (marca venda acima da posição como `INCONSISTENTE`, gera aviso FR-4.12)" × "Tela de lançamentos (edita/resolve avisos, grava trava)".

**Como divergem cumprindo as ADs:** AD-14 manda o motor marcar a **linha** `INCONSISTENTE`, mas a linha é `MANUAL`/`IMPORTADO`, de dono exclusivo do `api` (AD-11). Se a marca é uma coluna de `ledger_entries`, o motor e o `api` disputam a mesma linha: uma edição do usuário que corrige a venda corre com o replay que a marca. O mesmo ocorre com avisos de duplicata (FR-4.12, gerados pelo motor e resolvidos pelo `api`) e com `profile_migration_cutoff` (definido pelo `api` na importação e lido pelo motor; quem recalcula após desfazer?).

**Correção proposta (AD-11 mais estrita):** "Estado derivado pelo motor nunca é coluna de linha do `api`: vive em tabelas do motor (`ledger_entry_diagnostics`, `ledger_warnings`), recriadas a cada replay e indexadas pelo id da linha. O `api` grava só a resolução do usuário (`warning_resolutions`), que o motor lê. `profile_migration_cutoff` é escrito só pelo `api`, na confirmação e no desfazer, na mesma transação das linhas."

---

## F-12 — Pipeline B3 × Importação Kinvo: corte da migração, sessão e recálculos parciais · **Médio**

**Unidades:** "B3 grava no livro como `IMPORTADO` (AD-BROWNFIELD-2)" × "Importação Kinvo (AD-18, FR-1.9)".

**Como divergem cumprindo as ADs:** O `KafkaTradeExtractedConsumer` grava em lotes com progresso; se cada lote publica um comando, o motor faz replays de importação incompleta e o painel oscila. Linhas B3 `IMPORTADO` não têm `import_session_id` (NFR-6) e não podem ser desfeitas por FR-1.11. A FR-1.9 diz "a primeira importação de cada CPF define o corte": uma história conta a B3 e a outra não, e os automáticos começam em datas diferentes conforme a ordem dos uploads.

**Correção proposta (AD-18 estendida):** "Toda importação (Kinvo ou B3) cria um `import_sessions` com `source` ∈ {`KINVO`, `B3`}. A B3 publica **um** comando ao concluir a sessão (não por lote). Somente sessões com histórico de proventos (Kinvo) definem `profile_migration_cutoff`" (ou a regra oposta, mas fixada).

---

## F-13 — Aposentadoria de `trades` × leitores legados (GPS, snapshot de IA, valuation) · **Alto**

**Unidades:** "Migração técnica `trades` → livro (AD-9)" × "GPS / Graham / snapshot de IA por carteira (AD-3)".

**Como divergem cumprindo as ADs:** AD-9 proíbe código **novo** de ler `trades`, mas o código existente lê: `PortfolioSnapshotJpaAdapter` (`valuation-service`, `FROM trades t`, filtrado por tag) e mais quatro classes no `api`/`common`. A história da migração cumpre a AD e deixa esses leitores vendo uma tabela congelada: a IA, o GPS e as posições legadas mostram um patrimônio diferente do painel novo. O snapshot ainda filtra por **tag**, e FR-3.4 tira as metas da tag.

**Correção proposta (AD-9 mais estrita):** "Na mesma entrega da migração, todo leitor de `trades` passa a ler a projeção (`wallet_positions`) por um `PositionsQueryPort` em `common`, com escopo carteira ou usuário. `trades` é renomeada para `trades_legacy_ro` no changelog da migração, para que um leitor esquecido falhe em teste. O snapshot de IA (AD-3) é por `wallet_id`."

---

## F-14 — Leituras que decidem sobre projeção em recálculo: aporte, Cerrado, push semanal · **Médio**

**Unidades:** "Sugestão de aporte / Cerrado por carteira (AD-16, AD-1)" e "Push semanal (AD-20)" × "Motor de replay".

**Como divergem cumprindo as ADs:** AD-13 obriga a **devolver** `recalculating: true`, mas não diz o que um consumidor que **decide** faz com isso. A sugestão de aporte calcula sobre posições velhas logo após uma importação. O push semanal das 18h lê os automáticos da semana; se o replay apaga e regenera os automáticos ≥ D em mais de uma transação, o push lê o buraco, conclui "semana sem renda" (FR-8.2) e não envia, ou envia valor errado. Ao mover lançamentos entre carteiras, as notas do Cerrado (por `wallet_id`) não acompanham; o ativo entra na carteira destino com nota 10 sem aviso.

**Correção proposta (AD-10 + AD-20 + AD-16):** "O replay de um usuário é **uma transação** (ou grava numa geração nova e troca o ponteiro), para que nenhum leitor veja a projeção pela metade. Casos de uso que decidem (aporte, push semanal) esperam ou pulam usuários com `recalculating`: o semanal adia aquele usuário até 1 h e, se continuar pendente, envia com a projeção commitada mais recente, deduplicado por `push_dispatches`. A nota de um ativo numa carteira nasce 10 na primeira posição, e mover lançamentos não copia notas (fixar na AD)."

---

## F-15 — Expurgo de conta (tópico legado `user-data-purged`) × comandos do `ledger` em voo · **Alto**

**Unidades:** "Expurgo de conta (AD-21, `UserDataPurgeAdapter`)" × "Motor de replay".

**Como divergem cumprindo as ADs:** O expurgo de conta apaga `ledger_entries`, projeção, cotas e `user_ledger_state`. Um comando do `ledger` publicado antes, ou reemitido pelo varredor, chega depois. O motor checa `PurgedSubjectPort` antes de processar (cumpre AD-12), mas o replay que começou um milissegundo antes do expurgo grava `wallet_positions`/`wallet_quota_daily` depois do commit do expurgo e **ressuscita** projeção de usuário apagado, com o `AccountDeletionIT` passando (o teste não tem o motor concorrente).

**Correção proposta (AD-21 mais estrita):** "A transação de escrita do motor começa com `SELECT ... FOR UPDATE` em `user_ledger_state` do usuário; se a linha não existe ou há tombstone, descarta o trabalho. O expurgo de conta apaga `user_ledger_state` **primeiro**, sob o mesmo lock. O varredor nunca reemite para usuário com tombstone." Adicionar ao `AccountDeletionIT` um caso com comando de replay em voo.

---

## Pares examinados sem furo novo

- **Planos (AD-22) × motor:** a regra "limite só na escrita, motor ignora plano" é suficiente; a FR-2.11 (excluir, desfazer em carteira somente leitura) cabe no `api`.
- **Quarentena por ticker × Cerrado por carteira:** a quarentena é global por ticker e só bloqueia aporte; não há segundo dono.
- **Rotina de agenda × NFR-5:** cursor intacto e outbox (F-07) cobrem a fonte fora do ar.

## Resumo das ADs a criar ou endurecer

| Finding | AD | Mudança |
| --- | --- | --- |
| F-01 | AD-21, nova AD-24 | Expurgo de CPF síncrono no `api` em todas as contas + N comandos `CpfExpurgado`; tombstone checado dentro da transação |
| F-02 | AD-12 | `userId` = `users.id` em tudo; tradução `google_sub` na fronteira |
| F-03 | AD-14 | Chave com corretora; chave por data de pagamento para importados; substituição FR-4.7 transacional |
| F-04 | AD-10 | Unidade de replay (usuário, ativo); `affectedAssets` antes/depois; coalescimento por união |
| F-05 | AD-13 | `ledger_version`/`projected_version` com CAS; versão no SSE |
| F-06 | AD-20 | Push em grupo compartilhado + `push_dispatches` único |
| F-07 | AD-17, AD-12 | Alvo do fan-out = união; D explícito; outbox da agenda |
| F-08 | AD-19 | `CotacoesAtualizadas` → comando no `ledger`; `api` único escritor de `stock_price`; gatilho da cota diária |
| F-09 | AD-18 | Confirmação com CAS + lock do usuário + revalidação |
| F-10 | AD-18 | `import_skipped_rows` persistidas |
| F-11 | AD-11 | Estado derivado em tabelas do motor |
| F-12 | AD-18 | Sessão para B3; um comando por sessão; regra do corte |
| F-13 | AD-9 | Leitores legados migrados; `trades` renomeada |
| F-14 | AD-10, AD-16, AD-20 | Replay atômico; política para leitores que decidem |
| F-15 | AD-21 | Lock em `user_ledger_state` no motor; teste de corrida |
