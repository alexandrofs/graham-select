# Recheck adversarial — decisões C2, C3, A3, A4, A5

- **Alvo:** `ARCHITECTURE-SPINE.md` (spine Kerno 2026-12-06), entradas finais do `.memlog.md` (linhas 103–111)
- **Também lidos:** AD-2 da spine pai (emendada), PRD `prd-Kerno-2026-12-05` (glossário, FR-1.9, FR-2.12, FR-2.13, FR-3.7, FR-4.5, FR-4.14, FR-5.2..5.7), addendum, e o código em `backend/`
- **Data:** 2026-12-07
- **Veredito:** as cinco decisões estão bem amarradas ao PRD no texto, mas não podem ser implementadas como estão. O código atual contradiz duas premissas da A4 (fonte CVM funcional e "quarentena de cotação" separada da quarentena por evento). Além disso, a unidade gerencial por corretora (C3/A3) diverge do PRD e do modo fiscal. São 3 achados altos que pedem decisão, 5 médios e 4 baixos.

Legenda: **Autofix** = correção de texto sem nova decisão de produto. **Decisão** = exige escolha do Alex.

---

## Achados

### R1 — ALTA — Quarentena de cotação "anômala" é, no código, a quarentena por evento corporativo, e quebra o fechamento diário no dia do desdobramento (A4, A5)

- **ADs:** AD-2 (pai), AD-16, AD-19, AD-10; A4, A5
- **Evidência:** `SyncMarketDataUseCase` (common/valuation) aciona o circuit breaker em variação > 40% e grava `tb_market_ticker_quarantine` com status `QUARENTENA_EVENTO_CORPORATIVO`. A partir daí ele "retém o preço congelado" e pula o ticker nos ciclos seguintes. `MarketQuarantineStatus` só tem `NORMAL`, `QUARENTENA_EVENTO_CORPORATIVO` e `OVERRIDDEN`. Ou seja, a "quarentena de cotação anômala" que a AD-2 e a AD-16 mantêm é o mesmo mecanismo da "quarentena por evento corporativo" que elas removem. E ela dispara justamente em desdobramento e grupamento.
- **Efeito com A4:** o fechamento diário vem "da cotação corrente que o `MarketDataScheduler` já busca". No dia ex de um desdobramento 1:4, o ticker entra em quarentena. O fechamento fica sem gravar (vira "sem cotação", e o replay usa o último preço conhecido, pré-split) ou é gravado com o preço congelado. O motor aplica o evento na data-ex (AD-14). Assim, `wallet_quota_daily` multiplica a quantidade nova pelo preço antigo, e o patrimônio e o TWR saltam ~4×. Além disso, o GPS bloqueia o ativo até um override manual.
- **Agravante:** `MarketDataScheduler` roda com `0 0 20 * * MON-FRI` (`application.yml`), sem calendário B3. Em feriado, gravaria um "fechamento" com a data do feriado e o preço do pregão anterior. `B3CalendarPort` ainda não existe no código.
- **Correção sugerida (Decisão):**
  1. Antes de avaliar o circuit breaker, consultar a agenda: se há evento com data-ex no pregão, comparar com o preço anterior ajustado pelo fator do evento.
  2. Renomear o status para `QUARENTENA_COTACAO_ANOMALA`.
  3. Gravar `market_price_daily` com a data do pregão da cotação (timestamp de mercado da Brapi), só em dia útil do `B3CalendarPort`.
  4. Decidir se uma cotação em quarentena entra em `market_price_daily`. Recomendação: não entra, e o dia fica "sem cotação" até o override.

### R2 — ALTA — "CVM como fonte única" se apoia num crawler sem evidência de funcionar (A4)

