# Recheck do Update 2026-12-08 — spine Kerno: Gestão Operacional de Carteiras

- **Alvo:** `ARCHITECTURE-SPINE.md` (status `final`, `updated: 2026-12-08`), conferida contra `reviews/validation-report-2026-12-08.md` (K-1, A-1..A-19), os quatro `validate-2026-12-08-*.md`, a PRD (`prd-Kerno-2026-12-05/prd.md`, `updated: 2026-12-07`), a spine pai e o código (`UserDataPurgeAdapter`, `UnlinkFamilyProfileUseCase`, `PurgedSubjectJdbcAdapter`, changelogs 32 e 46, `.github/workflows/*`).
- **Data:** 2026-12-08 · **Modo:** revisão independente. A spine não foi alterada.
- **Método:** status de cada achado com evidência citada; depois, caça a regressões pelo método de duas unidades conformes: a Unidade A obedece a uma AD, a Unidade B obedece a outra, e mesmo assim divergem.

## Veredito

O Update fecha o crítico K-1 e quase todos os altos. O modelo **fato por CPF + corretora + `event_applications`** está bem amarrado entre AD-9, AD-10, AD-11, AD-14 e AD-15. O outbox fecha o "banco é verdade" para `market-events`, e o expurgo de CPF virou procedimento único.

O Update, porém, abriu frentes novas, quase todas nas bordas do modelo de fato:

- o fato é **multiplicativo** (proporção), e não mais aditivo (delta). Duplicar um fato agora multiplica a posição;
- o dry-run "nunca gera" eventos;
- a chave do anúncio passou a incluir a data de pagamento;
- o fan-out é reexecutável sem proteger a versão;
- o fallback do spike CVM deixa as frações sem chave.

Também há uma lacuna que vem de antes, mas que a enumeração explícita do outbox fixou: **nada dispara a materialização do evento na data-ex**.

**Recomendação:** um Update curto, só de redação (sem máquina nova além de um cursor), antes de fatiar épicos.

## Parte 1 — Status dos achados da validação 2026-12-08

**Totais:** 17 CLOSED · 3 PARTIAL · 0 OPEN.

