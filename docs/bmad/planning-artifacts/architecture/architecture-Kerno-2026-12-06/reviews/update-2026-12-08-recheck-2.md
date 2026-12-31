# Segundo recheck — correções NR-1..NR-7 e NR-13 (2026-12-08)

Alvo: `ARCHITECTURE-SPINE.md` com as decisões NR-1..NR-7 e NR-13 registradas no fim do `.memlog.md`. Escopo: verificar o fechamento desses achados e caçar regressões só nos trechos tocados. Achados médio/baixo já listados no recheck anterior (NR-8..NR-19) não são repetidos, a menos que tenham piorado.

## 1. Status

| Achado | Status | Evidência |
| --- | --- | --- |
| NR-1 Fato multiplicativo duplicado | **PARTIAL** | AD-14: "o replayer aplica no máximo um fato por (CPF, corretora, `asset_id`, anúncio raiz) ou, sem anúncio, pela chave de dedup da AD-18". Como o casamento é um a um, a chave tem dois espaços. Um fato casado (chave = anúncio raiz) e um duplicado sem par (chave = dedup) não se enxergam, e o próprio exemplo citado ("manual depois de um importado igual") continua aplicando a proporção duas vezes (ver N2-0). |
| NR-2 Nada dispara o evento na data-ex | CLOSED | AD-17: "uma por **vencimentos do dia** (proventos com data de pagamento = D e eventos com data-ex = D) … uma linha para cada dia útil B3 desde o último dia já gravado (cursor na própria tabela)". O alcance desse fan-out continua sem regra (N2-4). |
| NR-3 Fan-out não idempotente para a versão | CLOSED | AD-17: "avança o cursor `fanout_last_user_id` da linha … Uma reexecução continua do cursor"; "Depois de 3 tentativas, a linha passa a `FALHOU`"; "o `api` escreve tentativas e estado; o `valuation-service` escreve o cursor e `fanned_out_at`". O cursor ainda pode andar para trás (N2-3). |
| NR-4 Dry-run reprova venda pós-desdobramento | CLOSED | AD-14: "Só para quantidade, simula em memória os fatos de evento que o motor geraria a partir de `dividend_announcements` (data-ex ≤ hoje) … com a mesma supressão". Falta fixar que a simulação usa o mesmo gerador do motor (N2-5). |
| NR-5 Data de pagamento na identidade | CLOSED | AD-17: "A data de pagamento só desempata quando há mais de um candidato (parcelas); data nula ou divergente liga ao mesmo anúncio"; "(data-com, depois data de pagamento, depois taxa ou proporção …)"; "O changelog derruba `uq_dividend_announcements_ticker_com_type_rate`" (existe em `32-create-dividend-announcements-and-relevant-facts.yaml:78`). A regra engole parcelas que só a fonte secundária conhece (N2-6). |
| NR-6 Troca de ticker sem dono | CLOSED | AD-9: "Fonte externa nunca cria ativo de renda variável; um escritor de usuário com ticker desconhecido cria o ativo `verified = false` … A troca de ticker é registrada pelo admin"; AD-17: "Uma consulta vazia de um ativo cuja cotação também falhou é sync não saudável". A união de ativos herda um procedimento que não cobre as tabelas globais (N2-7). |
| NR-7 Frações e `LEILAO_FRACAO` sem chave | CLOSED | AD-14: `pending_fractions` com "a **linha do fato** de evento" e "`LEILAO_FRACAO`, por CPF + corretora, sem carteira) referencia a linha do fato (id estável …) … gravando o rateio em `event_applications` pela linha do leilão"; AD-9: "`wallet_id` (nulo só no fato de evento corporativo e no `LEILAO_FRACAO` …)". O id "estável" não sobrevive aos caminhos que apagam fatos (N2-1). |
| NR-13 Causa coalescida | **PARTIAL** | AD-13: "`cause` … **daquela pendência** (usuário + ativo), levado por ativo"; AD-20: "causa `AGENDA` naquele ativo". A causa ainda é por ativo, não por anúncio. Um fato do ativo P criado por lançamento retroativo, com data-ex na janela, é notificado se um vencimento do dia de outro anúncio de P coalescer na mesma pendência. A sugestão anterior de levar o anúncio raiz na `AGENDA` não foi aplicada. Continua médio. |

