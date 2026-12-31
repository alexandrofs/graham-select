# Recheck 7 — mudança "opção b" (uma carteira por CPF + corretora + ativo)

Data: 2026-12-08. Revisor adversarial independente. Escopo: apenas achados CRÍTICOS/ALTOS introduzidos ou deixados pela opção b, com uma seção curta de médios no fim.

Arquivos: `ARCHITECTURE-SPINE.md` (spine) e `prds/prd-Kerno-2026-12-05/prd.md` (PRD).

**Resumo:** 0 críticos, 7 altos, 8 médios.

---

## Altos

### A1 — A mudança de carteira reescreve as chaves de origem sem dizer de quais linhas nem como: provento duplicado depois de uma edição de CPF ou corretora

- **Severidade:** Alto
- **Local:** spine:81 (AD-9, mudar de carteira), spine:193 (AD-14, chaves de origem imutáveis, exceções), spine:127 (AD-11, linha travada "mesmo que a edição tenha mudado … CPF … ou corretora"), spine:197 (supressão); PRD:235 (FR-6.3).
- **Problema:** a `origin_event_key`/`origin_payment_key` de uma linha travada guarda a carteira, o CPF e a corretora **da criação**, e não os valores atuais (é assim que a supressão sobrevive à edição, AD-11). A mudança de carteira "reescreve `wallet_id` e as chaves de origem" de "todos os lançamentos da combinação", mas não diz:
  1. se o conjunto são as linhas cujos campos **atuais** formam a combinação, ou as linhas cuja chave **de origem** aponta para ela;
  2. se a reescrita **substitui só o componente carteira** da chave de origem ou **recalcula** a chave a partir dos valores atuais da linha (o que destrói a imutabilidade que a supressão exige, por exemplo de uma data de pagamento editada). Se a chave canônica for um hash, nem há como substituir um componente sem guardar os componentes originais.
- **Cenário de falha:** um provento `AUTOMATICO` de (W1, CPF1, XP, PETR4) é editado, e o CPF passa para CPF2 (correção). A linha fica travada, com origem `root+W1+CPF1+XP`, e agora pertence à combinação (CPF2, XP, PETR4). Depois o usuário muda a combinação (CPF1, XP, PETR4) para W2. A reescrita alcança só as linhas com CPF1 atual, então a chave de origem da linha editada continua em W1. O replay gera `root+W2+CPF1+XP`, que nenhuma linha travada suprime, e nasce um **segundo provento** (financeiro, silencioso). Com a variante "recalcular a partir dos valores atuais", a edição de data de pagamento de um travado deixa de suprimir o automático original.
- **Correção mínima:** fixar na AD-14 que as chaves de origem são montadas a partir de colunas de origem persistidas (`origin_wallet_id`, `origin_profile_id`, `origin_broker_id`, `origin_asset_id` e os demais componentes), e que a mudança de carteira, a fusão e a união de ativos **substituem só o componente afetado**, nas linhas cujo componente de origem (perfil, corretora, ativo, carteira) é o da combinação movida, independentemente dos valores atuais. Adicionar esse cenário ao IT das chaves.

### A2 — Lápides e automáticos órfãos mantêm a combinação presa a uma carteira e travam a exclusão de carteira