| ID | Status | Evidência (spine atual) |
| --- | --- | --- |
| K-1 Dono duplo da linha de evento | CLOSED | AD-14: "**Fato:** todo evento, de qualquer origem, é **uma linha por CPF + corretora** (`wallet_id` nulo) … sem delta e sem carteira" e "Delta persistido em linha do livro é proibido". Regressões nas bordas: NR-1, NR-7, NR-10. |
| A-1 Expurgo de CPF fora de AD-21/25 | CLOSED | AD-21: "`purgeProfileData` é **o** procedimento, chamado por todo gatilho: desvincular perfil (`UnlinkFamilyProfileUseCase`), backfill de inativos … trava `user_ledger_state` **antes** de `family_profiles`. O tombstone é por `profile_id`." |
| A-2 Tabelas sem `profile_id` sobrevivem ao expurgo | CLOSED | AD-21: "`push_dispatch_items` … e `ledger_notices` quando o assunto é de um CPF) e entram no `purgeProfileData`, que as **apaga** (nunca anula referências)"; AD-20: "o expurgo de CPF apaga os itens do perfil". |
| A-3 `AccountDeletionIT` não prova a lista | CLOSED | AD-21: "`PurgeCoverageIT` em MySQL com Testcontainers roda o `db.changelog-master.yaml` e varre o `information_schema` por `user_id`, `owner_user_id`, … `profile_id`". O CI ainda não roda IT (NR-14). |
| A-4 `UNIQUE(cpf_digits)` global | CLOSED | AD-9: "derrubar `uq_family_profiles_master_cpf` e `idx_family_profiles_master_user` → criar a unicidade (`owner_user_id`, `cpf_digits`) … só então remover a coluna". |
| A-5 `COTACAO` apagada sem processar | CLOSED | AD-13: "apaga **exatamente as linhas que leu**, por `id` com o `from_date` e o `seq` lidos"; AD-10: "coalescer só baixa o `from_date` e incrementa o `seq`". |
| A-6 Ativos sem cotação sem regra | CLOSED | AD-10: "**Valorização por ativo e dia** (única regra …)" com os três casos e "a cota (TWR) exclui a parcela e os fluxos de RF". Sobra uma ambiguidade sobre renda de RF (NR-11). |
| A-7 Ticker × `asset_id` | **PARTIAL** | AD-9: "Todo escritor **e toda fonte externa** … resolve ticker → `asset_id` só por `AssetResolverPort` … **na borda**". Falta dizer quem registra o alias da troca de ticker e o que o resolver faz com um ticker desconhecido vindo de uma fonte. Sem isso, a troca ainda cria um segundo ativo (NR-6). |
| A-8 Chave do anúncio funde parcelas e duplica fontes | **PARTIAL** | AD-17: "(`asset_id`, data-com, tipo, **data de pagamento**, taxa normalizada)" fecha as parcelas e a escala. Mas a data de pagamento na chave reabre a duplicata entre fontes quando a Brapi e a CVM divergem ou uma vem nula, e a regra de correção não pesa a data de pagamento (NR-5). |
| A-9 Dedup B3 descarta execuções idênticas | CLOSED | AD-18: "a linha de ordinal k é duplicata só se o livro, fora da sessão, já tem ≥ k linhas com a mesma chave … vale para Kinvo, B3, Open Finance e edição em lote". |
| A-10 FR-4.7 + reimportação contam renda em dobro | CLOSED | AD-14: "um anúncio é **elegível enquanto não tiver par** em `ledger_matches`, mesmo que já tenha `AUTOMATICO` materializado" e "nunca ficam os dois". |
| A-11 TWR salta no evento | CLOSED | AD-14: "quantidade e custo mudam em `position_intervals` na **data-ex** … A `com_date` define só quem tinha posição." Casos de borda das datas em NR-10. |
| A-12 Dry-run sem contrato | CLOSED | AD-14: "**Contrato do dry-run no `api`** … lê o livro, os `AUTOMATICO` já materializados, os fatos de evento e `ledger_matches`, e nunca gera nem pareia". Esse contrato gera a regressão NR-4. |
| A-13 `market-events` sem pendência durável; DLQs sem dono | **PARTIAL** | AD-17: "grava em `market_event_outbox`, **na mesma transação** …"; AD-12 dá dono às três DLQs. Mas os "pagamentos do dia" continuam sem cursor (uma rodada perdida às 05h não é reprocessada), e não há linha de outbox para o evento na data-ex (NR-2). A reexecução do fan-out também não é segura para a versão (NR-3). |
| A-14 Enxurrada de push histórico | CLOSED | AD-20: "Só sai push quando o `PosicoesRecalculadas` traz a causa `AGENDA` … **e** a data-ex do anúncio está em [hoje − N dias úteis B3, hoje]". A atribuição da causa ainda vaza (NR-13). |
| A-15 IA e alertas com escopos opostos | CLOSED | AD-9: o `AiPortfolioSnapshotAssembler` passa a "ler a projeção do **usuário inteiro**, com a carteira como dimensão"; rebalanceamento por carteira; metas, dividendo e zona Graham somando as carteiras. |
| A-16 Push nativo sem ambiente móvel | CLOSED | AD-20: "**Pré-requisito do F8:** a primeira história do épico é o upgrade do Firebase … Swift Package Manager … Xcode ≥ 26.2"; AD-24: "build e a distribuição Android/iOS são manuais, feitos pelo Alex". Premissa não marcada na spine (NR-19). |
| A-17 Release única × deploy na `main` | CLOSED | AD-24: "as histórias do épico … são mergeadas em `release/ledger`, com o CI completo, e **nenhuma entra sozinha na `main`**". Sem "CI completo" nessa branch nem regra de hotfix (NR-14). |
| A-18 WhatsApp v21 | CLOSED | AD-24: "migrado para a Graph API v26.0 e enviando por **template de utilidade aprovado** … concluída antes de 21/01/2027". |
| A-19 Spike CVM sem critério | CLOSED | AD-17: candidatas nomeadas, "Critério de saída, antes do início do épico F5" e o fallback "eventos automáticos ficam fora deste ciclo". O fallback tem buracos (NR-7, NR-8). |

## Parte 2 — Achados novos (regressão)

