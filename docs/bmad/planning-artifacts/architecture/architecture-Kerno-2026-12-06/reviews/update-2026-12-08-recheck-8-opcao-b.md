# Recheck 8: opção b com "posição na corretora" e `broker_position_wallets`

Data: 2026-12-08. Revisor adversarial independente.

Escopo:
1. Status dos achados do recheck 7 (A1–A7, M1–M8).
2. Somente problemas CRÍTICOS ou ALTOS novos, introduzidos pelas correções. Médios residuais aparecem no fim, de forma curta.

Arquivos: `ARCHITECTURE-SPINE.md` (spine) e `prds/prd-Kerno-2026-12-05/prd.md` (PRD). As linhas citadas vêm de `grep -n` no estado atual.

**Resumo:**
- A1–A7: 4 fechados (A2, A3, A5, A7) e 3 parciais (A1, A4, A6).
- M1–M8: todos fechados.
- Achados novos: 0 críticos, 1 alto e 5 médios.
- Não sobrou nenhum resto de `combination_wallets` nem de `CARTEIRA_DIVIDIDA`: o `grep` nos dois arquivos volta vazio.

---

## 1. Status do recheck 7

| ID | Status | Evidência e resíduo |
| --- | --- | --- |
| A1 | **Parcial** | **Fechado para a mudança de carteira.** As chaves não têm mais carteira: spine:192–193 e PRD:214 (FR-4.9). A mudança só reescreve `wallet_id`: spine:82. A linha travada cuja corretora foi editada continua suprimindo pela chave de origem antiga: spine:128.<br>**Aberto para a fusão de corretoras e a união de ativos** (spine:90, spine:91). A spine ainda "reescreve `broker_id`, `origin_event_key` e `origin_payment_key` das linhas restantes" sem dizer se o conjunto é o da corretora **atual** ou o da corretora **de origem**. Também não diz se a reescrita troca só o componente afetado ou recalcula a chave a partir dos valores atuais. Cenário: um provento travado tinha a corretora editada de XP (absorvida) para Itaú, e a chave de origem continua com XP. Se o job selecionar pelo `broker_id` atual, essa linha fica de fora, e o automático regerado para a corretora sobrevivente não é suprimido. O resíduo é **Médio** (R1), porque a fusão é uma operação rara do admin. |
| A2 | **Fechado** | O vínculo nunca é apagado e só prende a carteira com uma linha `MANUAL`/`IMPORTADO` visível. Num vínculo vazio, a escrita move a posição inteira, com lápides: spine:81. A exclusão de carteira leva os vínculos vazios para a padrão: spine:81 e PRD:165 (FR-2.8). As chaves sem carteira eliminam a ressurreição por chave. A verificação acontece no `api`, sob a AD-25. |
| A3 | **Fechado** | Para B3 e Open Finance, a carteira vem do vínculo. Sem vínculo, vem da carteira da sessão ou da padrão. "Consumidor Kafka nunca responde 422 por carteira": spine:80. O conflito com o plano gratuito ficou aberto e está no N1. |
| A4 | **Parcial** | Não existe mais posição dividida. Com as posições em carteiras diferentes, as linhas absorvidas vão para a carteira do vínculo sobrevivente, o vínculo absorvido é apagado e o sistema gera `CARTEIRA_MOVIDA` (spine:83). Restam três pontos, todos **Médios** (R2):<br>(a) A regra só cobre "carteiras diferentes". No caso mais comum, as duas posições na **mesma** carteira, e no caso em que **só existe o vínculo absorvido**, a spine não diz o que acontece com `broker_position_wallets`. Um `UPDATE … SET broker_id` colide com a chave única de spine:79, e o job daquele usuário entra em retry sem fim.<br>(b) Quando o vínculo sobrevivente está vazio (só lápides) e o absorvido tem as compras visíveis, a posição real vai para uma carteira que o usuário tinha esvaziado.<br>(c) `CARTEIRA_MOVIDA` não tem dono declarado na AD-11 (spine:131). Não está dito se o tipo é do job/`api` nem se o usuário pode resolvê-lo. |
| A5 | **Fechado** | A reinserção ao desfazer segue o vínculo: spine:80. |
| A6 | **Parcial** | A decisão para a **compra manual** foi tomada: spine:84 e PRD:168 (FR-2.11). Ela não cobre os outros caminhos de escrita nem a AD-22 (spine:313, intocada). Esse resíduo é o achado **N1 (Alto)**. |
| A7 | **Fechado** | Os dois termos estão separados no glossário (PRD:54–55) e na spine (spine:79). O FIFO das frações é "dessa posição na corretora": spine:179. Sobra um uso solto de "combinação" com corretora na PRD:208, registrado em R3. |
| M1 | **Fechado** | A mudança de carteira e a fusão entram nas exceções da AD-11 (spine:130). A mudança não apaga mais automáticos, então o id fica estável e `push_dispatch_items.ledger_entry_id` não vira NULL. |
| M2 | **Fechado** | spine:128 diz "CPF, data ou corretora". |
| M3 | **Fechado** | PRD:208 diz "calculado sobre a quantidade de cada uma", sem rateio. Ver R3 para o termo. |
| M4 | **Fechado** | No provento manual, a carteira vem do vínculo: PRD:192 (FR-4.1). |
| M5 | **Fechado** | Sem vínculo, vale a carteira escolhida pelo usuário: PRD:192 e PRD:228 (FR-5.6), e spine:80. |
| M6 | **Fechado** | A prévia mostra a carteira do vínculo, e a confirmação relê o vínculo sob a trava: spine:80 e PRD:142 (FR-1.4). |
| M7 | **Fechado** | Deixou de existir, porque não há estado bloqueado. |
| M8 | **Fechado** | A chave de duplicata de fatos de evento não tem carteira: spine:264. |

