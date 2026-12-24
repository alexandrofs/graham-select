# Validação adversarial — spine Kerno 2026-12-06 (versão de 2026-12-07)

- **Alvo:** `ARCHITECTURE-SPINE.md` (AD-9..AD-25), com o `.memlog.md` até a linha 119
- **Também lidos:** spine pai `architecture-graham-select-2026-11-21/ARCHITECTURE-SPINE.md` (AD-2 emendada), PRD `prd-Kerno-2026-12-05/prd.md` (FR-1.14, FR-2.4, FR-2.9..2.15, FR-4.5..4.13, FR-5.6..5.8, FR-6.8, FR-7.2, FR-7.3, FR-8.x), revisões anteriores em `reviews/` e o código em `backend/` (`UserDataPurgeAdapter`, `UnlinkFamilyProfileUseCase`, `AccountPurgeScheduler`, `PurgedSubjectPort`, `FamilyProfileController`/`@RequirePremium`, `AiPortfolioSnapshotAssembler`, `PortfolioSnapshotJpaAdapter`)
- **Lente:** construir duas unidades, um nível abaixo, que cumprem cada AD ao pé da letra e ainda assim saem incompatíveis (formato de dado compartilhado, dois donos da mesma entidade, caminhos de mutação conflitantes)
- **Data:** 2026-12-08
- **A spine não foi alterada.**

## Veredito

**Não está pronta para fatiar histórias sem emendas, mas o paradigma se sustenta.** Livro único, motor como único escritor da projeção, pendência durável, CAS por `ledger_version` e trava por usuário fecham a maior parte dos furos das rodadas anteriores. Os buracos que restam não estão no núcleo. Estão nas bordas que a spine nomeia, mas não amarra:

- quem é dono do conteúdo de uma linha de evento não automática;
- o que o replayer em dry-run no `api` lê;
- a identidade por ticker na agenda e nas cotações;
- o apagamento de pendências `COTACAO`;
- os caminhos de expurgo por CPF que não são o da FR-2.14.

Encontrei **22 furos: 1 crítico, 9 altos, 8 médios e 4 baixos.** Nenhum exige trocar o paradigma: todos se fecham apertando um AD existente ou com uma cláusula nova.

### Furos antigos: conferência

| Furo anterior | Situação em 2026-12-07 |
| --- | --- |
| C1 identidade do anúncio / `event_key` | Fechado: raiz + `origin_event_key` imutável + índice só em `AUTOMATICO` não travado. Resta a identidade por ticker na reconciliação (ADV-5). |
| C2 evento Kinvo reaplicado | Fechado: janela [data-com, +5 du], `ledger_matches` e bloqueio de 30 dias. |
| C3 projeção só da posição atual | Fechado: `position_intervals`. A data efetiva do evento no intervalo segue aberta (ADV-9). |
| C4 tombstone sem trava | Fechado para a FR-2.14 e a exclusão de conta. Aberto para desvincular CPF e para o backfill de inativos (ADV-8). |
| C5 migração de `trades` | Fechado (corte limpo, release única). |
| R1 quarentena × evento | Fechado no texto (fator do evento da agenda). |
| R3 unidade gerencial | Fechado (combinação carteira + CPF + ativo; corretora só como dimensão de quantidade). |
| R4 modo fiscal | Parcial: lê automáticos materializados, mas diverge do gerencial em grupo congelado (ADV-7). |
| Antigo #13 escala na deduplicação | Parcial: `compareTo` sem normalização por fonte (ADV-13). |
| Antigo #16 dry-run × motor | Parcial: resolvido só para o modo fiscal, não para prévia, pré-validação e rateio manual (ADV-6). |
| Antigo #17 data efetiva do evento × COTAHIST bruto | Parcial: "materializa na data-ex" fixa quando a linha nasce, não em que data a quantidade muda (ADV-9). |
| Antigo #22 sessão B3 assíncrona | Parcial: estado da sessão fechado; multiplicidade dentro do mesmo arquivo aberta (ADV-3). |

---

## Furos

### ADV-1 — CRÍTICO — Linha de evento `MANUAL`/`IMPORTADO`: dois donos para o mesmo conteúdo

