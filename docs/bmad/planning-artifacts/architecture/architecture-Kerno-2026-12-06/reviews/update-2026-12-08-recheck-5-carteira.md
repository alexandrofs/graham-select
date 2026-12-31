# Recheck 5 — Evento corporativo por carteira (2026-12-08)

Escopo: a decisão do Alex de 2026-12-08 (último registro dos dois `.memlog.md`). Todo lançamento pertence a uma carteira e a um CPF. O evento corporativo vira um fato por carteira + CPF + corretora, guarda só a proporção e se aplica à posição daquela combinação. Frações e `LEILAO_FRACAO` passam a ser por carteira, e o aviso `FRACAO_DIVERGENTE` é novo.

Arquivos verificados: `ARCHITECTURE-SPINE.md` (AD-9, AD-10, AD-11, AD-14, AD-17, AD-18, AD-20, AD-21, AD-22, mapa de capacidades e ERD) e `prd.md` (glossário, UJ, FR-1.4, FR-1.14, FR-2.2, FR-2.11, FR-4.3, FR-4.9, FR-5.2, FR-5.5 a FR-5.7, FR-6.3 e FR-6.8).

## 1. Resíduos

- **PRD FR-5.7:** o casamento ("corresponde ao anúncio do mesmo ativo, tipo e proporção…") e o bloqueio ("impede o automático equivalente") não dizem "na mesma carteira + CPF + corretora". A AD-14 diz. Um leitor do PRD pode fazer o casamento no nível do CPF + corretora. **Médio.**

Nenhum outro resíduo. Não sobra rateio entre carteiras, fato sem carteira nem chave de evento sem carteira em: AD-9 (regra, fusão e união), AD-10, AD-11, AD-14, AD-17 (fan-out), AD-18 (dedup), AD-20 (push e itens), AD-21 (`pending_fractions` e `event_applications` com `profile_id`), AD-22, mapa de capacidades e ERD. O glossário, a UJ (passo 2) e as FR-4.3, 4.9, 5.2, 5.5 e 5.6 estão coerentes com a decisão.

## 2. Novos críticos e altos

### N5-1 — Mover lançamentos entre carteiras deixa o lote movido sem os eventos históricos — **alto**

A FR-6.3 e a FR-6.8 permitem mudar de carteira uma compra ou um lote de lançamentos. Os fatos de evento importados e manuais ficam na carteira original, porque cada fato pertence a uma carteira só e não há rateio.

Exemplo: compras de 2019 movidas da carteira A para B, e um desdobramento de 2021 importado do Kinvo em A.
- B fica sem o desdobramento, e o automático não o cobre, porque a data-com está antes do corte − 5 dias úteis.
- A aplica o desdobramento a uma posição menor.

No modelo anterior isso se corrigia sozinho. Agora duas histórias de F6 que seguem a spine produzem quantidades diferentes da corretora sem nenhum aviso: a `FRACAO_DIVERGENTE` só compara arredondamentos, não um fato que falta.

**Correção:** uma regra explícita. Opções:
- ao mover lançamentos de (carteira, CPF, corretora, ativo), o `api` copia (ou oferece copiar) para a carteira de destino os fatos de evento vivos com data-ex posterior à data do lote movido; ou
- o motor gera um aviso `EVENTO_AUSENTE` quando uma combinação tem posição na data-ex de um fato que existe em outra carteira do mesmo CPF + corretora, mas não nela.

O mesmo vale para a edição do próprio fato (FR-6.3), que o tira da carteira de origem.

### N5-2 — `FRACAO_DIVERGENTE`: cálculo, chave, resolução e lançamento de ajuste indefinidos — **alto**

A AD-14 diz só "a soma das quantidades inteiras por carteira difere do cálculo sobre o total". Duas implementações conformes divergem em quatro pontos:

- **Que fatos são o "mesmo evento" entre carteiras.** O grupo de evento é definido só dentro da carteira. Entre carteiras não há chave: um `IMPORTADO` sem par em A (com âncora na data do extrato) e um `AUTOMATICO` em B (anúncio raiz) podem ou não ser comparados. Também não se diz se uma carteira com lápide ou sem fato entra no total.
- **Chave do aviso.** Falta o `subject_key` em `ledger_notices` (anúncio raiz ou grupo + CPF + corretora + ativo?). Sem ele, cada história de motor faz upsert de um jeito, e a regra "apaga os avisos que deixaram de valer" da AD-11 não fica determinística.
- **Quando o aviso some.** A condição compara cálculos do evento, não a posição. O lançamento manual de ajuste que o próprio aviso pede não a desliga, então o aviso só some quando o usuário o resolve. Isso não está escrito, e uma história pode recalcular a condição sobre a posição depois do ajuste.
- **O que é o "lançamento manual" de ajuste.** Nenhum tipo é definido: compra a custo zero, ajuste de quantidade ou consumo de `pending_fractions`. Se for uma compra a custo zero, o custo das frações fica preso em `pending_fractions` para sempre, o PM gerencial e o fiscal (IR, AD-14 modo fiscal) ficam subavaliados, e a fração continua pendente.