| Severidade | Quantidade | IDs |
| --- | --- | --- |
| Crítico | 1 | NR-2 |
| Alto | 6 | NR-1, NR-3, NR-4, NR-5, NR-6, NR-7 |
| Médio | 8 | NR-8 a NR-15 |
| Baixo | 4 | NR-16 a NR-19 |

### NR-1 — ALTO — Fato multiplicativo duplicado: a fusão de corretoras (e outros caminhos) aplica a proporção duas vezes

- **Unidade A (fusão, AD-9):** reescreve `broker_id` e `origin_event_key` "das linhas restantes (inclusive travadas e lápides)" da corretora absorvida X para a sobrevivente Y.
- **Unidade B (replayer, AD-14):** aplica cada fato de evento sobre o total do CPF + corretora, pela proporção.
- **Incompatibilidade:** um usuário com o ativo nas duas corretoras tem dois fatos do mesmo evento: dois `IMPORTADO` do Kinvo, ou dois travados. Depois da fusão, os dois viram fatos de CPF + Y. O replay aplica um desdobramento 1:2 duas vezes sobre o total fundido, e a quantidade fica 4×. O índice único só vale para `AUTOMATICO` não travado, e a dedup da AD-18 só roda na importação.

  Antes do Update o problema não existia: linhas com delta se somavam corretamente. O fato com proporção não se soma. O mesmo vale para:
  - um evento `MANUAL` declarado depois de um `IMPORTADO` igual (o caminho manual não passa pela dedup);
  - dois fatos sem anúncio que casam com o mesmo anúncio raiz (a AD-14 não limita o casamento de evento a um par por anúncio).
- **Correção mínima (AD-14 e AD-9):**
  - Invariante do replayer: no máximo **um fato aplicado** por (CPF, corretora, `asset_id`, anúncio raiz). Sem anúncio, vale a chave de dedup da AD-18.
  - Fatos excedentes não se aplicam e geram aviso de duplicata, com precedência travado > `MANUAL`/`IMPORTADO` > `AUTOMATICO`.
  - O casamento de evento importado × anúncio é um a um.
  - A fusão cita a invariante.

  Observação: nos proventos, a fusão já perdia a parcela de Y quando um provento travado de X suprimia o automático de Y. O problema vem de antes, mas vale corrigir junto: a supressão por `origin_event_key` igual não deve valer quando os dois lados vieram de corretoras diferentes antes da fusão.

### NR-2 — CRÍTICO — Nada dispara a materialização do evento na data-ex

- **Unidade A (AD-17):** o outbox recebe "uma linha por anúncio alterado (anunciado, corrigido, cancelado) e uma por **pagamentos do dia**". A AD-12 repete a lista.
- **Unidade B (AD-14):** "O evento corporativo automático materializa na data-ex … ≤ hoje"; a AD-20 só notifica com a data-ex em [hoje − N du, hoje].
- **Incompatibilidade:** o anúncio chega dias ou semanas antes da data-com. O fan-out do "anunciado" dispara um replay em que a data-ex ainda está no futuro, então nada materializa. Na data-ex não há linha de outbox: "pagamentos do dia" são proventos, e o fechamento do dia gera só `COTACAO`, que não replaya ativos.

  O evento só se aplica quando outro replay daquele ativo acontecer, por acaso, e aí com causa diferente de `AGENDA` ou fora da janela, então o push da FR-8.4 nunca sai. Posição, PM e TWR ficam errados em silêncio (F5, FR-5.1, NFR-5).

  A lacuna vem de antes do Update, mas a enumeração explícita do outbox a fixou como contrato.
- **Correção mínima (AD-17, AD-12):**
  - Trocar "pagamentos do dia" por "**vencimentos do dia**": proventos com data de pagamento = D e eventos com data-ex = D.
  - Gerar uma linha por dia útil B3 desde o último dia já gravado (cursor na própria tabela), para que uma rodada perdida às 05h seja recuperada. Isso fecha também o PARTIAL de A-13.

### NR-3 — ALTO — A reexecução do fan-out não é idempotente para a versão: replays em cascata e laço do outbox