Totais: 6 CLOSED, 2 PARTIAL, 0 OPEN.

## 2. Novos achados

### N2-0 — ALTO — (resíduo do NR-1) A invariante usa dois espaços de chave, e o duplicado sem par escapa

- **Unidade A (AD-14, casamento):** "O casamento de fato × anúncio é um a um."
- **Unidade B (AD-14, invariante):** a chave do fato aplicado é o anúncio raiz quando há par e a chave de dedup da AD-18 (CPF, corretora, ativo, tipo, proporção, `com_date`) quando não há.
- **Incompatibilidade:**
  - Um `IMPORTADO` do Kinvo casa com o anúncio R. Depois, o usuário declara o mesmo desdobramento como `MANUAL` (FR-5.6). O casamento um a um deixa o manual sem par.
  - O manual cai no espaço da chave de dedup, e o importado está no espaço de R. Os dois são aplicados, e a quantidade fica 4× num 1:2.
  - O mesmo vale para dois fatos sem par com `com_date` diferente (a manual declarada e a Kinvo nula ou do extrato, NR-10). A regra de bloqueio por janela de 30 dias só bloqueia `AUTOMATICO`.
- **Correção mínima (AD-14):** agrupar a invariante pelo **evento**, não pela chave. Um fato sem par que cai na janela de casamento (ou de bloqueio) de um anúncio R já casado com outro fato do mesmo CPF + corretora entra no grupo de R. Fora disso, vale a chave de dedup, com `com_date` nula tratada como coringa dentro da janela de 30 dias. O teste de propriedade da AD-15 ganha o caso "importado casado + manual igual".

### N2-1 — ALTO — `LEILAO_FRACAO` aponta para uma linha de fato que o motor apaga ou deixa de aplicar

- **Unidade A (AD-14, NR-7):** o `LEILAO_FRACAO` é uma linha do `api` que referencia "a linha do fato (id estável …)".
- **Unidade B:** o motor apaga ou substitui fatos legitimamente:
  - a fusão (AD-9) "apaga os `AUTOMATICO` não travados da corretora absorvida";
  - o par importado × anúncio "suprime todas as `event_key` daquele anúncio raiz", e o automático já materializado sai;
  - o cancelamento do anúncio (AD-17) apaga o automático;
  - a invariante de um fato aplicado (AD-14) torna um fato "excedente", que não se aplica e não gera `pending_fractions`.
- **Incompatibilidade:** um leilão lançado contra um fato que depois é apagado ou excedido tem dois destinos, ambos ruins:
  - **Com FK:** o delete do motor falha, e a escrita condicional aborta o replay para sempre (`FAILED`). Com `ON DELETE CASCADE`, o motor apaga uma linha do `api`, o que fere a AD-11.
  - **Sem FK:** o leilão vira venda contra custo inexistente, e caixa, `realized_gains` e custo divergem entre carteiras. Em fusões e na primeira importação Kinvo após lançamentos manuais, esse caso é rotineiro.
- **Correção mínima (AD-14):**
  - O leilão referencia o **grupo do evento** (CPF, corretora, `asset_id` e anúncio raiz, ou a chave de dedup), e não o id da linha. O replayer o liga ao fato aplicado do grupo.
  - Sem fato aplicado no grupo, o leilão fica sem efeito e gera um aviso em `ledger_notices`.
  - Sem FK do leilão para o fato.
  - A fusão de corretoras reescreve a referência como faz com `origin_event_key`.

### N2-2 — MÉDIO — Precedência da invariante com lápide é ambígua

- **Unidade A (AD-14):** "precedência travado > `MANUAL`/`IMPORTADO` > `AUTOMATICO`".
- **Unidade B (AD-11):** a lápide é linha travada (`user_edited = true`) e fica "oculta em toda leitura e na projeção".
- **Incompatibilidade:** o usuário exclui o desdobramento automático (vira lápide) e depois importa o Kinvo com o mesmo evento.
  - Uma implementação conta a lápide como o fato do grupo, por ser travada, e o evento se perde.
  - Outra filtra as lápides antes, e o importado se aplica.
  - A quantidade diverge. O desempate entre `MANUAL` e `IMPORTADO` também não está escrito, e a data efetiva dos dois pode ser diferente (`com_date` declarada × data do extrato).
