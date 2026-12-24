# Quarto recheck: redesenho do grupo de evento, da fração e da lápide (2026-12-08)

Alvo: `ARCHITECTURE-SPINE.md`. Foram revistos os bullets da AD-14 "Um fato aplicado por grupo de evento", "Fração de evento" e "Modos", a frase da união de ativos na AD-9 e a frase de unicidade na AD-17. A base são as decisões das últimas cinco entradas do `.memlog.md`. Fechamentos são conferidos contra `reviews/update-2026-12-08-recheck-3.md`. Achados novos são buscados **só no texto redesenhado** e conferidos contra:

- a AD-11;
- o restante da AD-14 (`ledger_matches`, supressão, corte e teste de propriedade fiscal);
- a deduplicação da AD-18;
- o push da AD-20;
- os requisitos do PRD FR-4.8 e FR-5.5..5.7.

## 1. Status

| Achado | Status | Evidência |
| --- | --- | --- |
| N3-0 Lápide × fiscal × `MANUAL` | CLOSED | AD-14: "Lápides não são fatos vivos: só impedem a geração de `AUTOMATICO` no grupo (AD-11) e nunca suprimem um `MANUAL` ou `IMPORTADO`". O modo fiscal usa "a mesma seleção de um fato vivo por grupo (lápides só suprimem automáticos, como no gerencial)". |
| N3-1 Chave de grupo sem forma canônica | CLOSED | AD-14: "o grupo é regra de seleção do replay, nunca chave persistida". A atribuição é determinística (anúncio raiz → janela de 30 dias → encadeamento por âncora e `id`). Resíduos de borda ficam em M4-1 e M4-2. |
| N2-1 `LEILAO_FRACAO` aponta para algo instável | CLOSED | AD-14: o leilão é feito "por CPF + corretora + ativo, sem carteira e sem referência a evento" e "consome, em ordem de data-ex (FIFO), as frações pendentes". |
| N2-7 União de ativos | CLOSED | AD-9: "o job por usuário reescreve `asset_id`, `origin_payment_key`, `root_announcement_id` e os pares de `ledger_matches`". A omissão de `origin_event_key` fica no M-4. |
| M-1 Janela de 5 dias úteis × crédito tardio de 30 dias | CLOSED | AD-14: o fato sem par entra no grupo do anúncio "cuja data-com fica em [âncora − 30 dias corridos, âncora] … (a mesma janela do crédito tardio)". |
| M-2 Leilão sem fato aplicado | CLOSED | AD-14: "Sem fração pendente, gera aviso `INCONSISTENTE` e não altera a posição". O efeito sobre o ganho fica no M4-3. |
| M-3 `SUBSTITUIDO` da união × unicidade | CLOSED | AD-17: a unicidade vale "só entre anúncios vigentes (coluna gerada nula em `SUBSTITUIDO` e `CANCELADO`)". |
| M-4 Etapa por usuário da união | **PARTIAL** | AD-9 reescreve "`asset_id`, `origin_payment_key`, `root_announcement_id` e os pares de `ledger_matches`", mas não `origin_event_key`, ao contrário da fusão de corretoras. Além disso, a AD-14 mantém "A única exceção é a fusão de corretoras (AD-9)" para a imutabilidade das chaves de origem. Detalhes no M4-4. |

Totais: 7 CLOSED, 1 PARTIAL, 0 OPEN.

## 2. Novos críticos e altos

Nenhum.

Verificações que não deram achado:

- **Fiscal × gerencial:** os dois modos selecionam o fato dentro de (CPF, corretora, ativo, tipo, proporção) com a mesma regra, aplicam por CPF + corretora e só depois agregam. Assim a quantidade fiscal por CPF + ativo é a soma das quantidades gerenciais, por construção.
- **AD-11 e FR-4.8:**
  - Um `IMPORTADO` excedente que o usuário exclui vira lápide e não derruba mais o `MANUAL` aplicado.
  - Um travado vence pela precedência, e o motor nunca o altera.
  - A lápide de um fato aplicado impede a regeração do automático, como a exclusão pretende.
- **FR-5.7:** dois casos foram conferidos para o importado sem par com crédito tardio.
  - Ele cai no grupo do anúncio pela âncora, ou o automático é bloqueado pela janela da data do extrato.
  - Quando as duas regras divergem (âncora = `com_date` declarada, bloqueio pela data do extrato), o resultado é sempre um único fato aplicado, às vezes com um aviso de duplicata a mais.