- **Unidade A (fan-out, AD-17):** "grava as pendências em transações por usuário … marca … `fanned_out_at` só depois de concluir todos os usuários; um fan-out interrompido é refeito por inteiro sem efeito duplicado".
- **Unidade B (AD-13):** toda escrita de fan-out em `ATIVO` "incrementa `ledger_version`" e publica comando; o motor descarta o cálculo se a versão mudou.
- **Incompatibilidade:**
  - Refazer "por inteiro" incrementa de novo a versão de **todos** os usuários já atendidos (milhares, num ativo popular) e republica os comandos. Cada replay em curso desses usuários é invalidado e recomeça.
  - Se um único usuário falha sempre (deadlock repetido, mensagem na `market-events-dlq`), a linha nunca recebe `fanned_out_at`. O varredor a republica a cada ciclo: "alerta via `TeamAlertPort` depois de 3 tentativas", mas não há estado terminal.
  - O varredor pode republicar enquanto um fan-out longo ainda roda, e os dois correm em paralelo.
  - Resultado: tempestade de replays e possível inanição (o replay de um usuário grande nunca passa no CAS), contra a NFR-1. "Sem efeito duplicado" vale para as linhas, não para a versão.
- **Correção mínima (AD-17, AD-13):**
  - Na mesma transação por usuário, o fan-out grava em `market_event_outbox` um cursor `fanout_last_user_id` e percorre os usuários em ordem crescente. A reexecução continua do cursor.
  - O varredor só republica linhas sem progresso há mais de X minutos.
  - Depois de 3 tentativas, a linha passa a `FALHOU` (alerta único) e sai do varredor até a ação do time.
  - Declarar os donos por coluna do outbox: o `api` escreve tentativas e estado; o `valuation-service` escreve o cursor e `fanned_out_at`.

  A ordem de travas continua segura: uma conta por transação, e `user_ledger_state` antes da linha do outbox.

### NR-4 — ALTO — O dry-run "nunca gera" eventos e rejeita vendas legítimas na importação B3, no Open Finance e no lote

- **Unidade A (AD-14, contrato do dry-run):** lê só os fatos já materializados, "nunca gera nem pareia automáticos"; "Venda reprovada nunca é aceita".
- **Unidade B (FR-2.12, AD-18):** na importação, a venda acima da posição vai para o relatório de linhas não importadas.
- **Incompatibilidade:** a planilha B3 (que não traz eventos), o Open Finance ou um lote manual trazem a compra de 100 em 2019 e a venda de 200 em 2021, depois de um desdobramento 1:2. No momento da pré-validação, o fato `AUTOMATICO` do desdobramento ainda não existe: o motor só o gera depois que a compra está no livro. A venda é reprovada para sempre e vai para o relatório.

  Na B3, linha a linha, `projected_version < ledger_version` quase sempre, mas na importação o `recalculating = true` não dá nova tentativa. Antes do Update o contrato era ambíguo. Agora está fixado no sentido que quebra o caminho brownfield principal (AD-BROWNFIELD-2).
- **Correção mínima (AD-14):**
  - Para quantidade, o dry-run aplica também os fatos de evento que o motor **geraria** a partir de `dividend_announcements` para as combinações sem fato daquele anúncio raiz, com a mesma supressão (fato importado na janela, lápide ou travado).
  - Provento não muda quantidade e continua sem geração.
  - Alternativa: na importação, uma venda reprovada só por evento da agenda ainda não materializado é aceita e vira `INCONSISTENTE` se o motor confirmar.

### NR-5 — ALTO — Data de pagamento na identidade do anúncio: duplicata entre fontes e correção que troca parcelas

- **Unidade A (AD-17, identidade):** (`asset_id`, data-com, tipo, **data de pagamento**, taxa). "Mesmo anúncio entre fontes: mesma chave com a taxa igual", e só a divergência de **taxa** é tratada.
- **Unidade B (fontes reais):** a Brapi e a CVM frequentemente trazem a data de pagamento "a definir" (nula) ou datas diferentes para o mesmo provento.
- **Incompatibilidade:**
  - **Duplicata entre fontes:** a CVM traz o pagamento em 15/03 e a Brapi traz nulo ou 14/03. As chaves diferem, viram dois anúncios e dois automáticos: renda e push em dobro. Era exatamente o que a A-8 queria evitar.
  - **Correção que troca parcelas:** a correção pareia "pela menor distância (data-com, depois taxa; desempate por `id`)" e ignora a data de pagamento. Quando a fonte remarca as duas parcelas (P1→P1', P2→P2'), as distâncias empatam, e o desempate pode ligar P1 a P2'. Um automático já pago migra para uma data futura e some da renda, porque só materializa com pagamento ≤ hoje.
  - O changelog 32 mantém `uq_dividend_announcements_ticker_com_type_rate (ticker, com_date, type, rate)`. A AD-17 não manda derrubá-lo, e duas parcelas legítimas colidem no INSERT: é o mesmo padrão do DI-1.
  - Para evento, a correção fala em "taxa", mas o evento tem proporção.