- **Unidade A (história "evento manual", FR-5.6):** segue a AD-14 ("o `api` grava uma linha por carteira com posição nesse CPF + corretora, pelo mesmo rateio, na mesma transação") e a AD-11 (o `api` é o único escritor de `MANUAL`). Ela calcula o rateio e o delta de quantidade e custo de cada carteira no momento da gravação e persiste as linhas.
- **Unidade B (motor):** segue a AD-14 ("Linha de evento: uma por carteira + CPF + corretora, com o **delta de quantidade e custo resultante calculado pelo motor**") e a AD-10 (replay a partir de D). Ele recalcula o delta de todo evento no replay, mas pela AD-11 não pode gravar em linha `MANUAL`/`IMPORTADO`.
- **Incompatibilidade:** depois de uma compra retroativa, antes da data-com, numa carteira que não tinha o ativo, o rateio do evento manual muda. Uma carteira nova precisa de linha, e os deltas das outras mudam. O `api` não reexecuta, porque só escreve na ação do usuário. O motor não pode escrever. O resultado depende de quem implementou:
  - se o motor usa o delta da linha persistida, a carteira nova fica com a quantidade pré-evento, sem aviso;
  - se o motor recalcula o delta em memória a partir da proporção, a projeção diverge da linha gravada, e o teste de propriedade "replay do zero = replay de D" quebra quando a linha está travada.

  O mesmo vale para evento `IMPORTADO` do Kinvo, que chega já atribuído por carteira.
- **Fechamento (apertar AD-14 e AD-11):** separar o **fato** da **aplicação**.
  - A linha `MANUAL`/`IMPORTADO` de evento guarda só o fato declarado: ativo, tipo, data-com, proporção, CPF, corretora e, se houver, custo atribuído. Ela é **uma por CPF + corretora**, sem carteira e sem delta. O dono é o `api`.
  - O rateio e os deltas por carteira são **projeção**: o motor os grava numa tabela própria (`event_applications`, chave = linha do fato + carteira) e os recalcula a cada replay.
  - A trava (`user_edited`) congela o fato, não a aplicação.
  - Linhas `AUTOMATICO` de evento seguem o mesmo modelo, ou a AD-14 diz explicitamente que delta persistido em linha não automática é proibido.

### ADV-2 — ALTO — Pendência `COTACAO` apagada sem ter sido processada

- **Unidade A (fan-out de `CotacoesAtualizadas`):** segue a AD-10 e a AD-19. Faz upsert de uma pendência `COTACAO` coalescida "por usuário e dia" e, por regra, **não** incrementa `ledger_version`.
- **Unidade B (motor):** segue a AD-13. Lê versão e pendências sem trava, calcula e, na transação final, "apaga só as pendências com `version ≤ versão lida`" e "apaga a `COTACAO` depois de processada".
- **Incompatibilidade:** durante o cálculo, o admin sobe um COTAHIST de 2023, e o fan-out insere uma `COTACAO` com data 2023-01-02. Como `ledger_version` não muda, essa linha nasce com `version` igual à versão lida, ou reaproveita, por coalescência, a linha de usuário e dia já lida. O motor a apaga sem ter recalculado a partir de 2023. As cotas de 2023 em diante ficam erradas para sempre, sem `FAILED` e sem aviso. Pela regra literal do CAS, o motor nem percebe a mudança.
- **Fechamento (apertar AD-13):** o motor apaga **exatamente as linhas que leu**, por PK e com o `from_date` lido (`DELETE … WHERE id IN (:lidas) AND from_date = :lido`). `COTACAO` ganha um contador próprio (`quote_seq`) ou um `updated_at` comparado no delete. Coalescer pendências `COTACAO` só pode **baixar** o `from_date` de uma linha ainda não lida. Teste de concorrência obrigatório no IT do motor.

### ADV-3 — ALTO — Linha B3 em transação própria × multiplicidade da FR-1.14 dentro do mesmo arquivo

- **Unidade A (consumidor `trade-extracted`):** segue a AD-18 e a AD-25. Cada linha é uma transação sob a trava. A contagem de duplicatas por multiplicidade roda "dentro da trava, contra o livro".
- **Unidade B (regra da FR-1.14):** "duas linhas iguais no arquivo e uma no Kerno importam uma". A multiplicidade é **arquivo × livro anterior**.
- **Incompatibilidade:** duas execuções iguais no mesmo dia (mesmo ativo, preço e quantidade, por exemplo uma ordem fracionada), num arquivo B3 novo. A primeira linha grava. A segunda encontra a primeira no livro e é descartada como duplicata. O resultado é perda silenciosa de quantidade, gravada como "ignorada" em `import_session_rows`, e o desfazer de outra sessão pode até reinseri-la errado. O Kinvo, que confirma numa transação só, não tem o problema, então as duas fontes divergem para o mesmo extrato.
- **Fechamento (apertar AD-18):**
  - cada linha carrega `import_session_id` e um ordinal dentro do grupo de chave da FR-1.14 no arquivo, atribuído pelo parser;
  - a contagem exclui as linhas da **própria sessão**;
  - uma linha com ordinal k é duplicata só se o livro, fora da sessão, tem ≥ k linhas com a mesma chave.

  A regra fica em `common`, usada pelas três fontes.