---

## 2. Achados novos

### N1: o plano gratuito só trata a compra manual, e importações, edições e vendas numa posição de carteira somente leitura não têm regra

- **Severidade:** Alto
- **Local:**
  - spine:84 (só "nova compra dela é recusada");
  - spine:80 (toda linha nova segue o vínculo, e um consumidor Kafka nunca responde 422 por carteira);
  - spine:82 (editar CPF, corretora ou ativo leva a linha para a carteira do vínculo de destino);
  - spine:313 (AD-22: "limites de plano são checados só na escrita, no `api`");
  - PRD:168 (FR-2.11);
  - PRD:142 (FR-1.4).
- **Problema:** depois do downgrade, a posição (titular, XP, PETR4) está ligada à carteira B, que ficou somente leitura. Pela spine:80, qualquer linha nova dessa posição vai para B: Kinvo, B3, Open Finance, provento manual, evento manual e reinserção ao desfazer. A AD-22 manda checar o plano em toda escrita do `api`, e o consumidor B3 roda no `api`, mas ele não pode responder 422 nem tem outro destino. Há mais duas lacunas:
  - Nada é dito sobre a **venda** manual. Lançada em B, ela esbarra no plano. Lançada na padrão, recebe 422 do vínculo. O usuário fica sem como registrar uma venda real.
  - A edição da spine:82 permite levar uma compra da carteira padrão (editável) para B: basta trocar a corretora para XP. Isso cria "nova compra" na carteira somente leitura pela porta lateral.
- **Cenário de falha:** um usuário do plano gratuito sobe a planilha B3 com compras de PETR4 pela XP. Uma história grava as linhas em B, contrariando a FR-2.11. Outra checa o plano no consumidor, lança exceção, e as linhas vão para a DLQ como erro técnico e geram alerta ao time (AD-12). A sessão fica `CONCLUIDA` com linhas sumidas. O Open Finance repete a mesma falha a cada sync.
- **Correção mínima:** acrescentar à spine:84, com espelho na AD-22 e na FR-2.11:
  - Em importações (Kinvo, B3, Open Finance), uma linha de compra ou venda de uma posição ligada a uma carteira somente leitura vai para `import_session_rows` como não importada, com motivo "plano" e aviso em `ledger_notices`. Ela nunca vai para a DLQ.
  - Provento, evento e reinserção ao desfazer são aceitos, como os automáticos da AD-22.
  - Na escrita REST, uma venda manual ou uma edição que leve uma linha para a carteira somente leitura responde 422.
  - Fixar se a venda manual também fica bloqueada. A sugestão é permitir a venda, para que o usuário não fique com posição falsa.