- **Correção mínima (AD-17):**
  - O casamento entre fontes usa (`asset_id`, data-com, tipo, taxa normalizada). Só quando há mais de um candidato (parcelas) desempata pela data de pagamento. Data nula ou divergente se liga ao mesmo anúncio, prevalece a data da fonte de maior prioridade, e a divergência vira alerta.
  - A distância da correção passa a ser (data-com, data de pagamento, taxa ou proporção).
  - O changelog derruba a unicidade antiga antes de criar a nova, em changesets com `preConditions`.

### NR-6 — ALTO — Troca de ticker sem dono: o resolver cria um segundo ativo, e os anúncios do antigo são cancelados

- **Unidade A (AD-9):** "Um alias desconhecido cria uma corretora `verified = false`" é o único modelo de "desconhecido" na spine. A AD-9 só diz que a troca "vira alias … com vigência", sem dizer quem a registra nem quando.
- **Unidade B (AD-17 e AD-19):** cada fonte resolve o ticker na borda. O universo consultado são os ativos do livro, pelo ticker vigente.
- **Incompatibilidade:**
  - Com VVAR3 → VIIA3, enquanto ninguém registra o alias, o ativo antigo continua consultado como VVAR3. A fonte devolve vazio, mas saudável, e depois de 2 syncs os anúncios futuros viram `CANCELADO`. A cotação falha e o ativo fica "sem cotação".
  - Se um usuário importa VIIA3, o resolver cria um ativo novo, seguindo o padrão das corretoras. O mesmo papel fica com dois `asset_id`, que só uma fusão de ativos (inexistente) uniria.
  - A Prevents da AD-9 ("troca de ticker duplicando proventos ou apagando histórico") não se cumpre.
- **Correção mínima (AD-9 e AD-17):**
  - Fonte externa nunca cria ativo de renda variável.
  - Escritor de usuário com ticker desconhecido cria `verified = false` e alerta via `TeamAlertPort`.
  - A troca de ticker é registrada pelo admin, e unir dois ativos segue o mesmo procedimento em duas etapas da fusão de corretoras.
  - Uma consulta vazia de um ativo cuja cotação também falhou conta como sync não saudável e nunca leva a "sumiu".

### NR-7 — ALTO — Frações e `LEILAO_FRACAO` sem chave nem linha válidas (agravado pelo fallback do spike)

- **Unidade A (AD-9):** "`wallet_id` (nulo **só** no fato de evento corporativo …)".
- **Unidade B (AD-14, fração):** `pending_fractions` é chaveada por "`profile_id` + corretora + ativo + **anúncio raiz**". O `LEILAO_FRACAO` "referencia o `root_announcement_id` … que o motor rateia entre as carteiras".
- **Incompatibilidade:**
  - O leilão é uma venda por CPF + corretora rateada pelo motor, logo sem carteira, o que fere a AD-9. Se tiver carteira, o rateio não faz sentido. O rateio da venda (caixa e `realized_gains` por carteira) não tem tabela: `event_applications` é chaveada pela linha do **fato**.
  - Um fato `MANUAL`/`IMPORTADO` sem par (FR-5.6, ou o fato importado que "bloqueia o automático") não tem anúncio raiz, então a fração dele não tem chave, e o leilão não tem o que referenciar.
  - No fallback da AD-17 ("eventos automáticos ficam fora deste ciclo"), **toda** fração cai nesse caso, e a FR-5.5 deixa de funcionar.
- **Correção mínima (AD-14, AD-9):**
  - `pending_fractions` e `LEILAO_FRACAO` referenciam a **linha do fato** (id estável: o upsert preserva o id do automático, e o manual ou importado é imutável no id).
  - A AD-9 passa a dizer "`wallet_id` nulo só no fato de evento e no `LEILAO_FRACAO`".
  - O rateio do leilão vai para `event_applications` (ou `realized_gains`) pela linha do leilão.