### ADV-4 — ALTO — Substituição FR-4.7 × reimportação Kinvo: renda contada duas vezes

- **Unidade A (motor, exceção FR-4.7 da AD-11):** substitui um provento `IMPORTADO` não travado por `AUTOMATICO` (delete + insert). O automático tem valor = quantidade × taxa, arredondado (AD-15), que pode diferir em centavos do líquido do Kinvo.
- **Unidade B (confirmação de uma segunda sessão Kinvo, AD-18):** deduplica "contra o livro, pela chave da FR-1.14" (ativo, CPF, corretora, data, tipo, quantidade, preço), com `compareTo`.
- **Incompatibilidade:**
  - O `IMPORTADO` original não existe mais, e o `AUTOMATICO` não casa pela chave da FR-1.14 (valor diferente, e a spine não diz se a deduplicação de importação compara contra linhas `AUTOMATICO`). A segunda sessão reinsere o provento como `IMPORTADO`.
  - No replay, o pareamento da AD-14 ("N linhas sem anúncio e M anúncios **elegíveis**") não define se um anúncio que já tem `AUTOMATICO` materializado é elegível. Se não for, o importado fica sem par e a renda duplica.
  - O mesmo acontece com a segunda sessão que estende a cobertura depois do corte. Os automáticos já existem com data de pagamento ≥ corte, e o Kinvo traz os mesmos proventos.
- **Fechamento (apertar AD-14 e AD-18):**
  - Um anúncio é **elegível** para pareamento enquanto não tiver par em `ledger_matches`, **mesmo que tenha automático materializado**. O par com uma linha sem anúncio faz o motor aplicar a FR-4.5/FR-4.7 a esse par (manter ou substituir), nunca manter os dois.
  - A deduplicação de importação de proventos compara também com `AUTOMATICO` pela `payment_key` mais o valor com tolerância declarada (ADV-12), e não só pela chave exata da FR-1.14.

### ADV-5 — ALTO — Troca de ticker: agenda e cotação por ticker × identidade por `asset_id`

- **Unidade A (agenda, AD-17):** a chave natural do anúncio é (ticker, data-com, tipo, taxa). A presença e a reconciliação rodam "por fonte e ticker". `market-events` usa chave = ticker (AD-12).
- **Unidade B (catálogo, AD-9):** "a troca de ticker vira alias em `assets` e não muda o `asset_id`". O fan-out e `ledger_pending` usam o `asset_id`.
- **Incompatibilidade:**
  1. Depois de VVAR3 → VIIA3, a fonte passa a devolver os anúncios futuros sob VIIA3. Para o grupo (fonte, VVAR3), eles "sumiram", e, após 2 syncs saudáveis com data-com na janela, viram `CANCELADO`. Para (fonte, VIIA3), surgem sem par e viram **anúncios novos com outra raiz**. O motor apaga os automáticos não travados da raiz antiga e gera os da raiz nova. Uma linha **travada** da raiz antiga não suprime a nova, porque o `origin_event_key` é diferente. Resultado: provento em dobro e um segundo push de evento (AD-20, que deduplica pela raiz).
  2. `market_price_daily` é (ticker, data). O motor resolve o `asset_id` para o ticker canônico atual e não encontra cotação antes da troca. Ou encontra só o último preço sob o ticker novo e marca "sem cotação" o histórico inteiro, com a TWR e o patrimônio saltando na data da troca.
  3. A AD-12 diz "chave = ticker", e a AD-9 diz "fan-out por ticker … usam sempre o `asset_id`": formulações conflitantes para o mesmo produtor.
- **Fechamento (nova cláusula na AD-9, aplicada na AD-17 e na AD-19):**
  - `asset_aliases`/aliases de ticker ganham vigência (`valid_from`, `valid_to`).
  - Todo adapter de fonte resolve ticker → `asset_id` **na borda**, via `AssetResolverPort`, antes de reconciliar ou gravar.
  - A chave natural do anúncio, a presença por fonte e a reconciliação passam a ser por `asset_id`.
  - `market_price_daily` é chaveada por (`asset_id`, data). O ticker de origem é só coluna informativa.
  - A chave de `market-events` é o `asset_id`.

