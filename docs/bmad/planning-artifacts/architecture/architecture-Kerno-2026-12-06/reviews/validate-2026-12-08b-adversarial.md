# Revisão adversarial — Spine Kerno: Gestão Operacional de Carteiras (2026-12-08, rodada b)

- **Alvo:** `ARCHITECTURE-SPINE.md` (status `final`, atualizado em 2026-12-08, já com as emendas de "uma carteira por posição na corretora")
- **Método:** montar pares de histórias que cumprem cada AD à letra e mesmo assim divergem ou produzem número errado, conferindo com o PRD e o código em `backend/`
- **Escopo:** a spine não foi alterada

## Veredito

**Aprovável com um Update focado antes de fatiar as histórias do livro, do replay e da importação.** Não achei furo crítico. O paradigma (livro único, replay único, dono por origem, trava por usuário, vínculo posição → carteira) se sustenta. Há 5 furos altos, nas bordas entre "validar na escrita" e "calcular no replay". Todos se fecham apertando as AD-9, AD-14 e AD-18, sem redesenho.

| Severidade | Qtde |
| --- | --- |
| Crítico | 0 |
| Alto | 5 |
| Médio | 8 |
| Baixo | 2 |

## Altos

### H-1 — Pré-validação de venda linha a linha depende da ordem de chegada

- **Unidade A (consumidor B3/SINACOR, AD-18, AD-25):** grava um `trade-extracted` por transação e, em cada venda, roda a pré-validação da FR-2.12 contra o livro daquele instante. "Venda reprovada nunca é aceita" (AD-14).
- **Unidade B (confirmação Kinvo, AD-18):** grava o lote numa transação. A spine não diz se valida linha a linha na ordem do arquivo ou o conjunto inteiro em ordem cronológica.
- **Colisão:** a chave Kafka atual é `userId:ticker` (`KafkaTradeExtractionEventPublisher`), então a ordem é a do arquivo. Num arquivo em ordem decrescente de data, num retorno do Open Finance sem ordem garantida ou numa compra reprocessada da DLQ, a venda chega antes da compra e é rejeitada. A posição fica inflada e o ganho de capital some. O mesmo arquivo dá resultados diferentes em A e B. A AD-14 trata só do caso "venda depois de desdobramento".
- **Fecha com (AD-18/AD-14):** em toda importação, a pré-validação é do **conjunto** da sessão, mesclado ao livro e ordenado pela regra canônica de H-2. No B3, as linhas ficam em `import_session_rows` e são aplicadas numa transação quando o arquivo termina. Se a gravação continuar por linha, a venda de importação é aceita e a insuficiência vira `INCONSISTENTE`, reavaliada no fim da sessão (isso exige emendar a FR-2.12). Dizer também o destino de uma venda rejeitada que venha de consumidor (relatório da sessão, não DLQ).

### H-2 — Não há ordem canônica entre lançamentos da mesma data

- **Unidade A (história do replayer):** ordena por data e `id` (UUID, aleatório).
- **Unidade B (história de eventos/IR):** replica o código atual de IR, que ordena compra antes de venda e depois por `createdAt` (`GetTaxMonthlyCapitalGainsUseCase`).
- **Colisão:** a AD-14 exige determinismo, mas não define a ordem entre compra, venda, aplicação de evento na data-ex, amortização/restituição no pagamento e `LEILAO_FRACAO`. Se a venda do dia roda antes da compra, o PM e o ganho mudam, ou nasce `INCONSISTENTE` falso. Se o desdobramento é aplicado depois da compra feita na própria data-ex, essa compra (já na base nova) é multiplicada de novo. O teste "replay do zero = replay de D" passa com qualquer uma das ordens.
- **Fecha com (AD-14):** ordem total única em `common`. Sugestão: data efetiva → aplicação de evento → compras → amortização/restituição → vendas → leilão → desempate estável (`trade_date`, `created_at`, `id`). A pré-validação mede o saldo ao fim do dia. Acrescentar vetores de day trade e de compra na data-ex.

### H-3 — A corretora pode ficar negativa, e mudar de carteira não é validado