- **`AUTOMATICO` no grupo:** o fato automático não está em `ledger_matches`. Mesmo assim, ele entra no grupo do seu anúncio pelo ramo "sem par", porque a sua `com_date` é a data-com do anúncio, que cai na própria janela.
- **FR-5.5 e frações:**
  - `pending_fractions` usa a data-ex como valor derivado no replay e não guarda referência a uma linha apagável.
  - O consumo FIFO com data-ex ≤ data do leilão é resolvido pela mesma função no motor, no dry-run e no fiscal.
- **Unicidade da AD-17 só para anúncios vigentes:** é compatível com o `SUBSTITUIDO` da união e com a correção (o anúncio antigo passa a `SUBSTITUIDO`). No MySQL, várias linhas com a coluna gerada nula convivem num índice único.

## 3. Médios

- **M4-1: falta desempate entre anúncios na janela de 30 dias.** Pode haver mais de um anúncio de mesmo tipo e proporção com data-com em [âncora − 30, âncora], por exemplo duas bonificações de 10% no mesmo mês. A AD-14 não diz qual deles recebe o fato sem par, e implementações diferentes escolhem grupos diferentes. **Correção:** escolher o anúncio de data-com mais próxima da âncora e desempatar pelo `root_announcement_id`.
- **M4-2: o fato `MANUAL` não tem "data do extrato" e a janela de 30 dias é assimétrica.** O casamento usa a "data do extrato", que um `MANUAL` não tem.
  - Se o usuário declara uma `com_date` um dia antes da data-com do anúncio, o fato não pareia. Ele também não entra no grupo do anúncio, porque a janela [âncora − 30, âncora] exclui anúncios posteriores à âncora.
  - Resultado: o `MANUAL` e o `AUTOMATICO` são aplicados, e a proporção entra duas vezes.
  - **Correção:** fixar que o `MANUAL` usa a `com_date` declarada no lugar da data do extrato, e aceitar no grupo um anúncio com data-com em [âncora − 30, âncora + 5 dias úteis B3].
- **M4-3: a quantidade consumida pelo leilão e o caso sem fração não estão definidos.** O `LEILAO_FRACAO` consome "as frações pendentes … com data-ex ≤ data do leilão", e o texto não diz se consome todas ou só a mais antiga.
  - Com frações de dois eventos pendentes, as implementações divergem no custo e no ganho.
  - Sem fração pendente, o valor recebido não vira ganho em lugar nenhum, e o IR perde a receita.
  - **Correção:** o leilão consome só as frações da data-ex mais antiga, ou declara a quantidade. Sem fração, o valor recebido vira ganho com custo zero, com o aviso `INCONSISTENTE`.
- **M4-4: a união não reescreve `origin_event_key`, e a AD-14 não lista a união como exceção à imutabilidade.**
  - Um provento `AUTOMATICO` travado do ativo absorvido fica com `origin_event_key` desatualizada.
  - A supressão da AD-14 ("por `origin_event_key` igual … ou par em `ledger_matches`") deixa passar o automático da raiz sobrevivente. Só a regra da AD-11, que também cita `origin_payment_key`, o barra.
  - **Correção:** incluir `origin_event_key` na reescrita da AD-9 e citar a união de ativos ao lado da fusão de corretoras na exceção da AD-14.
- **M4-5: o push da AD-20 não exige que o automático seja o fato aplicado.** Quando o grupo já tem um `MANUAL` ou `IMPORTADO` aplicado, o automático nasce excedente e a posição não muda. Mesmo assim, a causa `AGENDA` dispara o push "posição ajustada" (FR-5.8). **Correção:** só enviar o push quando o fato automático do anúncio raiz é o fato vivo aplicado no grupo.
- **M4-6: não está definido se a lápide conta na multiplicidade da deduplicação da AD-18.** Antes, a lápide suprimia o grupo inteiro. Agora ela não suprime mais um `IMPORTADO`. Se ela não conta na multiplicidade da chave de fato de evento, reimportar o mesmo extrato Kinvo reinsere o fato excluído, e ele volta a ser aplicado, o que desfaz a exclusão do usuário (contraria o "Prevents" da AD-11). **Correção:** na AD-18, lápides contam como linhas existentes na multiplicidade.