### ADV-6 — ALTO — Replayer em dry-run no `api` sem contrato do que lê

- **Unidade A (pré-validação de venda e prévia Kinvo no `api`, AD-14/AD-25):** roda o `CombinationReplayer` "em dry-run, contra o livro, não contra a projeção". Para ter a quantidade depois de uma bonificação, ou ela **gera** os automáticos em memória a partir de `dividend_announcements`, ou **consome** os `AUTOMATICO` materializados.
- **Unidade B (motor):** gera e pareia com histórico estável (`ledger_matches`, pares que "só são desfeitos quando uma ponta deixa de existir").
- **Incompatibilidade:**
  - Se A gera, pareia do zero e pode escolher pares diferentes dos do motor (os pares do motor dependem do histórico). Então a posição na pré-validação difere da posição do motor: o `api` aceita uma venda que o motor marca `INCONSISTENTE`, ou rejeita com 422 uma venda válida.
  - Se A consome os materializados com `projected_version < ledger_version` (por exemplo, uma compra retroativa ainda não reprocessada antes de um desdobramento), a quantidade fica defasada.
  - A AD-14 só fecha isso para o modo **fiscal**. A FR-5.6 (rateio do evento manual) e a FR-2.12 (em que data se mede a posição: a atual ou a da `trade_date`?) herdam a mesma ambiguidade.
- **Fechamento (apertar AD-14):** fixar um único contrato de dry-run gerencial:
  - lê o livro **mais** os `AUTOMATICO` materializados **mais** `ledger_matches`, sem gerar nem parear (igual ao fiscal);
  - mede a posição **na `trade_date` e em toda data posterior** (a venda não pode deixar nenhum intervalo futuro negativo);
  - quando `projected_version < ledger_version` para o ativo, devolve o resultado marcado `recalculating`, e a escrita segue com aviso em vez de 422.

  A prévia do Kinvo mostra que os proventos automáticos aparecem após o replay, sem simulá-los.

### ADV-7 — ALTO — Modo fiscal × modo gerencial com grupo de evento congelado

- **Unidade A (motor, AD-14):** "a trava ou lápide de qualquer linha do grupo (CPF + corretora + anúncio raiz) congela o grupo inteiro", e o motor usa os deltas persistidos.
- **Unidade B (IR no `api`, AD-14 Modos):** "aplica eventos e frações por CPF + corretora, com as mesmas regras do gerencial". Uma leitura literal reaplica a **proporção** sobre a quantidade agregada de CPF + corretora e recalcula as frações, porque `pending_fractions` é projeção do motor e o modo fiscal não lê projeção.
- **Incompatibilidade:** com o grupo congelado, uma compra retroativa antes da data-com recebe o evento no fiscal (proporção × quantidade nova), mas não no gerencial (delta congelado). A quantidade e o PM do IR divergem da soma das carteiras, sem aviso. Com frações, o fiscal recalcula a fração sobre o agregado, e o gerencial a usa congelada, então o `LEILAO_FRACAO` vende contra custos diferentes.
- **Fechamento (apertar AD-14):**
  - O modo fiscal consome **as mesmas aplicações de evento** que o gerencial (as linhas ou a `event_applications` do ADV-1) e não reaplica a proporção.
  - Grupo congelado com posição nova na data-com gera aviso `EVENTO_CONGELADO_DIVERGENTE` em `ledger_notices`.
  - As frações do fiscal são a soma por CPF + corretora das frações do gerencial.
  - Um teste de propriedade garante que a quantidade fiscal por CPF + ativo = Σ quantidades gerenciais, em qualquer data.

### ADV-8 — ALTO — Expurgo por CPF fora da FR-2.14: desvincular perfil e backfill de inativos