- **ADs:** AD-14, AD-17, FR-4.14, FR-5.1, FR-5.4; A4
- **Evidência:**
  - `CvmOfficialCrawlerAdapter` busca `https://sistemas.cvm.gov.br/proventos/<TICKER>` e `/fatos-relevantes/<TICKER>`.
  - O único teste (`CvmOfficialCrawlerAdapterTest`) usa HTML sintético (`table.tabelaProventos`). Não há fixture real nem indício de que esse endpoint exista.
  - O adapter engole a falha por ticker (`catch` → log → segue) e devolve só a lista. Não há o sinal de "consulta saudável por fonte e ticker" que a AD-17 exige para não cancelar anúncios.
  - Lê um único `rate` decimal: sem proporção numerador/denominador (AD-15), sem custo atribuído de bonificação (FR-5.4; o addendum diz que ele "vem da agenda de mercado"), sem data-ex e sem GRUPAMENTO, AMORTIZACAO ou RESTITUICAO_CAPITAL.
  - A Brapi, que A4 remove, é a única fonte com integração testada contra o contrato real, e só traz `cashDividends`.
- **Efeito:** remover `BrapiCorporateEventsAdapter` e a fusão pode deixar a agenda vazia em produção. Com isso, SM-2, SM-3 e todo o F4/F5 falham em silêncio, porque falha de crawler não conta como "sumiu".
- **Correção sugerida (Decisão):**
  1. Fazer um spike que valide uma fonte CVM real e estruturada (proventos de ações, rendimentos de FII, eventos com proporção e custo atribuído) com fixture real, **antes** de remover a Brapi.
  2. Até lá, manter a Brapi como fonte secundária, aproveitando `announcement_source_presence`, que já aceita várias fontes.
  3. Fixar no port o contrato de saúde por (fonte, ticker), com teste.

### R3 — ALTA — A unidade gerencial carteira + CPF + corretora + ativo diverge do PRD ("combinação") e da pré-validação FR-2.12 (C3, A3)

- **ADs:** AD-10, AD-14 (unidade de posição, modos), AD-25; PRD glossário ("Combinação: carteira + CPF + ativo; é a unidade de posição, preço médio e ganho de capital"), FR-2.12
- **Divergência 1 (PM e ganho):** o modo gerencial calcula PM e ganho de capital por carteira + CPF + corretora + ativo. As telas "agregam" custo ÷ quantidade. Depois de uma venda parcial numa só corretora, o PM agregado e o ganho gerencial diferem do PM por combinação que o PRD define.
  - Exemplo: a corretora A tem 10 ações a R$ 10 e a corretora B tem 10 ações a R$ 20. Vender 10 em A dá ganho sobre R$ 10, e o PM restante fica em R$ 20. Pela combinação, o ganho seria sobre R$ 15 e o PM restante, R$ 15.
- **Divergência 2 (pré-validação):** a FR-2.12 (e a AD-25) pré-valida a venda por carteira + CPF + ativo. Uma venda de 15 na corretora A, com 10 em A e 10 em B, passa na pré-validação. No replay, A fica com −5 e gera `INCONSISTENTE`. Duas unidades que cumprem as próprias regras ao pé da letra divergem.
- **Correção sugerida (Decisão):**
  - **(a)** PM e ganho gerencial por carteira + CPF + ativo, com corretora só como dimensão de quantidade para eventos e frações. Os intervalos seguem por corretora, mas o custo é reatribuído por PM da combinação.
  - **(b)** Ou emendar o glossário do PRD e a FR-2.12, e fazer a pré-validação por carteira + CPF + corretora + ativo (o 422 mostra a posição por corretora).

### R4 — MÉDIA/ALTA — Modo fiscal "ignorando carteira e corretora" quebra frações e não diz o que lê do livro (A3)

