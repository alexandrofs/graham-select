# Terceiro recheck — correções N2-0, N2-1, N2-5 e N2-7 (2026-12-08)

Alvo: `ARCHITECTURE-SPINE.md`, AD-9 (ativo, união) e AD-14 (grupo de evento, fração/`LEILAO_FRACAO`, contrato do dry-run), contra as decisões N2-0, N2-1, N2-5 e N2-7 no fim do `.memlog.md`. Escopo estreito: fechamento desses quatro achados e incompatibilidades novas **só no texto alterado**, conferidas contra AD-11 (dono, lápide), chaves da AD-14 e `ledger_matches`, unicidade de anúncio da AD-17, teste de propriedade fiscal e PRD (FR-4.8, FR-5.5..5.7). Médios anteriores (N2-2, N2-3, N2-4, N2-6, NR-13) não são repetidos.

## 1. Status

| Achado | Status | Evidência |
| --- | --- | --- |
| N2-0 Dois espaços de chave | CLOSED | AD-14: "um fato pareado entra no grupo do seu anúncio, e um fato sem par entra no grupo cuja data-ex cai nessa distância. O replayer aplica **um único fato por grupo**". O caso "importado casado + manual igual" cai no mesmo grupo. Resíduo de janela no M-1. |
| N2-1 `LEILAO_FRACAO` aponta para linha apagável | **PARTIAL** | AD-14: "guarda a chave do grupo de evento como valor (sem FK, porque fatos podem ser apagados, substituídos ou excedentes …)". A FK e o id da linha saíram, mas a "chave do grupo" não tem forma canônica, e o grupo é definido por distância, não por chave (N3-1). |
| N2-5 Dry-run fora do gerador | CLOSED | AD-14: "chamando **a mesma função de geração do motor** em `common` (corte da migração, janelas, data-ex ≤ hoje, grupo de evento e supressão), nunca uma regra própria". |
| N2-7 União de ativos sem tabelas globais | **PARTIAL** | AD-9: "a união também funde `dividend_announcements` (o duplicado pela chave natural vira `SUBSTITUIDO`, apontando para a raiz sobrevivente), a presença por fonte e `market_price_daily`". A etapa global fechou. A etapa por usuário não diz o que reescreve (`asset_id`, `origin_payment_key`, `root_announcement_id`, `ledger_matches`), ver M-4. |

Totais: 2 CLOSED, 2 PARTIAL, 0 OPEN.

## 2. Novos achados

### N3-0 — ALTO — A lápide que "suprime o grupo" contradiz o modo fiscal que "ignora lápides"

- **Unidade A (AD-14, grupo):** "precedência lápide ou travado > `MANUAL` > `IMPORTADO` > `AUTOMATICO` …; uma lápide ocupa o lugar e suprime o grupo inteiro."
- **Unidade B (AD-14, modo fiscal):** "segue o contrato do dry-run acima e ignora lápides".
- **Incompatibilidade:**
  - Lida ao pé da letra, a regra fiscal filtra as lápides antes de agrupar. No grupo {lápide, `MANUAL`}, o fiscal aplica o manual e o gerencial não aplica nada. A quantidade fiscal por CPF + ativo deixa de ser Σ gerencial, e o teste de propriedade quebra sem dizer qual lado está certo.
  - Composição com a AD-11: o aviso de duplicata do grupo leva o usuário a excluir o fato excedente. Se o excedente é um `IMPORTADO` dentro da janela de geração, a exclusão vira lápide (AD-11), e a lápide suprime também o `MANUAL` que estava sendo aplicado. O evento some da posição, e a lápide fica oculta em toda leitura, então o usuário não vê a causa (contraria FR-5.6 e FR-4.12).
- **Correção mínima (AD-14):** trocar "ignora lápides" por "trata lápides como o gerencial (participam do grupo e não geram movimento)". Fixar que a lápide só suprime o grupo quando é a lápide do fato que **estava sendo aplicado**. A lápide de um fato excedente só remove aquele fato. Cobrir os dois casos no teste de propriedade.

### N3-1 — ALTO — A "chave do grupo de evento" não é chave: o `api` grava e o motor resolve sem forma comum