- **Unidade A (CRUD de perfis e `AccountPurgeScheduler`, código atual mantido pela AD-21):** `UnlinkFamilyProfileUseCase` → `purgeProfileData`, e `purgeInactiveFamilyProfiles` → `purgeProfileData`. A AD-21 só manda as tabelas com `profile_id` entrarem no `purgeProfileData`. O protocolo de 7 passos (trava AD-25, incremento de `ledger_version`, `ledger_pending`) está escrito só para a FR-2.14 entre contas. O código atual trava `family_profiles FOR UPDATE` e não toca `user_ledger_state`.
- **Unidade B (motor, AD-13):** calcula sem trava e grava se `ledger_version` não mudou.
- **Incompatibilidade:**
  - Desvincular um CPF de uma conta não incrementa a versão. Um replay em curso grava de volta `position_intervals`/`realized_gains` daquele `profile_id`. Se há FK, a escrita falha e o replay aborta em laço até `FAILED`. Se não há, fica uma posição fantasma.
  - `wallet_quota_daily`/`wallet_monthly_summary`, que não têm `profile_id`, continuam somando o patrimônio do CPF removido, porque nenhuma pendência é gravada.
  - A chave do tombstone é ambígua. A AD-25 fala em "tombstone de CPF", e o `PurgedSubjectPort` grava por `profile_id`. Por CPF, bloquearia por 30 dias a conta em que esse CPF é `TITULAR` (que a AD-21 exclui do expurgo) e o recadastro legítimo (FR-2.15). Por `profile_id`, não protege a FR-2.14 contra um recadastro imediato.
- **Fechamento (apertar AD-21 e AD-25):**
  - **Todo** caminho que chama `purgeProfileData` (desvincular, backfill, FR-2.14) segue os passos 2, 4, 5 e 7: trava AD-25, apaga a projeção do perfil, incrementa `ledger_version`, grava pendência dos ativos do CPF com a menor data e publica o comando.
  - O tombstone é por `profile_id`. A FR-2.14 grava também um bloqueio por CPF (hash) que impede **recadastro** em contas não titulares durante o TTL, verificado só no cadastro de perfis.

### ADV-9 — ALTO — Data efetiva do evento na projeção × cotação bruta

- **Unidade A (replayer, AD-14):** "a data-com é a data canônica; o livro a guarda em `com_date`". O evento importado traz a data do extrato (crédito, até 5 dias úteis depois, ou 30 corridos no grupamento). Uma implementação literal muda a quantidade em `position_intervals` na data da linha.
- **Unidade B (cota, AD-10/AD-19):** patrimônio = intervalos × fechamento **bruto** de cada dia.
- **Incompatibilidade:** num desdobramento 1:4, se a quantidade quadruplica na data-com (fechamento ainda pré-split) ou só na data do crédito do Kinvo (dias depois da data-ex), o patrimônio e a TWR saltam 4× (ou caem ¾) nos dias entre a data da linha e a data-ex. A AD-14 só fixa **quando o automático materializa** (data-ex ≤ hoje), não a data em que a quantidade muda no intervalo. Para o importado casado, a data-ex do anúncio pareado nem é usada.
- **Fechamento (apertar AD-14):**
  - Todo evento muda quantidade e custo em `position_intervals` **na data-ex** (`B3CalendarPort`, primeiro dia útil após a data-com).
  - Para o importado ou manual casado em `ledger_matches`, vale a data-ex do anúncio pareado. Sem par, a data do extrato, com aviso.
  - O `com_date` continua sendo a data de elegibilidade (quem tinha posição).

### ADV-10 — ALTO — Push de evento corporativo para eventos históricos

- **Unidade A (motor):** pela AD-10 e pela AD-14, gera automáticos para todo anúncio elegível a partir do corte, e, em CPF sem corte, "não tem limite inferior". Publica `PosicoesRecalculadas` com a causa "evento corporativo aplicado pela agenda" sempre que cria uma linha de evento `AUTOMATICO`.
- **Unidade B (consumidor `api-push`, AD-20):** um push por usuário e anúncio raiz, sem janela de data.
- **Incompatibilidade:** um usuário só com lançamentos manuais registra uma compra de 2015 e recebe um push para cada desdobramento ou bonificação de 2015 até hoje. O mesmo acontece na primeira confirmação Kinvo (eventos entre corte − 5 du e hoje), na fusão de corretoras (que apaga e regera automáticos) e no desfazer + reimportar. A AD-20 dá janela ao push semanal, mas não ao de evento.
- **Fechamento (apertar AD-20):** o push de evento só sai quando:
  - a data-ex do anúncio está em [hoje − N dias úteis, hoje], com N declarado no Helm (sugestão: 5);
  - o automático foi criado por um comando de **agenda** (fan-out de `market-events`), não por replay de comando do usuário, importação ou fusão.

  A causa vem do tipo da pendência que originou o replay (nova coluna `cause` em `ledger_pending`, coalescida como conjunto), não do diff do motor.

### ADV-11 — MÉDIO — Escala do delta de custo do evento: `NUMERIC(19,4)` × `NUMERIC(24,8)`