- **Correção:** dizer explicitamente se a lápide ocupa o grupo, ou seja, se a exclusão do usuário vale contra a importação posterior. Fixar o desempate (por exemplo, a linha mais antiga por `id`) e cobrir os dois casos no teste de propriedade.

### N2-3 — MÉDIO — O cursor do fan-out não é monotônico, e a cópia concorrente o faz voltar

- **Unidade A (AD-17):** o fan-out "avança o cursor `fanout_last_user_id`" e o varredor republica a linha "sem progresso há mais de X minutos".
- **Unidade B (Kafka):** o fan-out de um ativo popular, com milhares de transações, passa do `max.poll.interval.ms`. O rebalanceamento entrega a mesma mensagem a outro consumidor enquanto o primeiro ainda roda. O mesmo acontece com a republicação do varredor quando a coluna de progresso está defasada.
- **Incompatibilidade:** com escrita cega do cursor, a cópia B, que partiu do cursor antigo, grava 101 depois de A gravar 500. Os usuários de 101 a 500 voltam a ter `ledger_version` incrementada e seus replays invalidados, que é a tempestade que o NR-3 queria eliminar. A coluna de "último progresso", usada pelo varredor, também não tem dono declarado.
- **Correção (AD-17):** dentro da transação do usuário u, `UPDATE … SET fanout_last_user_id = u, progressed_at = now() WHERE id = ? AND fanout_last_user_id < u`. Se 0 linhas forem afetadas, a transação aborta sem gravar pendência. `progressed_at` é do `valuation-service`.

### N2-4 — MÉDIO — Alcance do fan-out de "anunciado" e "vencimentos do dia" sem regra

- **Unidade A (AD-17):** só o fan-out de corrigido/cancelado tem alcance definido: linha automática, intervalo aberto na data-com e `ledger_pending` do ativo.
- **Unidade B (AD-14):** o provento automático é de quem tinha posição no fim da data-com e materializa no pagamento; o evento materializa na data-ex.
- **Incompatibilidade:** uma implementação do fan-out de vencimentos que mire quem tem posição **hoje** (intervalo aberto atual, a leitura mais natural) não alcança quem vendeu entre a data-com e o pagamento. O provento desse usuário só materializa no próximo replay casual daquele ativo, e sem push. Uma linha de vencimentos cobre vários ativos (chave = a data), e por ativo vale a data-com do anúncio, não a do dia.
- **Correção:** declarar que os fan-outs de anunciado e de vencimentos usam o mesmo alcance do corrigido, com intervalo na **data-com de cada anúncio** vencido, e `D` = data-com.

### N2-5 — MÉDIO — A simulação do dry-run não está presa ao gerador do motor

- **Unidade A (AD-14):** o `CombinationReplayer` (em `common`) é a única implementação das **regras de aplicação**, mas a geração de `AUTOMATICO` a partir de anúncios é descrita como trabalho do motor.
- **Unidade B (contrato do dry-run):** "simula … os fatos de evento que o motor geraria … (data-ex ≤ hoje) … com a mesma supressão (lápide, travado, fato casado ou importado na janela)".
- **Incompatibilidade:** a lista explícita omite o corte da migração ("Eventos automáticos nascem com data-com ≥ corte − 5 dias úteis B3") e a posição por CPF + corretora no fim da data-com já com os eventos anteriores aplicados.
  - Um dry-run que siga a lista simula um desdobramento anterior ao corte, coberto pelo histórico Kinvo sem fato daquela corretora, e aprova uma venda.
  - O motor não gera esse fato e marca `INCONSISTENTE`. O inverso também ocorre.
  - O modo fiscal herda a mesma divergência, e o teste de propriedade só a pega se as duas pontas usarem o mesmo gerador.
- **Correção:** declarar a geração de fatos de evento (com corte, janela, supressão e invariante) como função pura em `common`, chamada pelo motor e pelo dry-run. A lista vira só exemplo.