Consequência direta: depois de um evento com divergência, uma venda de toda a posição real (B3, Open Finance ou Kinvo histórico) fica uma ação acima da posição da carteira. Ela é reprovada com 422 ou vai para o relatório de não importadas (FR-2.12) até o ajuste ser feito.

**Correção:** definir:
- a chave de comparação: o anúncio raiz, ou a mesma regra de janela da âncora aplicada no nível do CPF + corretora;
- o `subject_key`;
- um tipo de lançamento `AJUSTE_FRACAO` (carteira + CPF + corretora + ativo + data-ex) que soma a ação inteira e consome FIFO o custo das `pending_fractions` daquele CPF + corretora;
- o aviso deixa de valer quando as quantidades inteiras somadas mais os ajustes igualam o cálculo sobre o total.

### N5-3 — O leilão da corretora é um único crédito por CPF + corretora, mas a fração pendente é por carteira — **alto**

A corretora leiloa a sobra do total. Exemplo: A tem 0,5 e B tem 0,7. A corretora entrega 1 ação e leiloa 0,2. Na spine, o `LEILAO_FRACAO` é lançado numa carteira e consome só as frações dela.

- Lançar 0,2 em A deixa 0,3 pendente em A e 0,7 em B para sempre.
- Dividir o crédito à mão exige que o usuário saiba quanto cabe a cada carteira, e qualquer divisão diferente da do Kerno gera `INCONSISTENTE` com ganho a custo zero.

Duas implementações (pedir a carteira × pedir a divisão) e duas atitudes do usuário dão PM e ganho de capital diferentes. Isso afeta o IR, porque o modo fiscal soma os ganhos das carteiras.

**Correção:**
- o `LEILAO_FRACAO` é lançado por CPF + corretora + ativo e o motor reparte o consumo FIFO entre as carteiras, sem dividir a linha: uma linha por carteira gerada pelo `api`, na proporção das frações pendentes; ou
- deixar explícito que o usuário lança uma linha por carteira, com a quantidade que o Kerno mostra como pendente, e que a sobra fica para o `AJUSTE_FRACAO` da N5-2.

## 3. Médios

- **M5-1:** a chave de dedup de fatos de evento da AD-18 inclui `com_date`, mas o fato importado não traz data-com (AD-14 usa a data do extrato como âncora). Defina a chave como (carteira, CPF, corretora, ativo, tipo, proporção, `com_date` ou data do extrato).
- **M5-2:** a chave de dedup de negociações da FR-1.14 não tem carteira, mas a de fatos tem. Reimportar o mesmo extrato do Kinvo com outra atribuição (FR-1.4) ignora as compras (ficam em A) e insere os fatos em B. Fatos órfãos em B bloqueiam ou duplicam o automático de B se B depois tiver posição. Alinhe as duas chaves, ou exclua a carteira da chave de fatos.
- **M5-3:** a RB-8 (carteira das linhas B3 e Open Finance) ficou mais grave. Com fato por carteira, uma venda B3 gravada numa carteira diferente da dos eventos importados quebra a posição das duas. Defina a carteira de destino (escolhida no upload ou guardada na conexão Open Finance).
- **M5-4:** o par em `ledger_matches` "suprime a `event_key` nessa carteira + CPF + corretora". Não se diz se vale a carteira do fato no momento do pareamento ou a atual depois da edição (FR-6.3). Mover o fato pareado pode regerar o automático na carteira de origem e aplicar o evento duas vezes no CPF.
- **M5-5:** a AD-14 aceita venda com `INCONSISTENTE` quando a corretora não tem a quantidade, o que deixa a dimensão corretora negativa dentro de uma carteira. "Posição no fim da data-com" não diz se é > 0 nem como aplicar a proporção sobre uma quantidade negativa. Por carteira, isso deixa de se compensar entre carteiras, como acontecia no modelo agregado.
- **M5-6:** "carteira de origem da importação" (AD-14, FR-5.6) é ambíguo: pode ser a carteira do Kinvo ou a carteira do Kerno atribuída pela FR-1.4 (sessão, corretora, ativo). Escreva "a carteira atribuída à linha pela FR-1.4".
- **M5-7:** o teste de propriedade do modo fiscal (fiscal = Σ gerencial) continua válido, mas não detecta a divergência com a corretora. Acrescente um vetor de teste com o mesmo CPF + corretora em duas carteiras e frações que somam ≥ 1, para fixar o aviso e o ajuste da N5-2.
- **M5-8:** a FR-5.7 no PRD não tem o qualificador de carteira (resíduo da seção 1).