- **Severidade:** Alto
- **Local:** spine:82 ("a linha de `combination_wallets` sai quando a combinação fica sem lançamentos"), spine:79 ("escrita só pelo `api`"), spine:128 (lápide), spine:111 (só o motor apaga `AUTOMATICO`); PRD:164 (FR-2.8), PRD:148 (FR-1.11).
- **Problema:** "sem lançamentos" não diz se lápides (ocultas em toda leitura) e `AUTOMATICO` ainda não apagados pelo replay contam. As duas leituras quebram algo:
  - **Contam:** o usuário exclui toda a PETR4 da carteira A. Os automáticos e os importados dentro da janela viram lápides invisíveis, então a combinação fica presa em A para sempre. Uma compra nova de PETR4 nessa corretora na carteira B responde 422 "está na carteira A", que aparece vazia na tela. A carteira A também não pode ser excluída (FR-2.8: tem lançamentos com `wallet_id` NOT NULL que o usuário não vê nem consegue excluir).
  - **Não contam:** a linha sai, a compra nova liga a combinação a B, e as lápides continuam em A com chave de origem em A. A supressão por `origin_event_key` não casa com `root+B+…`, e o **automático que o usuário excluiu ressuscita** em B. Isso viola a invariante.
  - Além disso, quando o `api` apaga a última compra ou desfaz a importação (FR-1.11), os `AUTOMATICO` ainda existem e a linha de vínculo fica. O motor, que depois apaga esses automáticos, não pode escrever em `combination_wallets`, e o vínculo fica órfão.
- **Correção mínima:** definir que "sem lançamentos" = sem linhas **vivas** não automáticas (`MANUAL`/`IMPORTADO` não lápide). Quando o vínculo sai, as lápides e travados restantes **seguem a próxima carteira escolhida**, pela mesma reescrita da mudança de carteira e na mesma transação. Assim, a primeira escrita numa combinação sem vínculo, mas com lápides, move as lápides. A exclusão de carteira (FR-2.8) apaga fisicamente as lápides da carteira, ou as exige movidas, e a spine diz qual. A verificação do vínculo é feita pelo `api` sobre o livro, nunca depende do motor.

### A3 — B3 e Open Finance não têm regra de carteira sob a nova invariante

- **Severidade:** Alto
- **Local:** spine:80 (só "na importação, a prévia aponta o conflito"), spine:261 (B3 linha a linha por `trade-extracted`), spine:88 (BrokerResolverPort: Kinvo, B3, Open Finance), spine:96 (tabela de consumidores de `trades`: B3 e Open Finance gravam `IMPORTADO`); PRD:141 (FR-1.4 só cobre o Kinvo).
- **Problema:** as duas fontes assíncronas não têm prévia. A spine não diz de onde vem a carteira de uma linha B3 ou Open Finance, nem o que acontece num conflito. Um 422 dentro do consumidor Kafka vira exceção → retry → DLQ, e a sessão B3 só passa a `CONCLUIDA` quando todas as linhas foram gravadas "ou foram para a DLQ". Uma história pode usar a carteira escolhida no upload (e mandar à DLQ toda linha de uma combinação já ligada); outra pode usar `combination_wallets` com fallback para a carteira padrão.
- **Cenário de falha:** o usuário tem PETR4/XP em "Aposentadoria" e sobe a planilha B3 com destino "Minha carteira". Todas as compras de PETR4 vão para a DLQ como erro técnico e geram alerta ao time (AD-12); ou então são gravadas em "Minha carteira", violando AD-9 sem qualquer aviso.
- **Correção mínima:** uma linha na AD-18. Para B3 e Open Finance, a carteira é a de `combination_wallets` quando há vínculo; sem vínculo, é a carteira da sessão (ou a padrão). Um conflito nunca acontece por construção. Se a combinação estiver em `CARTEIRA_DIVIDIDA`, a linha vai para `import_session_rows` como não importada, com `ledger_notices`, e nunca para a DLQ.

### A4 — Fusão de corretoras / união de ativos colide na chave única de `combination_wallets` e o estado "dividida" não tem representação