### N2-6 — MÉDIO — Parcela conhecida só pela fonte secundária é absorvida pela regra entre fontes

- **Unidade A (AD-17, identidade):** "Parcelas com a mesma data-com e taxa e datas de pagamento diferentes são anúncios distintos."
- **Unidade B (AD-17, entre fontes):** "data nula ou divergente liga ao mesmo anúncio … nunca nasce um segundo anúncio".
- **Incompatibilidade:** a CVM traz uma parcela (15/03), e a Brapi traz duas (15/03 e 15/06, mesma taxa). A segunda parcela da Brapi tem um único candidato, já casado com a primeira, e por isso "liga ao mesmo anúncio". A parcela de junho nunca vira anúncio, e o provento falta na renda e no push. Só fica um alerta de divergência, enquanto outra implementação, que case um a um, criaria o anúncio. O caso é provável enquanto o crawler CVM não tiver prova de funcionar.
- **Correção:** o casamento entre fontes é um a um por sync. Um registro da fonte secundária sem candidato livre e com data de pagamento distinta das existentes vira anúncio novo (com alerta). Só data nula ou igual a um candidato liga ao existente.

### N2-7 — MÉDIO — União de ativos "pelo procedimento da fusão de corretoras" não cobre as tabelas globais por `asset_id`

- **Unidade A (AD-9):** "unir dois ativos segue o mesmo procedimento em duas etapas da fusão de corretoras". Esse procedimento só reaponta aliases e reescreve linhas do livro por usuário.
- **Unidade B (AD-17, AD-19, AD-14):** enquanto o alias não existe, o ativo novo (`verified = false`, criado pela importação de VIIA3) entra no universo e ganha seus próprios `dividend_announcements`, `announcement_source_presence` e `market_price_daily`. Fatos e proventos travados ficam presos ao anúncio raiz do ativo antigo.
- **Incompatibilidade:** depois da união, o mesmo provento ou evento existe sob dois anúncios raiz.
  - Um automático regerado a partir do anúncio do ativo sobrevivente não é suprimido por uma linha travada do anúncio antigo (`origin_event_key` diferente).
  - A invariante de um fato aplicado (por anúncio raiz) também não deduplica, e o resultado é provento em dobro ou proporção aplicada duas vezes.
  - Reescrever `market_price_daily` para o `asset_id` sobrevivente colide em (`asset_id`, data).
  - Também falta reescrever `origin_payment_key`, que contém o ativo.
- **Correção:** a etapa global da união funde os anúncios (o do ativo absorvido vira `SUBSTITUIDO` do equivalente e herda o mesmo anúncio raiz, ou o contrário), mescla a presença e descarta os preços duplicados por data, mantendo a fonte prioritária. Só então roda a etapa por usuário, que reescreve `asset_id` e `origin_payment_key`.

## 3. Verificações sem achado

- **Ordem de travas do fan-out:** cada transação trava um usuário e depois a linha do outbox. O varredor toca só a linha do outbox, e o expurgo não toca o outbox. Não há ciclo.
- **Usuário que entra no alcance depois que o cursor passou:** a própria escrita dele grava a pendência do ativo e o replay lê a agenda já commitada. O replay em curso tem a pendência viva, logo está no alcance. O sistema se corrige sozinho.
- **Unicidade nova × INSERT da segunda fonte:** com o casamento ignorando a data de pagamento, o registro da segunda fonte liga ao existente e não insere. Não há colisão nem duplicata, salvo o caso de parcelas do N2-6.
- **Criação de ativo antes da AD-25:** a AD-25 diz "Corretoras e ativos novos são resolvidos ou criados antes dela (AD-9)", em linha com a AD-9.
- **Teste de propriedade fiscal:** fiscal e gerencial usam o mesmo contrato de dry-run, então a igualdade vale com as mesmas entradas. A divergência possível é a do N2-5, entre a simulação e o motor.
- **Plano × `LEILAO_FRACAO` sem carteira:** é a mesma lacuna do NR-12 (médio), estendida ao leilão. Não piorou de grau.