- **Unidade A (venda, AD-14):** a combinação tem 100 ações (compradas na corretora A), e o usuário lança a venda na corretora B (caso típico de transferência de custódia, que o produto não registra). A venda passa com `INCONSISTENTE`. Resultado: A = +100, B = −100.
- **Unidade B (provento/evento automático, AD-14):** gera uma linha "por carteira + CPF + corretora que tinha posição". Quem lê "posição ≠ 0" gera uma linha negativa em B. Quem lê "posição > 0" paga 100 ações que o usuário já vendeu. A renda recebida, o push e a cota ficam errados no segundo caso.
- **Unidade C (mudar de carteira, AD-9):** move a posição A para outra carteira sem pré-validação. A combinação de origem fica com −100 e a de destino com +100 que não existem. O PM e o ganho realizado das duas ficam errados.
- **Colisão:** o recheck 5 já tinha apontado parte disso (M5-5). Com o vínculo por posição na corretora, o efeito agora atravessa carteiras.
- **Fecha com (AD-14/AD-9):** a quantidade que dá direito a provento ou evento é o **líquido da combinação**, distribuído entre as corretoras com saldo positivo (nunca linha negativa, e a soma nunca passa do saldo da combinação). A alternativa é a pré-validação de venda por posição na corretora, emendando a FR-2.12. A mudança de carteira e a edição de CPF, corretora ou ativo passam pela mesma validação nas combinações de origem e destino.

### H-4 — No plano gratuito, a venda é aceita sem a compra que a sustenta

- **Unidade A (importação no plano gratuito, AD-9/AD-22):** numa posição presa a carteira somente leitura, a compra fica como "não importada" e a venda entra.
- **Unidade B (replay e modo fiscal, AD-14):** calcula a venda sobre o que há no livro.
- **Colisão:** a posição tem 100 a R$ 10. O extrato traz compra de 100 a R$ 30 e depois venda de 100 a R$ 32. A compra é descartada e a venda consome o lote antigo. O Kerno mostra posição zero (o real é 100) e ganho de R$ 2.200 (o gerencial correto é 1.200, com PM 20). O relatório de IR sai errado sem nenhum aviso. Se não houvesse lote antigo, a própria venda seria rejeitada. A regra segue a decisão do usuário e a FR-2.11, mas a spine não protege os números derivados.
- **Fecha com (AD-9/AD-14):** quando uma importação descarta uma compra de uma posição, gravar um `ledger_notices` persistente, por posição, de "histórico incompleto". Posição, ganho e IR dessas combinações são marcados como incompletos até a compra entrar. Decidir com o Alex se, nesse caso (arquivo com compra bloqueada), a venda posterior à compra descartada também fica de fora. Prever um caminho para reprocessar `import_session_rows` bloqueadas na reassinatura.

### H-5 — Editar ou excluir uma linha importada e reimportar duplica o lançamento

- **Unidade A (tela de lançamentos, AD-11):** a edição preserva `origin` e liga `user_edited`. A exclusão de uma compra ou venda importada, fora da janela de lápide, apaga a linha.
- **Unidade B (reimportação, AD-18):** a duplicata é contada "contra o livro", pela chave da FR-1.14, sobre os **valores correntes**.
- **Colisão:** o usuário corrige o preço de uma compra (UJ-3) e reenvia a planilha B3 acumulada. A linha original não casa com a editada e entra de novo: posição e custo dobrados, contra a NFR-4 e o princípio "o que ele edita, nenhuma rotina desfaz". O mesmo ocorre ao editar data, corretora ou CPF. A regra "lápides contam na multiplicidade" vale só para fatos de evento, então um provento importado excluído também volta.
- **Fecha com (AD-18/AD-11):** gravar em toda linha `IMPORTADO` uma assinatura de origem **imutável** (os campos da FR-1.14 como vieram do arquivo), como já se faz com `origin_event_key`. A deduplicação conta pela assinatura de origem **ou** pelos valores correntes. Lápide vale para qualquer `IMPORTADO` excluído, de qualquer tipo, sem apagar a linha.

## Médios