- **Unidade A (esquema do livro, AD-15):** "valor monetário de um lançamento: `NUMERIC(19,4)`". A linha de evento é um lançamento.
- **Unidade B (motor, AD-14/AD-15):** o delta de custo vem do "custo total acumulado `NUMERIC(24,8)`", e o custo das frações é proporcional antes do arredondamento.
- **Incompatibilidade:** gravar o delta em 19,4 trunca, e o replay a partir de D (que lê a linha travada ou congelada) difere do replay do zero (em memória, 24,8). Isso viola "o estado persistido é igual ao estado em memória" e reprova o teste de propriedade justamente nos grupos congelados.
- **Fechamento (apertar AD-15):** deltas de custo e quantidade de evento (e `pending_fractions`) são `NUMERIC(24,8)`. O 19,4 vale só para valor de caixa (preço × quantidade de negociação, provento, taxas). A tabela de escalas lista coluna a coluna as de `ledger_entries`.

### ADV-12 — MÉDIO — Arredondamento de provento: três granularidades

- **Unidade A (motor):** gera uma linha `AUTOMATICO` por carteira + CPF + corretora (AD-9) e arredonda **cada linha** a centavos (AD-15: "valor monetário de um lançamento").
- **Unidade B (AD-15, primeira linha):** "provento **por combinação** = quantidade × valor por ação, arredondado a centavos uma única vez". A combinação é carteira + CPF + ativo, que soma corretoras.
- **Incompatibilidade:** a soma das linhas por corretora ≠ o arredondamento por combinação. E nenhuma das duas bate com o crédito real, que a corretora arredonda por CPF + corretora, somando carteiras. O pareamento "valor líquido mais próximo" da AD-14 e a deduplicação contra o Kinvo (ADV-4) passam a depender de qual regra a história escolheu.
- **Fechamento (apertar AD-15):**
  - o valor é calculado e arredondado **por CPF + corretora** (como a corretora credita) e rateado entre as carteiras pela quantidade, com a sobra de centavos na maior parte fracionária (mesma regra do evento);
  - comparações entre importado e automático usam tolerância de 1 centavo por carteira do grupo.

### ADV-13 — MÉDIO — Deduplicação entre fontes com `compareTo` sem normalização

- **Unidade A (parser B3):** preço com 2 casas.
- **Unidade B (parser Kinvo):** preço médio do extrato com mais casas, ou quantidade fracionária com outra escala. Ambos cumprem a AD-15 ("igualdade usa `compareTo`") e a AD-18 (mesma chave da FR-1.14 para todas as fontes).
- **Incompatibilidade:** 10,33 × 10,333333 não casam, então a mesma negociação vinda da B3 e do Kinvo entra duas vezes. O antigo #13 só trocou `equals` por `compareTo`.
- **Fechamento (apertar AD-15/AD-18):** a chave da FR-1.14 é calculada sobre valores **normalizados** por uma função única em `common`: preço arredondado a 2 casas `HALF_EVEN` (4 para ativos com tick menor, declarado por classe) e quantidade à escala da classe. Os parsers não comparam valores crus.

### ADV-14 — MÉDIO — Saldo mensal por dois caminhos e cota sem definição de fluxo

- **Unidade A (motor, AD-10):** grava o saldo em `wallet_monthly_summary`, usando o "último preço conhecido" na lacuna.
- **Unidade B (leitura histórica, AD-10):** "saldo mensal por ativo, CPF ou corretora sai de intervalos × fechamento do último dia útil do mês", calculado na leitura, sem regra declarada para a lacuna nem para a renda fixa.
- **Incompatibilidade:**
  - A soma do detalhamento por ativo ≠ o total da carteira, quando há cotação nova ainda em `COTACAO` pendente ou a regra de lacuna difere.
  - Pela FR-7.2, proventos contam como retorno e RF fica fora da TWR. Mas a AD-10 não define se provento é fluxo de saída, retorno acumulado no patrimônio ou nenhum dos dois, nem como a RF entra no patrimônio da cota. Duas histórias (cota e visão mensal) podem escolher diferente.
- **Fechamento (apertar AD-10):**
  - uma única função em `common` (`MonthlyValuation`) é usada pelo motor e pela leitura;
  - a leitura devolve `recalculating` como as demais;
  - a AD-10 fixa a convenção da cota: compra = entrada, venda = saída, provento = retorno (somado ao patrimônio do dia do pagamento, sem fluxo), amortização = saída de capital, RF fora do patrimônio da cota e dentro do saldo.

### ADV-15 — MÉDIO — Snapshot da IA: somado e por carteira ao mesmo tempo