- **Severidade:** Alto
- **Local:** spine:79 (chave única em `user_id, profile_id, broker_id, asset_id`), spine:83 (`CARTEIRA_DIVIDIDA`, escrita bloqueada), spine:89 (job de fusão), spine:130 (donos de avisos em `ledger_notices`).
- **Problema:** ao reescrever `broker_id` (ou `asset_id`), o job leva duas linhas de vínculo (XP→W1, Clear→W2) à mesma chave. O `UPDATE` falha por chave duplicada. Como o job roda por usuário sob a AD-25, com retry em deadlock, a fusão desse usuário fica parada. Se o job apagar uma das linhas, o bloqueio de escrita "até o usuário mover" não tem de onde ser lido: `combination_wallets` só aponta uma carteira. Também não está dito:
  - quem escreve e quem apaga o aviso `CARTEIRA_DIVIDIDA`: a AD-11 dá ao motor só os "seus tipos" e ao `api` só a resolução, e o job da fusão não é nenhum dos dois explicitamente;
  - se o aviso é resolvível pelo usuário (se for, a escrita fica desbloqueada com a divisão ainda lá);
  - se a escrita em `combination_wallets` pelo job respeita "escrita só pelo `api`".
- **Correção mínima:**
  - Na divisão, o job apaga a linha de vínculo da combinação e grava o aviso `CARTEIRA_DIVIDIDA` (`subject_key` = perfil + corretora + ativo), declarado como tipo do `api`/job e não resolvível pelo usuário.
  - A guarda de escrita lê "combinação sem vínculo **e** com linhas vivas em mais de uma carteira" ou a existência do aviso.
  - A mudança de carteira recria o vínculo e apaga o aviso na mesma transação.
  - O job declarado como parte do `api`.

### A5 — Desfazer importação reinsere linhas ignoradas por duplicata sem regra de carteira

- **Severidade:** Alto
- **Local:** spine:262 (AD-18 Desfazer: "reinsere as linhas de sessões posteriores … ignoradas por duplicata"), spine:263 (chave de duplicata da FR-1.14 sem carteira), spine:80; PRD:148 (FR-1.11), PRD:151 (FR-1.14).
- **Problema:** a chave de duplicata de compra e venda (ativo, CPF, corretora, data, tipo, quantidade, preço) não inclui carteira. Uma sessão posterior pode ter atribuído a carteira B a uma linha ignorada como duplicata de uma linha da sessão 1 em A. Isso não gerou conflito, porque a linha não foi gravada. Ao desfazer a sessão 1, a reinserção grava essa linha em B, enquanto a combinação ainda tem outras linhas (manuais, de outra sessão) em A. O resultado viola a AD-9 sem passar pela guarda de 422, ou o desfazer, síncrono, falha inteiro.
- **Correção mínima:** a reinserção usa a carteira do vínculo vigente da combinação. Sem vínculo, usa a carteira gravada na linha da sessão. Fica dito que o desfazer nunca falha por conflito de carteira.

### A6 — Plano gratuito após downgrade: ativo de carteira somente leitura fica impossível de comprar

- **Severidade:** Alto (regra de produto contraditória com a opção b)
- **Local:** PRD:167 (FR-2.11: só a carteira padrão é editável, e não se pode mover para a padrão), PRD:160 (FR-2.4), spine:80 (422), spine:312 (AD-22, limites checados só na escrita).
- **Problema:** depois do downgrade, a combinação (titular, XP, PETR4) está na carteira B, somente leitura. Uma compra nova de PETR4 pela XP:
  - na carteira padrão, responde 422, porque a combinação está ligada a B;
  - em B, é bloqueada pelo plano;
  - mover a combinação para a padrão é proibido pela FR-2.11.

  As importações B3/Kinvo seguintes também não conseguem gravar essa combinação. O único caminho é excluir todo o histórico de B, que ainda esbarra na A2.
- **Correção mínima:** decidir no PRD uma das saídas e espelhar na AD-22: (a) permitir mover **combinações inteiras** de carteira somente leitura para a padrão (a restrição original existia para impedir burlar o limite de carteiras, o que não se aplica a mover para a padrão), ou (b) aceitar compras/linhas importadas numa carteira somente leitura quando a combinação já está ligada a ela.

### A7 — "Combinação" tem duas definições, e a spine usa as duas sem qualificar