- **ADs:** AD-14 (Modos, Fração), AD-9 (mapa `GetTax*`), AD-11, AD-13, AD-15; FR-5.2, FR-5.5, FR-2.13
- **Problema 1 (frações):** "mesmas regras de evento e fração" com cálculo "por CPF + ativo, ignorando corretora" dá frações diferentes das reais.
  - Exemplo: 1 ação na corretora A e 1 na corretora B, grupamento 2:1. Pela FR-5.2 e FR-5.5 (por CPF + corretora), cada corretora fica com 0 ação e meia fração pendente de leilão, ou seja, 0 ação e 2 frações. Somando por CPF, o resultado é 1 ação e nenhuma fração. O custo e o ganho do `LEILAO_FRACAO` divergem entre os dois modos.
- **Problema 2 (o que o modo fiscal lê):** não está dito se o modo fiscal **gera** automáticos e pareia (precisaria de `ledger_matches`, que é escrita só do motor e não cabe num dry-run no `api`) ou se **consome** as linhas `AUTOMATICO` já materializadas. Também não está dito que oculta lápides. Se gerar, viola o determinismo entre motor e `api`, porque pares estáveis dependem do histórico.
- **Problema 3 (versão):** IR calculado com `projected_version < ledger_version` lê automáticos defasados. Exemplo: uma compra retroativa antes de uma bonificação ainda não regerada.
- **Correção sugerida (Autofix):**
  1. O modo fiscal aplica eventos e frações por CPF + corretora e só então agrega por CPF + ativo para PM e ganho.
  2. Consome as linhas `AUTOMATICO` materializadas, sem gerar nem parear, e ignora lápides.
  3. Os endpoints de IR devolvem `recalculating` e `status` como as leituras de projeção (AD-13), ou esperam `OK`.

### R5 — MÉDIA — Evento corporativo: granularidade da linha, trava e escopo do casamento indefinidos (C2)

- **ADs:** AD-9, AD-11, AD-14 (Anúncio, Casamento de evento, Supressão); FR-5.2, FR-5.6, FR-5.7
- **Problema 1 (granularidade):** o evento é calculado sobre CPF + corretora, mas gravado como uma linha por carteira + CPF + corretora, que pode ser travada ou virar lápide individualmente. Se o usuário edita a proporção numa carteira ou exclui uma das linhas, o cálculo no total de CPF + corretora (arredondamento, sobra, fração) fica indefinido.
- **Problema 2 (evento manual):** o evento manual da FR-5.6 é declarado por CPF + corretora. Não está dito qual `wallet_id` recebe nem se vira N linhas.
- **Problema 3 (escopo do casamento):** o casamento "ticker + tipo + proporção" não tem escopo de CPF, corretora ou carteira. Ao pé da letra, um evento importado em um CPF casa com o anúncio e suprime o automático de outro CPF. `ledger_matches(ledger_entry_id, root_announcement_id)` não diz quais `event_key` ficam suprimidas.
- **Problemas menores:**
  - Usa ticker, e não `asset_id`: grupamentos costumam vir com troca de ticker (AD-9 trata troca de ticker como alias).
  - A proporção do Kinvo (texto, FR-1.7) e a da agenda não têm forma canônica. Por exemplo, bonificação "10%" × 11/10 × 1:10.
- **Correção sugerida (Decisão + Autofix):**
  1. A linha de evento guarda o **delta de quantidade e custo resultante** por carteira, calculado pelo motor, e fica autocontida quando travada. A trava de qualquer linha do grupo CPF + corretora congela o grupo inteiro daquele anúncio.
  2. O casamento é feito por (`asset_id`, CPF, corretora) e suprime todas as `event_key` daquele anúncio raiz nesse CPF + corretora.
  3. A proporção é normalizada como fração reduzida novo/antigo.

### R6 — MÉDIA — Corte da migração: lápide, mudança de corte e janela de 5 dias úteis (C2)

- **ADs:** AD-11 (Exclusão), AD-14 (Corte), AD-18 (Desfazer), AD-10; FR-4.5, FR-5.7
- **(a) Lápide fora da janela (Autofix):** só um `IMPORTADO` *posterior ao corte* vira lápide, mas os automáticos de evento nascem a partir de corte − 5 dias úteis. Se o usuário exclui um evento importado com data-com em [corte − 5 dias úteis, corte), a linha é apagada de vez e o automático equivalente ressuscita no próximo replay.
  - **Correção:** o limiar da lápide é o início da janela de geração do tipo: corte para proventos, corte − 5 dias úteis para eventos.