- **Unidade A (`AiPortfolioSnapshotAssembler`, no `api`):** listado na AD-9 entre os leitores que "leem a projeção somando todas as carteiras".
- **Unidade B (`PortfolioSnapshotJpaAdapter`, no `valuation-service`, "valuation, IA"):** a AD-9 manda ler "por carteira", e a mesma linha da tabela diz que "só Cerrado, GPS e o snapshot da IA leem por carteira".
- **Incompatibilidade:** os dois montadores alimentam o mesmo diagnóstico (`tb_ai_diagnostic_cache`, chaveado por usuário) com escopos diferentes. O cache serve um diagnóstico do usuário inteiro para uma pergunta sobre uma carteira, ou o contrário.
- **Fechamento (apertar a tabela da AD-9):** escolher um escopo. Se for por carteira, o `wallet_id` entra na chave do cache e no evento `ai-diagnostic-requested`. Tirar o `AiPortfolioSnapshotAssembler` da linha "somando".

### ADV-16 — MÉDIO — Planos checados em lugares com regras diferentes

- **Unidade A (código herdado):** `FamilyProfileController` tem `@RequirePremium` no nível da classe. Usuário gratuito não lista, não cria e não desvincula perfis.
- **Unidade B (AD-22 + FR-2.9/FR-2.11 + AD-9):**
  - O gratuito tem um CPF (o titular).
  - O rebaixado continua vendo todas as carteiras, exclui lançamentos e desfaz importações.
  - Os filtros por CPF da FR-6.2 precisam listar perfis.
  - Os escritores assíncronos (`KafkaTradeExtractedConsumer`, sync Open Finance agendado) gravam `IMPORTADO` sem ação do usuário. A AD-22 diz "checados só na escrita, no `api`", sem dizer se vale para eles.
- **Incompatibilidade:**
  - O rebaixado não consegue listar nem desvincular o CPF de terceiro, o que tranca o caminho LGPD do dono da conta.
  - Um arquivo B3 enviado antes do rebaixamento e processado depois grava numa carteira somente leitura, ou é descartado sem registro, conforme a história.
  - A contagem de carteiras e CPFs não está entre as checagens que a AD-25 manda rodar **dentro** da trava, então duas criações simultâneas passam.
- **Fechamento (apertar AD-22):**
  - um único `PlanPolicyPort` em `common`, chamado dentro da transação AD-25 por **todo** escritor, inclusive os assíncronos (linha bloqueada vai para `import_session_rows` com motivo `PLANO`);
  - leitura e desvinculação de perfis não exigem plano, e `@RequirePremium` sai do `FamilyProfileController` (fica só na criação do segundo CPF, pela política);
  - o app só espelha a política (FR-2.10), sem regra própria.

### ADV-17 — MÉDIO — Ordem de travas: AD-21 × AD-25

- **Unidade A (expurgo FR-2.14, AD-21):** passo 1, "leitura travante em `family_profiles`"; passo 2, trava `user_ledger_state`.
- **Unidade B (todo escritor, AD-25):** "toda transação que grava dado de um usuário **começa** com `SELECT … user_ledger_state FOR UPDATE`". Depois, ao inserir em `ledger_entries` com FK para `family_profiles`, o InnoDB pega trava compartilhada no perfil.
- **Incompatibilidade:** as ordens são invertidas (perfil → estado × estado → perfil). Isso gera deadlock sistemático entre o expurgo e qualquer escrita da conta afetada. O retry em deadlock da AD-25 esconde o problema, mas a regra "começa com" é violada pela própria AD-21, e uma terceira unidade (o cadastro do titular, que escreve em `family_profiles`) não sabe qual ordem seguir.
- **Fechamento (apertar AD-25):** declarar a ordem global de travas: `user_ledger_state` (crescente por `user_id`) → `family_profiles` → demais. A AD-21 enumera as contas **sem** trava, trava os estados em ordem, reenumera com `FOR UPDATE` em `family_profiles` e repete se o conjunto mudou (o passo 3 já existe).

### ADV-18 — MÉDIO — Desfazer importação apaga lápides e linhas editadas

- **Unidade A (desfazer, AD-18):** "apaga as linhas `IMPORTADO` da sessão", sem exceção.
- **Unidade B (AD-11):** lápide = `IMPORTADO` excluído pelo usuário dentro da janela, "respeitada pelo motor como linha travada". `user_edited` marca a vontade do usuário (FR-4.8).
- **Incompatibilidade:** desfazer apaga a lápide. O motor então gera o automático que o usuário tinha excluído de propósito. Uma linha importada que o usuário moveu de carteira e corrigiu some sem aviso.
- **Fechamento (apertar AD-18):**
  - o desfazer apaga as lápides da sessão só se o automático correspondente também deve deixar de existir, isto é, se o corte recalculado o exclui;
  - senão converte a lápide em lápide órfã de sessão (`import_session_id` nulo, `origin` preservada);
  - linhas `user_edited` entram na prévia do desfazer e exigem confirmação explícita.