### NR-8 — MÉDIO — O fallback do spike CVM (AD-17) não fecha o resto do F5

- **Unidade A (AD-17 fallback):** eventos só importados ou manuais, "com aviso de 'evento não acompanhado pela agenda'".
- **Unidade B (AD-14 e AD-20):** "Um evento importado sem anúncio na janela bloqueia o automático … e gera um aviso"; o push de evento exige a causa `AGENDA`.
- **Incompatibilidade:** no fallback, todo fato gera dois avisos com semânticas diferentes. A FR-5.8 e a FR-8.4 (push de evento) nunca disparam. A PRD não foi emendada (a premissa está só na `.memlog`).
- **Correção:** a AD-17 declara que, no fallback, o aviso de casamento é suprimido em favor do "não acompanhado" e que o push de evento sai do ciclo. A PRD FR-5.1, FR-5.8 e FR-8.4 recebe emenda condicional.

### NR-9 — MÉDIO — A PRD ficou atrás do modelo de fato (FR-4.9, FR-4.8, glossário, FR-6)

- **Unidade A (PRD, `updated: 2026-12-07`):** FR-4.9 e o glossário dizem que a "chave de evento" é "anúncio + carteira + CPF + corretora" **para provento e evento**. A FR-4.8 trava por chave.
- **Unidade B (AD-14):** `event_key` do fato = raiz + CPF + corretora, sem carteira. "Trava e lápide congelam só o fato."
- **Incompatibilidade:**
  - Editar ou excluir o evento vendo uma carteira passa a alterar todas as carteiras daquele CPF + corretora.
  - A UX da tela de lançamentos (FR-6.5) e os critérios de aceite escritos pela PRD esperam escopo por carteira.
  - Há duas fontes de verdade para a mesma chave.
- **Correção:** emendar FR-4.9, FR-4.8, FR-5.6 e o glossário ("para evento: anúncio + CPF + corretora; o rateio é recalculado"). A UX diz onde o fato aparece e é editado.

### NR-10 — MÉDIO — Datas do fato: a edição ignorada, a elegibilidade sem regra e a dedup com `com_date` nula

- **Unidade A (AD-14 Data efetiva):** "Fato pareado em `ledger_matches` usa a data-ex do anúncio"; o par "só é desfeito quando uma das pontas deixa de existir".
- **Unidade B (AD-11):** a edição do usuário trava a linha e prevalece.
- **Incompatibilidade:**
  - Um fato importado pareado cuja data o usuário corrige continua aplicado na data do anúncio, e a edição não tem efeito.
  - O fato importado sem `com_date` e sem par não tem data de elegibilidade ("a `com_date` define só quem tinha posição"). Um implementador usa a data do extrato, outro a data do extrato − 1 dia útil.
  - A chave de dedup de fatos da AD-18 inclui `com_date`, que é nula nos fatos do Kinvo, e NULL não casa.
- **Correção:**
  - Fato com `user_edited` usa as próprias datas.
  - Sem `com_date`, a elegibilidade é o dia útil anterior à data efetiva.
  - A dedup usa `coalesce(com_date, trade_date)`.

### NR-11 — MÉDIO — Rendimento de RF: renda para o push, não renda para o motor, e juros de RF dentro ou fora da cota

- **Unidade A (AD-10):** "Rendimento que capitaliza … não é renda nem fluxo externo; juros pagos em conta são renda"; "a cota (TWR) exclui a parcela e os fluxos de RF".
- **Unidade B (AD-20):** o push semanal inclui todo provento `MANUAL`/`AUTOMATICO` exceto os tipos da FR-4.11. O glossário da PRD diz que renda recebida = "todos, exceto amortização e restituição".
- **Incompatibilidade:**
  - O aniversário da poupança (provento `MANUAL`) entra no total do push, mas não na renda de `wallet_monthly_summary`, e o detalhe da FR-8.3 diverge do push.
  - Não está dito se os juros de RF pagos em conta contam como retorno na cota (FR-7.2: "proventos contam como retorno") quando a RF está fora do TWR.