---

## 3. Médios residuais (curtos)

- **R1** (resíduo de A1): spine:90–91. Fixar que a fusão e a união selecionam as linhas pelo componente **de origem** (corretora ou ativo da chave de origem) **e** pelo valor atual. Fixar também que substituem só esse componente das chaves de origem, a partir de colunas de origem persistidas, sem recalcular a chave pelos valores atuais. Cobrir no IT das chaves o provento travado com a corretora editada.
- **R2** (resíduo de A4): spine:83.
  - (a) Para `broker_position_wallets`: quando há vínculo sobrevivente, apagar o vínculo absorvido em todos os casos, inclusive com a mesma carteira; quando não há, reescrever `broker_id`/`asset_id` do vínculo absorvido.
  - (b) Se só um dos vínculos prende a carteira (tem linha visível), ele vence, mesmo que seja o absorvido.
  - (c) Declarar `CARTEIRA_MOVIDA` na AD-11 como tipo do `api`/job, resolvível pelo usuário e com `subject_key` = perfil + corretora + ativo.
- **R3:** PRD:208 (FR-4.3) diz "combinação carteira + CPF + corretora", o que contradiz o glossário (PRD:54). Trocar por "posição na corretora". A PRD:214 (FR-4.9) ainda põe "carteira" na correspondência de provento sem anúncio, mas a `payment_key` da spine:193 não tem carteira. Remover a carteira ali, já que ela decorre da posição na corretora.
- **R4:** a spine:288 (`push_dispatch_items`) ainda chaveia o item automático por "anúncio raiz + **carteira** + CPF + corretora", enquanto a `origin_event_key` gravada no mesmo item não tem carteira. Hoje isso não gera push repetido, porque a mudança de carteira preserva o id e o `created_at`. Mesmo assim, a chave fica divergente da AD-14. Trocar por `origin_event_key` (anúncio raiz + CPF + corretora).
- **R5:** a spine:80 e a spine:81 conflitam no **vínculo vazio** para escritores que não são a compra manual. A spine:80 diz que "toda linha nova de uma posição … vinculada entra na carteira do vínculo". A spine:81 diz que, num vínculo vazio, "uma escrita para outra carteira move a posição inteira".
  - **Cenário:** o usuário excluiu toda a PETR4/XP da carteira A para abandoná-la e depois importa o Kinvo atribuindo a B (FR-1.4), ou sobe a B3 com a sessão em B. Uma leitura grava em A e reaparece numa carteira que o usuário esvaziou, o que pode bloquear a exclusão dela (FR-2.8). A outra move as lápides para B.
  - **Correção:** dizer explicitamente que, em vínculo vazio, a carteira da atribuição Kinvo, da sessão B3/OF ou da escolha no provento ou evento manual vence e move a posição. Também que o vínculo só é criado ou alterado quando a linha é de fato gravada: uma venda reprovada pela FR-2.12 não cria vínculo.

Pontos verificados sem achado:
- O índice único de `origin_event_key` sem carteira continua correto, porque a chave usa `profile_id`, que é por conta (spine:350). O mesmo CPF em duas contas não colide.
- Casamento e supressão em `ledger_matches` estão por posição na corretora (spine:189 e spine:198).
- Dry-run e pré-validação de venda continuam pela combinação (spine:166–167).
- O modo fiscal não muda.
- No expurgo, `broker_position_wallets` está na lista de conta e no `purgeProfileData`, com `profile_id` (spine:296).
- Na concorrência do vínculo vazio, a verificação roda sob a AD-25. A mudança de carteira grava pendência, então incrementa `ledger_version`, e o motor descarta um cálculo feito com o vínculo antigo (spine:155).
- Na exclusão de carteira no plano gratuito, só posições vazias vão para a padrão, sem linha visível de compra. Por isso não há como burlar o limite.