- **Unidade A (AD-14, `api`):** `LEILAO_FRACAO` "guarda a chave do grupo de evento como valor".
- **Unidade B (AD-14, motor):** `pending_fractions` usa a mesma chave, e o grupo é "(CPF, corretora, `asset_id`, tipo, proporção) com data-ex efetiva a até 5 dias úteis B3 de distância", ou seja, uma relação de distância sem âncora.
- **Incompatibilidade:**
  - A chave não tem expressão canônica. Uma implementação do `api` grava `root_announcement_id` (que não existe em grupo sem par). Outra grava a data-ex do fato aplicado. O motor resolve por outra forma, e o leilão cai no ramo "sem fato aplicado → venda ao PM com `INCONSISTENTE`".
  - Mesmo com uma forma fixada, a data-ex que identifica o grupo muda quando muda o fato vencedor. Um `MANUAL` lançado depois, com `com_date` 3 dias úteis antes, vence o `IMPORTADO`. A chave gravada no leilão deixa de bater, embora o grupo ainda tenha fato aplicado.
  - A distância não é transitiva. Com fatos em d, d+4 e d+8 (dias úteis), a agregação encadeada forma um grupo, e a ancorada forma dois. Fato aplicado, frações e leilão divergem entre implementações.
- **Correção mínima (AD-14):** dar ao grupo uma âncora determinística, por exemplo o anúncio raiz quando houver par e, sem par, a data-ex do fato de menor `id` entre os não lápide. A atribuição de um fato sem par é ao grupo de âncora mais próxima, com desempate pela âncora mais antiga, sem encadeamento. A chave fica numa função única em `common`, usada pelo motor, pelo `api` (leilão) e pelo dry-run. O leilão é resolvido pela âncora atual do grupo que contém a chave gravada, e não por igualdade literal.

## 3. Médios

- **M-1 — Janela do grupo (5 dias úteis) × bloqueio de crédito tardio (30 dias corridos).** Um `IMPORTADO` Kinvo de grupamento creditado 15 dias depois fica sem par e com data-ex = data do extrato. Ele bloqueia o automático, mas um `MANUAL` do mesmo evento pareado com o anúncio cai em outro grupo, e os dois se aplicam (proporção aplicada duas vezes). A AD-14 chama esse caso de "comum em grupamento com leilão". **Correção:** um fato sem par dentro da janela de bloqueio de 30 dias de um anúncio entra no grupo desse anúncio.
- **M-2 — Leilão sem fato aplicado vira "venda ao PM da combinação", mas o leilão não tem carteira.** O `wallet_id` é nulo, e a combinação é carteira + CPF + ativo, então duas implementações rateiam de jeitos diferentes ou falham. **Correção:** ratear pela quantidade de cada carteira no CPF + corretora na data do leilão, com a mesma regra de sobra das `event_applications`.
- **M-3 — `SUBSTITUIDO` da união colide com a unicidade da AD-17.** Se o duplicado é reapontado para o `asset_id` sobrevivente, ele viola (`asset_id`, data-com, tipo, data de pagamento, taxa) e (`asset_id`, data-com, tipo, proporção), porque a unicidade não exclui status. Se não é reapontado, o texto não diz. **Correção:** o duplicado mantém o `asset_id` absorvido, ou a unicidade passa a valer só para status ativo.
- **M-4 — A etapa por usuário da união não reescreve `root_announcement_id` nem `ledger_matches`.** Um `IMPORTADO` pareado com a raiz absorvida mantém o par, porque a ponta (`SUBSTITUIDO`) ainda existe. A raiz sobrevivente fica "elegível enquanto não tiver par" e gera automático, o que dá provento em dobro: a supressão por `origin_payment_key` só vale contra linha travada. A falta de `asset_id` e `origin_payment_key` explícitos (N2-7 original) também continua. **Correção:** a etapa por usuário reescreve `asset_id`, `origin_payment_key`, `root_announcement_id`/`origin_event_key` e os pares de `ledger_matches` para a raiz sobrevivente, como a fusão faz com a corretora.

## 4. Verificações sem achado

- **Dry-run × motor (N2-5):** com a mesma função de geração, um importado ainda não pareado na prévia (o dry-run não pareia) e o automático simulado caem no mesmo grupo (≤ 5 dias úteis) ou o automático é bloqueado pela janela de 30 dias. Não há dupla aplicação na prévia.
- **Fusão de corretoras × grupo:** depois da reescrita de `broker_id`, os fatos das duas corretoras caem no mesmo grupo e um só se aplica, como a AD-9 afirma. A reescrita da corretora na chave do leilão fica coerente, salvo o N3-1.
- **AD-11 (dono):** `pending_fractions` e o rateio do leilão em `event_applications` continuam só do motor. O `LEILAO_FRACAO` continua do `api`, sem FK, e o motor não apaga linha do `api`.
- **Fato travado de anúncio absorvido × automático do sobrevivente (eventos):** caem no mesmo grupo e o travado vence. Para eventos, a falta de reescrita de `origin_event_key` é coberta pela invariante do grupo, e o problema fica só em proventos (M-4).
- **FR-4.8:** precedência "travado > …" mantém o lançamento travado como o aplicado e nunca cria automático contra ele. Compatível.