- **Correção:** a AD-20 exclui também os subtipos que capitalizam. A AD-10 fixa que a renda de ativo de RF fica fora da cota (e entra na renda do mês). A PRD ajusta o glossário.

### NR-12 — MÉDIO — Plano × fato sem carteira (AD-22, FR-2.11)

- **Unidade A (AD-22):** limites "checados só na escrita", e na FR-2.11 só a carteira padrão com o CPF do titular é editável no gratuito.
- **Unidade B (AD-14):** o fato manual não tem carteira e se aplica a todas as carteiras do CPF + corretora, inclusive as somente leitura.
- **Incompatibilidade:** a checagem de plano não tem carteira para avaliar. Uma história bloqueia todo evento manual do usuário rebaixado; outra libera evento manual em CPF de dependente.
- **Correção:** a AD-22 decide que o fato manual é permitido se o CPF é editável no plano e se aplica a todas as carteiras, como os automáticos.

### NR-13 — MÉDIO — Causa coalescida por usuário notifica eventos causados por lançamento retroativo

- **Unidade A (AD-13):** `cause` é o conjunto coalescido, e `PosicoesRecalculadas` carrega "as causas acumuladas", unidas no usuário.
- **Unidade B (AD-20):** "Replays causados por lançamento retroativo … nunca notificam".
- **Incompatibilidade:**
  - Um "vencimento do dia" do ativo P (`AGENDA`) e uma compra retroativa do ativo Q coalescem no mesmo replay. O fato de evento de Q, criado pela compra, com data-ex há 3 dias, é notificado.
  - O mesmo acontece dentro de um único ativo quando a `AGENDA` vem de outro anúncio.
- **Correção:** `PosicoesRecalculadas` carrega a causa por `asset_id` e, na `AGENDA`, o anúncio raiz que a originou. Só esse anúncio pode notificar.

### NR-14 — MÉDIO — `release/ledger`: sem "CI completo", sem regra de hotfix e com IT obrigatórios fora do CI

- **Unidade A (AD-24):** histórias do livro vão para `release/ledger` "com o CI completo". A AD-21, a AD-13 e a AD-14 exigem ITs em MySQL/Kafka com Testcontainers.
- **Unidade B (repositório e `AGENTS.md`):**
  - `build.yml` roda só `mvn test`, que pula `*IT`.
  - `frontend-ci.yml` só dispara para `main`/`develop`/`feature/**` e para PRs em `main`/`develop`, nunca em `release/ledger`.
  - O `AGENTS.md` manda abrir as branches a partir da `main`, e o orquestrador de histórias abre os PRs contra a `main`.
- **Incompatibilidade:**
  - O `PurgeCoverageIT` (A-3) e os ITs de concorrência não rodam em CI nenhum.
  - Os hotfixes na `main` durante o épico não têm regra de volta para `release/ledger`.
  - Os changelogs 47+ das duas linhas colidem na numeração e na ordem do `db.changelog-master.yaml`.
- **Correção (AD-24):**
  - Os workflows passam a disparar em `release/**`, com `mvn verify` e Docker.
  - Todo merge na `main` é levado para `release/ledger` no mesmo dia.
  - Os changelogs do épico só ganham número definitivo no merge final.
  - O `AGENTS.md` e o orquestrador registram `release/ledger` como base do épico.

### NR-15 — MÉDIO — "Tabelas brownfield chaveadas por ticker ganham `asset_id`" sem lista nem dono do catálogo; `PurgeCoverageIT` e `AGENTS.md` defasados

- **Unidade A (AD-9):** toda tabela brownfield por ticker ganha `asset_id`, e `assets` tem "uma linha global por ticker canônico".
- **Unidade B (`valuation-service` e Graham, AD-16):** `company`, `stock_price`, `company_intrinsic_value`, `graham_recommendations` e `market_ticker_quarantine` cobrem o universo inteiro da B3, não só os ativos do livro.
- **Incompatibilidade:** a regra não diz quais tabelas mudam nem quem cria os `assets` de tickers sem posição. Uma história cria em massa, outra deixa nulo.

  No expurgo:
  - o `AGENTS.md` ainda descreve `purgeInactiveFamilyProfiles` "com guard `FOR UPDATE`" em `family_profiles` e `b3_import_status` no `purgeProfileData`, o que contradiz a AD-21 e a AD-9;
  - o `PurgeCoverageIT` varre `user_id`, que nas tabelas legadas guarda `google_sub` (VARCHAR) e nas novas guarda `users.id`. O IT precisa semear os dois identificadores;
  - as isenções de `dlq_messages` e `ingestion_audits` (só no expurgo de conta) precisam constar da lista explícita do IT para o expurgo de CPF.