- **M-1 — Pendência sem carteira.** A AD-9 manda gravar pendência "para as duas carteiras", mas `ledger_pending` (AD-13) não tem `wallet_id`. A história do `api` pode esperar uma coluna que o motor não lê. Se o motor tirar as carteiras afetadas só das linhas novas, a carteira de origem mantém cota e resumo antigos, e o patrimônio é contado duas vezes. Fechar na AD-10: carteiras afetadas = carteiras dos intervalos **antigos** a partir de D ∪ carteiras dos novos.
- **M-2 — Janela entre as duas etapas da fusão de corretoras ou união de ativos.** O resolver já devolve a sobrevivente, mas as linhas do usuário ainda estão na absorvida. Uma reimportação nesse intervalo não casa na deduplicação (a chave inclui corretora e ativo) e duplica. Uma venda pode ser reprovada, e um vínculo novo pode nascer noutra carteira. O job também não tem estado durável nem dono de retomada. Fechar: tabela de fusão com progresso por usuário, e leitura pelo par {absorvida, sobrevivente} até o job do usuário concluir (ou executar o job do usuário antes da primeira escrita dele).
- **M-3 — `profileId` nulo.** Upload B3, nota SINACOR e conexões Open Finance aceitam perfil nulo hoje, e o livro exige `profile_id` NOT NULL. A spine não diz que nulo = titular. Uma história pode mapear para o titular e outra rejeitar a linha. Fechar na AD-9, incluindo conexões Open Finance já existentes e a recusa, no endpoint, de upload sem titular (o consumidor não pode responder 422).
- **M-4 — Carteira padrão sem dono.** Não está definido quem a cria, quando, nem como é identificada (flag e unicidade). A FR-2.7 diz que todo usuário começa com ela, e a AD-9 diz que, sem titular, a criação de carteira responde 422. A história de provisionamento e a de titular vão divergir, e B3/Open Finance dependem de "carteira padrão". Fechar: criada com `user_ledger_state` (changelog e `OAuth2UserProvisioningConverter`), isenta do 422 do titular, `is_default` com índice único.
- **M-5 — Regras do plano gratuito incompletas.** (a) Desfazer importação reinsere linhas: a AD-9 chama isso de "linha nova" que segue o vínculo, e a mesma AD diz que nenhuma linha nova (exceto venda) entra em carteira somente leitura. (b) A FR-2.11 limita a carteira padrão ao CPF do titular, mas a spine só bloqueia por carteira somente leitura: uma posição de cônjuge na carteira padrão fica sem regra. (c) Vínculo vazio permite mover automáticos de carteira somente leitura para a padrão, o que a FR-2.11 proíbe. Fechar: uma função única "pode gravar" (carteira, CPF, tipo, causa) na AD-22.
- **M-6 — Linhas Open Finance bloqueadas somem.** O sync avança `lastSyncAt` e não busca o período de novo. Depois da reassinatura, a compra bloqueada não volta, ao contrário de um arquivo, que pode ser reenviado. Fechar: reprocessar as `import_session_rows` bloqueadas, ou não avançar o cursor.
- **M-7 — Fração lançada como venda comum no histórico.** O motor retira a fração na aplicação do evento. Um "Resgate" da mesma fração vindo do Kinvo, importado como venda comum, baixa ações inteiras (por exemplo, 10,5 → 10 pelo evento → 9,5 pelo resgate). Fechar na AD-14/AD-18: venda com quantidade fracionária de ativo que tem `pending_fractions` na posição é tratada como `LEILAO_FRACAO`, com vetor de teste do extrato real.
- **M-8 — Amortização e restituição sem regra de custo.** A FR-4.11 reduz o custo, mas não há regra para valor maior que o custo, para pagamento depois de zerada a posição (venda entre a data-com e o pagamento) nem para a distribuição entre corretoras ao mesmo PM. Duas histórias dão custo negativo ou piso zero com ganho. Fechar na AD-14: piso zero, excedente como ganho realizado, com aviso. Esse ponto já constava na validação anterior (DI-9) e segue aberto.

## Baixos

- **B-1:** a carteira de uma sessão B3 ou de uma prévia Kinvo pode ser excluída antes da gravação (uma carteira vazia pode ser excluída). Definir o fallback para a carteira padrão.
- **B-2:** `LEILAO_FRACAO` é "venda da fração" (FR-5.5) e também lançamento de evento manual. No plano gratuito, uma história o libera (venda) e outra o bloqueia. Declarar que ele conta como venda.

## Conferido e sem furo novo

- Chaves `event_key`/`payment_key` sem carteira: mudar de carteira não duplica automáticos.
- Fato de evento por carteira + CPF + corretora com um fato vivo por grupo: gerencial e fiscal usam a mesma seleção.
- Concorrência entre vínculo, replay e edição: a AD-25 com `ledger_version` cobre.
- Pendências `COTACAO` coalescidas (`id` + `from_date` + `seq`): fechado.