### ADV-19 — BAIXO — Duas origens no mesmo (ticker, data) de `market_price_daily`

- **Unidade A (fechamento diário via Brapi, AD-19):** grava a cotação corrente às 20h.
- **Unidade B (upload COTAHIST do mesmo dia, AD-19):** grava o fechamento oficial. O override de quarentena do admin é uma terceira origem.
- **Incompatibilidade:** a precedência não está definida. Uma reexecução do scheduler sobrescreve o oficial com o preço da Brapi, e o override pode não publicar `CotacoesAtualizadas`.
- **Fechamento:** coluna `source` com precedência COTAHIST > override > Brapi. O upsert só sobrescreve fonte de precedência menor ou igual. Toda gravação efetiva publica `CotacoesAtualizadas`.

### ADV-20 — BAIXO — `ledger_matches` escrita só pelo motor, mas apagada por deletes do `api`

- **Unidade A (desfazer importação e exclusão MANUAL no `api`):** apaga linhas do livro.
- **Unidade B (AD-14):** `ledger_matches` é "escrita só pelo motor", e o par é desfeito "quando uma das pontas deixa de existir".
- **Incompatibilidade:** com FK `ON DELETE CASCADE`, o `api` passa a escrever na tabela do motor. Sem cascade, o delete do `api` falha. Duas histórias escolhem diferente.
- **Fechamento:** declarar a FK com `ON DELETE CASCADE` como exceção explícita de dono (como já se fez para o expurgo), ou sem FK, com limpeza pelo motor.

### ADV-21 — BAIXO — Push com entrega no máximo uma vez

- **Unidade A (AD-20):** grava `push_dispatches` e envia ao FCM depois do commit.
- **Unidade B (retentativa do consumidor ou do job semanal):** a deduplicação bloqueia o reenvio.
- **Incompatibilidade:** se o FCM falha ou o pod cai entre o commit e o envio, o push se perde sem rastro. O job semanal interrompido no meio do laço só volta na sexta seguinte.
- **Fechamento:** `push_dispatches.status` ∈ {`PENDENTE`, `ENVIADO`, `FALHOU`}, com varredor ShedLock reenviando `PENDENTE` antigo. O job semanal processa só os usuários sem `push_dispatches` da semana, e é reexecutável no mesmo dia.

### ADV-22 — BAIXO — Correção de anúncio que empurra o pagamento para o futuro

- **Unidade A (motor, AD-14):** "o provento automático só materializa com data de pagamento ≤ hoje".
- **Unidade B (AD-17):** a correção atualiza o mesmo automático (mesma raiz), preservando o id.
- **Incompatibilidade:** não está dito se um automático já materializado, cuja data de pagamento foi corrigida para o futuro, é desmaterializado ou fica. O push semanal (AD-20) e a renda do mês podem já tê-lo contado.
- **Fechamento:** a regra de materialização é reavaliada a cada replay. Automático não travado com pagamento corrigido para o futuro é apagado e regerado na data nova. O item já notificado continua em `push_dispatch_items` e não reentra (chave pela raiz).

---

## Resumo por severidade

| Severidade | Furos |
| --- | --- |
| Crítico (1) | ADV-1 |
| Alto (9) | ADV-2, ADV-3, ADV-4, ADV-5, ADV-6, ADV-7, ADV-8, ADV-9, ADV-10 |
| Médio (8) | ADV-11, ADV-12, ADV-13, ADV-14, ADV-15, ADV-16, ADV-17, ADV-18 |
| Baixo (4) | ADV-19, ADV-20, ADV-21, ADV-22 |

**Ordem sugerida de fechamento:**

1. ADV-1 com ADV-7 e ADV-11: o modelo fato × aplicação do evento resolve os três.
2. ADV-2 e ADV-8: correção silenciosa e LGPD.
3. ADV-5 e ADV-9: identidade e datas que contaminam a TWR.
4. Depois, ADV-3, ADV-4, ADV-6 e ADV-10.

Os médios e baixos podem virar critérios de aceite nas histórias, desde que a cláusula do AD correspondente seja escrita antes do fatiamento.