- **Correção:**
  - A AD-9 lista as tabelas que ganham `asset_id` neste ciclo (as do livro, da agenda e de `market_price_daily`) e manda o resto para o Deferred.
  - A AD-21 registra as duas formas de `user_id` e as isenções do expurgo por CPF.
  - A história do expurgo atualiza o `AGENTS.md`.

### NR-16 — BAIXO — ERD defasado em relação ao modelo de fato

`wallets ||--o{ ledger_entries` declara carteira obrigatória, mas o fato e o leilão têm `wallet_id` nulo; o correto é `|o--o{`. Faltam `ledger_matches`, `pending_fractions`, `realized_gains`, `announcement_source_presence` e `asset_aliases` com vigência, e `cerrado_wallet_settings` segue fictícia (RB-16).

### NR-17 — BAIXO — Coalescência de `COTACAO` com `asset_id` nulo; `OK` com pendência viva

- Um índice único (`user_id`, `kind`, `asset_id`) não coalesce `COTACAO` no MySQL, porque NULLs são distintos e as linhas se acumulam. Definir uma coluna gerada ou um sentinela.
- O motor marca `OK` mesmo quando uma `COTACAO` coalescida durante o cálculo continua na tabela. Declarar que `status` ignora `COTACAO` ou mantê-lo em `PENDING`.

### NR-18 — BAIXO — "Sem cotação se não for do próprio dia" em dia não útil

A AD-10 marca "sem cotação" todo dia sem fechamento próprio. Se `wallet_quota_daily` for por dia corrido, todo fim de semana e feriado aparece marcado. Fixar "fechamento do último dia útil B3 ≤ o dia; marca só se faltar o do último dia útil".

### NR-19 — BAIXO — Redação do expurgo e premissas não marcadas

- O passo 5 da AD-21 ("insere os ativos do CPF") vem depois do passo 4 (apagar). Dizer que os ativos e a menor data são lidos antes de apagar.
- O passo 2 trava "as linhas de `family_profiles` do CPF", o que inclui a linha `TITULAR` da conta excluída no passo 1 e trava uma conta sem a `user_ledger_state` dela. Não há ciclo de deadlock, mas vale filtrar `relationship <> 'TITULAR'`.
- As três `[ASSUMPTION]` da `.memlog` (`release/ledger`, build móvel manual, fallback do spike) aparecem na spine `final` como decisões firmes. Marcá-las ou confirmá-las com o Alex.

## Conferências sem achado

- **AD-9 NOT NULL × fato:** `profile_id` continua NOT NULL; `wallet_id` nulo só no fato (o leilão é a exceção, NR-7); `event_key` do fato não usa carteira, então "toda parte das chaves é NOT NULL quando a chave se aplica" se mantém.
- **AD-11 × `event_applications`:** a projeção é do motor (AD-10), a trava congela o fato, e não há escrita do motor em `MANUAL`/`IMPORTADO`. Coerente.
- **Modo fiscal:** "mesma função de aplicação e frações", com teste de propriedade fiscal = Σ gerencial. Coerente com o fato.
- **Exclusão do `ledger_pending` por linha lida × `ATIVO` + CAS da versão:** a coalescência de `ATIVO` sempre incrementa `ledger_version`, então o CAS descarta antes de apagar. Coerente.
- **Ordem de travas no expurgo:** `user_ledger_state` (ordem crescente) → `family_profiles`, reenumeração depois das travas. A conta do `TITULAR` fica fora, sem ciclo com a exclusão de conta. Coerente, salvo a redação do NR-19.
- **Dry-run 422 × FR-2.12:** no REST, o 422 com `recalculating` e a posição por carteira atende a FR-2.12. O problema está só na importação e no lote (NR-4).
- **Stack × AD-20 × Deferred:** as versões do Firebase, o Xcode 26.2, o Flutter 3.41 no Deferred e a Graph v26 estão consistentes entre si.