- **(b) Mudança de corte (Autofix + Decisão):** desfazer a primeira sessão Kinvo, ou fazer a primeira importação Kinvo depois de já haver lançamentos manuais e automáticos gerados, muda o corte de **todos** os ativos do CPF. A AD-18 só grava "D = data mais antiga afetada" para os ativos da sessão.
  - **Correção:** gravar pendência para todos os ativos do CPF, com D = min(corte antigo, corte novo) − 5 dias úteis.
  - **Decisão pendente:** o que acontece com automáticos **travados** e lápides que ficam antes do novo corte. O motor não os toca, e eles duplicam o histórico importado.
- **(c) Termos sem definição (Decisão):**
  - "Última data coberta" não está definida: data máxima das linhas do CPF ou data de exportação do extrato? Se o extrato traz proventos provisionados com data futura, o corte salta para o futuro.
  - "CPF sem corte = sem limite inferior" também não está escrito.
- **(d) Evento creditado tarde (Decisão):** evento creditado mais de 5 dias úteis depois da data-com (comum em grupamento com leilão de frações). O importado fica fora da janela, não casa e não bloqueia, porque o bloqueio vale só para o automático "cuja janela o contenha". O evento é aplicado duas vezes.
  - **Correção:** um evento importado sem anúncio bloqueia o automático do mesmo ativo, tipo e proporção em CPF + corretora com data-com entre a data do extrato − N dias úteis e a data do extrato. Ou o casamento ganha janela assimétrica configurável.

### R7 — MÉDIA — A5 × FR-3.7: ordem do excedente, semântica do teto e N<5

- **ADs:** AD-16, AD-2 (pai), AD-1; FR-3.7, FR-3.5, FR-3.6
- **Ordem do excedente:** a FR-3.7 diz que "cada ativo recebe até atingir a meta dele, e o que sobra passa ao próximo ativo e depois à próxima classe". Nenhum ativo passa da meta enquanto outra classe tem falta. A AD-16 e o pai AD-2 redistribuem o excedente entre ativos da **mesma** classe além da meta (até o teto) **antes** do spillover para outras classes. A ordem diverge.
- **Teto ambíguo:** "limita só o excedente além da própria meta" admite duas leituras:
  - (i) posição final ≤ max(meta, teto) × P';
  - (ii) excedente recebido ≤ teto × P'.
  - No caso obrigatório (meta de 20% e teto de 10%), (i) dá excedente 0 e (ii) permite até 30%.
- **N<5:** "a meta nunca é cortada" conflita com o pai ("N<5 → Meta% = 0"). O `CerradoAllocationEngine` atual exclui do denominador a nota do bloqueado, e então não surge excedente. Se a nota fica no denominador, surge excedente. São duas implementações válidas com resultados diferentes.
- **Código:** o engine atual corta o alvo bruto no teto (`effectiveCap4 = min(ceiling, metaC)`, redistribuição iterativa por nota). Se só o GPS mudar, a tela do Cerrado e a sugestão usam metas diferentes, que é justamente o que a AD-16 previne.
- **Correção sugerida (Decisão + Autofix):**
  1. Escolher a ordem: FR-3.7 pura, ou teto/redistribuição intra-classe, e emendar o lado perdedor.
  2. Fixar a fórmula do teto com o caso de 3 ativos resolvido numericamente na AD-16.
  3. Fixar que o ativo bloqueado sai do denominador de notas.
  4. Citar a mudança obrigatória no `CerradoAllocationEngine`.

### R8 — MÉDIA — Fechamento diário e COTAHIST pelo caminho de versão do livro geram tempestade de replays (A4, C3)

