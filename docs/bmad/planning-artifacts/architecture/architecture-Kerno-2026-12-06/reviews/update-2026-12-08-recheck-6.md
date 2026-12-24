# Recheck 6 — Correções de N5-1, N5-2, N5-3 e do resíduo da FR-5.7 (2026-12-08)

Escopo restrito ao texto alterado (últimos 4 registros do `.memlog.md` da spine):
- `ARCHITECTURE-SPINE.md`, AD-14: "Divergência com a corretora", "Mover lançamentos entre carteiras" e "Fração de evento" (`LEILAO_FRACAO` e `CONSOLIDACAO_FRACAO`);
- `ARCHITECTURE-SPINE.md`, AD-18: chave de dedup de fatos;
- `prd.md`: FR-5.5 e FR-5.7.

Regra de produto verificada: todo lançamento pertence a uma carteira e a um CPF, sem divisão entre carteiras. O texto alterado a respeita: leilão e consolidação são lançamentos de uma carteira só, e as cópias de fatos são linhas próprias da carteira de destino.

## 1. Status

| Item | Status | Evidência |
| --- | --- | --- |
| N5-1 (mover perde eventos) | **FECHADO** | AD-14: "o `api` copia para a carteira de destino, na mesma transação, os fatos de evento vivos `MANUAL`/`IMPORTADO`…". Restam médios: M6-1, M6-2, M6-3, M6-6. |
| N5-2 (`FRACAO_DIVERGENTE` indefinido) | **FECHADO** | AD-14: "`subject_key` = CPF + corretora + ativo + anúncio raiz, que some quando a igualdade volta. O ajuste é um lançamento `CONSOLIDACAO_FRACAO`". Resta o médio M6-4. |
| N5-3 (leilão único × fração por carteira) | **FECHADO** | AD-14: "consomem … as frações pendentes do **mesmo CPF + corretora + ativo em todas as carteiras** … trazendo o custo delas para a carteira do lançamento". |
| Resíduo FR-5.7 | **FECHADO** | PRD FR-5.7: "impede o automático equivalente na mesma carteira + CPF + corretora e gera um aviso". |

## 2. Novos críticos e altos

**Nenhum.**

Verificações feitas no texto alterado:

- **AD-10 e AD-11 (quem escreve o quê):**
  - as cópias são `MANUAL`/`IMPORTADO` escritas pelo `api`;
  - `pending_fractions` e `FRACAO_DIVERGENTE` são escritos só pelo motor;
  - os `AUTOMATICO` são regenerados pelo replay.

  Não há dois escritores para a mesma linha. A unidade de replay (usuário, ativo, todas as carteiras) cobre a transferência de custo entre carteiras.
- **Teste de propriedade fiscal:** a transferência de custo acontece só dentro do mesmo CPF, então a quantidade e o custo por CPF + ativo se conservam. A igualdade fiscal = Σ gerencial continua válida.
- **Dry-run:** leilão e consolidação são lançamentos do livro, processados pelo mesmo `CombinationReplayer` sobre todas as carteiras do ativo. Não há regra própria.
- **AD-21 (expurgo):** o consumo de frações está restrito ao mesmo CPF. Expurgar um CPF apaga, juntos, as frações, os leilões e as consolidações desse CPF em todas as carteiras. Não sobra custo de um CPF expurgado preso em outro CPF.
- **AD-25:** a cópia de fatos e o consumo de frações ficam dentro de um único usuário, sob a mesma trava.
- **FR-2.12:** a venda da posição real depois de um evento com divergência continua bloqueada até a consolidação. É o comportamento esperado e o aviso orienta o usuário.

## 3. Médios

- **M6-1:** o critério da cópia usa "`com_date` ≥ a menor `trade_date` movida", mas o fato `IMPORTADO` sem `com_date` usa a data do extrato como âncora (AD-14 e AD-18). Escreva "`com_date` ou, sem ela, a data do extrato".
- **M6-2:** a cópia de um `IMPORTADO` não diz se herda a sessão de importação. Se não herdar, desfazer a sessão (AD-18) apaga o original e deixa a cópia órfã aplicada no destino. Se herdar, a cópia some junto. Fixe uma das duas.
- **M6-3:** a cópia ignora lápides e automáticos travados da origem.
  - O destino pode regerar o automático de um evento que o usuário excluiu na origem.
  - Um automático editado (travado) na origem não chega ao destino quando a data-com está antes do corte − 5 dias úteis B3.

  Defina se lápides e travados também são copiados.
- **M6-4:** a condição do `FRACAO_DIVERGENTE` soma as "consolidações lançadas", mas uma consolidação consome frações FIFO de vários eventos e não guarda anúncio raiz. Falta a regra que atribui uma consolidação ao `subject_key` de um anúncio: por data-ex das frações consumidas? Sem ela, duas implementações apagam o aviso em momentos diferentes.
- **M6-5:** não está escrito que `LEILAO_FRACAO` não reduz a quantidade inteira em `position_intervals` nem passa pela pré-validação de venda da FR-2.12 (AD-14). Uma história pode reprovar com 422 o leilão de uma fração que já saiu da posição.
- **M6-6:** mover lançamentos e voltar com eles cria uma segunda cópia na origem. O grupo evita a aplicação dupla, mas gera aviso de duplicata a cada ida e volta. Defina que não se copia quando o destino já tem um fato vivo do mesmo grupo.
- **M6-7:** o PRD não acompanha a regra nova:
  - a FR-5.6 ainda diz "na carteira de origem", quando o certo é a carteira atribuída pela FR-1.4 (resíduo de M5-6);
  - a FR-6.3 e a FR-6.8 não citam a cópia dos eventos ao mover lançamentos, um comportamento que o usuário vê.