- **Severidade:** Alto (leva histórias a escopos incompatíveis de mudança de carteira, FIFO e bloqueio)
- **Local:** PRD:54 (glossário: **Combinação = carteira + CPF + ativo**); spine:79–83 ("move **todos** os lançamentos da combinação", "a combinação fica sem lançamentos", "bloqueia novas escritas na combinação", todos no sentido CPF + corretora + ativo); spine:166 ("combinação do PRD, carteira + CPF + ativo"); spine:178 ("frações pendentes dessa combinação"); spine:194 ("mesmo anúncio raiz e combinação").
- **Problema:** quem lê a AD-9 com o glossário do PRD implementa a mudança de carteira movendo carteira + CPF + ativo, isto é, **todas as corretoras** daquele CPF e ativo na carteira. A FR-6.3 diz CPF + corretora + ativo. O FIFO do leilão também fica ambíguo: frações de todas as corretoras ou só da corretora do leilão.
- **Correção mínima:** dar outro nome à unidade de vínculo ("vínculo CPF + corretora + ativo", por exemplo) no glossário do PRD e na AD-9, e substituir "combinação" nas spine:79–83 e 178 por esse nome. Fixar que o FIFO do leilão é por carteira + CPF + **corretora** + ativo.

---

## Médios (curtos)

- **M1** — spine:129 (AD-11, "Exceções explícitas"): o `api` apaga `AUTOMATICO` não travados na mudança de carteira (spine:81), mas a lista de exceções ao dono do motor só traz a FR-4.7 e o expurgo. Incluir a mudança de carteira (e a fusão) nessa lista. Efeito colateral a registrar: o automático perde a identidade estável (o id muda), e `push_dispatch_items.ledger_entry_id` vira NULL.
- **M2** — spine:127: "mesmo que a edição tenha mudado carteira": editar a carteira de uma linha isolada não existe mais (FR-6.3). Trocar por "CPF, data ou corretora" e dizer que a carteira só muda pela mudança da combinação.
- **M3** — PRD:207 (FR-4.3): "rateado pela quantidade de cada uma" é resto do modelo de rateio. O valor é quantidade da carteira + CPF + corretora × valor por ação (spine:210).
- **M4** — PRD:191 (FR-4.1): o provento manual ainda pede "carteira", enquanto o evento manual (FR-5.6, PRD:227) deriva a carteira do vínculo. Alinhar: a carteira vem pré-preenchida pelo vínculo e não é editável quando o vínculo existe.
- **M5** — spine:168 / PRD:227: evento manual (ou provento manual) numa combinação **sem vínculo** (sem linhas, ou vínculo removido conforme A2) não tem carteira definida. Dizer que a escrita é rejeitada com 422 ou que vai para a carteira escolhida.
- **M6** — spine:80: a prévia do Kinvo é calculada fora da trava. Dizer que a confirmação, sob a AD-25, **reavalia** o vínculo e manda ao relatório de não importadas a linha que passou a ter conflito (por exemplo, uma linha B3 chegou entre a prévia e a confirmação). Isso também alinha a PRD:141 ("não entram até o usuário escolher") com a spine:80 ("vai para o relatório… até reatribuir"): definir se a confirmação fica bloqueada ou parcial e como o usuário reatribui depois (reimportar o arquivo, com a duplicata cuidando do resto).
- **M7** — spine:83: "bloqueia novas escritas na combinação" não diz se o bloqueio inclui excluir, criar lápide, desfazer importação (FR-1.11), resolver aviso e expurgo. O expurgo e o desfazer precisam continuar permitidos.
- **M8** — spine:263: a chave de duplicata de fatos de evento inclui a carteira, e a de compra e venda não. Sob a opção b, a carteira é função de CPF + corretora + ativo e não deveria entrar na chave do fato. Do jeito atual, um fato reimportado depois de uma mudança de carteira não é reconhecido como duplicata e vai a conflito em vez de ser ignorado.