- **ADs:** AD-19, AD-13, AD-10, AD-12; NFR-1, SM-4
- **Problema:** cada fechamento publica `CotacoesAtualizadas` por ticker. O fan-out grava `ledger_pending` e **incrementa `ledger_version`** de cada usuário com o ativo, porque a AD-13 só conhece esse caminho. Às 20h, um usuário com 30 tickers recebe 30 incrementos em sequência. Cada um invalida o replay em curso, que pela AD-13 é descartado e recomeça. Uma confirmação de importação de ~30 s (SM-4) nesse horário pode ficar em laço.
- **Efeitos colaterais:**
  - Todo usuário fica `recalculating` diariamente, e o NFR-1 deixa de medir só a confirmação.
  - Um upload COTAHIST de anos força replay completo de automáticos, `ledger_matches` e intervalos de todos os usuários, só para recalcular cota.
- **Correção sugerida (Decisão):** criar uma pendência de tipo "só cota" (`ledger_pending.kind = QUOTE`, ou `asset_id` nulo), coalescida por usuário e dia, que recalcula só `wallet_quota_daily` e `wallet_monthly_summary` a partir de D sem regerar o ativo. O fan-out de cotação publica um comando por usuário, não por ticker. Definir se esse tipo incrementa versão; recomendação: incrementa só `quote_version` separada.

### R9 — MÉDIA — Fan-out pelos intervalos lê projeção defasada (C3)

- **ADs:** AD-17, AD-10, AD-13
- **Problema:** o fan-out de anúncio novo, corrigido ou cancelado consulta `position_intervals` na data-com. Um usuário com compra retroativa ainda pendente (`PENDING`) não aparece. Se o replay dele leu `dividend_announcements` antes do commit do anúncio novo, e o anúncio não incrementa a versão do usuário, o automático só aparece no próximo replay daquele ativo, que pode nunca ocorrer.
- **Correção sugerida (Autofix):** o fan-out inclui também os usuários com `ledger_pending` do `asset_id`. Alternativa: o motor relê, na fase de escrita, os anúncios com `processed_at` posterior à leitura e recomeça se houver novos.

### R10 — MÉDIA — Determinismo e escalas vs. esquema existente (A3)

- **ADs:** AD-15, AD-14, AD-17
- **Determinismo:**
  - "Replay do zero = replay a partir de D" é falso por construção. Pares em `ledger_matches` são estáveis e dependem da ordem histórica em que linhas e anúncios surgiram, e lápides e travas são estado.
  - **Correção (Autofix):** o teste de propriedade fixa `ledger_matches`, lápides e travas como entrada e compara projeção e automáticos.
- **Escalas (verificadas no changelog 32):**
  - `dividend_announcements.rate` e `net_value` são `DECIMAL(16,6)`, contra `NUMERIC(24,10)` da AD-15 para valor por ação.
  - A unicidade (ticker, com_date, type, rate) opera sobre o valor truncado.
  - Não há colunas de proporção (numerador/denominador) nem de custo atribuído.
  - **Correção (Autofix):** declarar o changelog incremental que amplia `rate` e `net_value` e adiciona `ratio_num`, `ratio_den` e custo atribuído, e explicitar se a chave natural usa a taxa já na escala nova.
- **Escalas não fixadas:** patrimônio e fluxos de `wallet_quota_daily`, e saldo e rentabilidade de `wallet_monthly_summary`.
  - **Correção (Autofix):** patrimônio e fluxos em `NUMERIC(19,4)`, arredondados por dia; rentabilidade em `NUMERIC(24,10)`.

### R11 — BAIXA — `pending_fractions` sem carteira × `LEILAO_FRACAO` (A3)

- **ADs:** AD-9, AD-14, AD-21; FR-5.5
- **Problema:**
  - A fração pendente é por CPF + corretora + ativo + anúncio raiz, mas a linha `LEILAO_FRACAO` precisa de `wallet_id` (AD-9). Não está dito em qual carteira entra a venda e o ganho gerencial.
  - Não está dito como o custo da fração sai de cada carteira: proporcional à fração de cada uma, ou da carteira que recebeu a sobra?
  - Não está dito como a venda referencia a fração (anúncio raiz).
  - Também falta dizer o que ocorre se o anúncio for corrigido ou cancelado depois do leilão lançado: a venda vira `INCONSISTENTE`?
- **Expurgo:** `pending_fractions` precisa de `profile_id` para entrar no `purgeProfileData`, o que está implícito.
- **Correção sugerida (Decisão):** o custo sai de cada carteira na proporção da fração que ela teria. A `LEILAO_FRACAO` referencia `root_announcement_id` e é repartida pelo motor entre as carteiras na mesma proporção, ou o usuário escolhe a carteira.

### R12 — BAIXA — Textos defasados ou errados sobre o código

- **ADs:** mapa de capacidades, AD-10, AD-21, Deferred, AD-19
- **Mapa de capacidades:** "IR / ganho de capital existente → `common/tax` lendo a projeção" contradiz a AD-9 e a A3 (modo fiscal sobre o livro, sem projeção).
- **"Ganho de capital":** a AD-10 lista "ganho de capital gerencial" na projeção e a AD-21 lista "ganho de capital" no expurgo, sem tabela nomeada. Não está claro se existe tabela fiscal; pela A3, não deveria existir.
- **Deferred:** "IR por CPF" aparece no backlog, mas a A3 mantém o IR por CPF neste ciclo. Provavelmente o item quer dizer "PM fiscal por CPF nas telas" (FR-2.13).
- **AD-19, rota da Brapi:** a AD-19 diz "Brapi pela rota v2", mas o código usa `https://brapi.dev/api/quote/{tickers}` com `modules=summaryProfile,financialData,defaultKeyStatistics` (`BrapiMarketDataAdapter`). A família `/api/v2/...` da Brapi, até onde se sabe, cobre cripto, moeda, inflação e Selic, não ações e fundamentos. Confirmar antes de fixar.
- **AD-17:** está certo que o `CorporateEventsScheduler` existe; hoje ele roda às 21h, não às 05h. A mudança de cron tem de ser espelhada no Helm (AD-8).
- **Correção sugerida (Autofix):** alinhar o mapa e o Deferred com a A3, nomear a tabela de ganho gerencial (ou remover "ganho de capital" do expurgo, se não houver tabela) e trocar "rota v2" por "rota `/api/quote` atual (verificar Sunset)".

---

## Verificações sem achado

- **C2 × FR-1.9, FR-4.5 e FR-5.7:** o texto da regra de corte, a janela de −5 dias úteis e o casamento por janela batem com o PRD emendado.
- **C3 × AD-21:** `position_intervals`, `wallet_quota_daily`, `wallet_monthly_summary` e `pending_fractions` estão na lista de expurgo. Ficaram fora do expurgo por CPF só as tabelas sem `profile_id`.
- **C3 × AD-13 e AD-25:** os intervalos e as cotas são gravados na mesma transação de escrita do motor, sob a trava.
- **Símbolos citados que existem:** `MarketDataScheduler`, `BrapiCorporateEventsAdapter`, `CompositeCorporateEventsCrawler` (fusão por `DividendKey(ticker, comDate, type, rate)`), `CorporateEventsScheduler`, `tb_market_ticker_quarantine`, `DEFAULT_QUALITY_GRADE = 6`, `WhatsappGatewayPort`, `PortfolioSnapshotJpaAdapter`, `CustodyTickerRepositoryImpl`, `AdminTickerService` e `GetTax*UseCase` (em `common/tax`).
- **`CorporateEventType`:** tem DIVIDENDO, JCP, RENDIMENTO, BONIFICACAO e DESDOBRAMENTO, como diz o addendum.
- **`B3CalendarPort`:** ainda não existe, o que é coerente com "novo em `common`".
