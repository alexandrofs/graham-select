---
title: "Revisão adversarial — PRD Kerno: Gestão Operacional de Carteiras"
created: 2026-12-05
reviewed: ./prd.md
also-read: [./addendum.md, ./.memlog.md]
stakes: launch
---

# Revisão adversarial — PRD Kerno: Gestão Operacional de Carteiras

## Veredito

**Não está pronto para arquitetura.** A narrativa e o escopo estão bons, mas o núcleo financeiro (corte de migração, recálculo × origem, rateio carteira+CPF, frações e eventos importados) tem contradições internas que dois engenheiros implementariam de forma diferente — e ambos errariam o patrimônio ou o ganho de capital, exatamente o que a UJ-1 diz que faz o Kerno perder o usuário. A base legal LGPD do CPF de terceiro adulto está como "questão em aberto", mas a FR-2.5 já a declara como requisito.

| Severidade | Qtde |
|---|---|
| Crítica | 6 |
| Alta | 9 |
| Média | 9 |
| Baixa | 4 |
| **Total** | **28** |

---

## Críticas

### C1 — Corte de migração (FR-4.5 × FR-1.9 × FR-4.6 × FR-4.7) é contraditório e cria um buraco de proventos

- FR-1.9: "A data da importação passa a ser o corte da migração". FR-4.5: a rotina "só gera proventos com data-com posterior à data da migração".
- **Buraco:** um provento com data-com *antes* do corte e pagamento *depois* (ex.: data-com 20/11, importação 05/12, pagamento 15/12) não está no extrato do Kinvo (o Kinvo lança na data de pagamento) e também não é gerado pela rotina. O usuário perde o provento — logo no primeiro mês, que é quando ele está conferindo.
- **Defasagem exportação × importação:** o extrato foi exportado no dia X e importado no dia Y > X. Tudo entre X e Y (compras, proventos) fica fora dos dois mundos.
- **Granularidade indefinida:** o corte é do usuário, da carteira, do CPF ou da sessão? Roberto importa o CPF dele hoje e o da esposa daqui a três meses — qual corte vale para o CPF da esposa?
- **Quem não migrou:** FR-4.5 só fala de "quem migrou". Um usuário que lança à mão uma compra de 2015 recebe 10 anos de proventos automáticos retroativos? FR-4.6 ("apaga e recria … a partir da data alterada") diz que sim; FR-4.5 é silente.
- **FR-4.7 contradiz FR-4.5:** FR-4.7 manda o recálculo substituir o importado quando a agenda tem o evento. Mas importados são, por definição, anteriores ao corte, onde FR-4.5 proíbe gerar automáticos. Qual vence?
- **Desfazer importação (FR-1.11)** não diz se o corte é revertido.

**Correção:** definir o corte **por CPF** (ou por combinação carteira+CPF) como "data do último movimento do extrato" (não a data do upload); a rotina gera automáticos para todo evento com **data de pagamento** > corte cuja data-com ≤ corte ainda não esteja no importado (fechar o buraco); para usuários sem importação, definir explicitamente o comportamento retroativo (gerar ou não, e até quando); declarar que antes do corte o recálculo **nunca** cria automáticos e que FR-4.7 só vale depois do corte (ou remover FR-4.7); FR-1.11 recalcula o corte a partir das sessões remanescentes.

### C2 — Recálculo × origem: edições do usuário são apagadas ou duplicadas (FR-4.6, 4.7, 4.8, 4.9, 4.12, 6.3, 6.5)

- **Importado editado é sobrescrito:** FR-6.3 permite editar "qualquer campo"; FR-4.8 só congela **automático** editado. Um importado editado continua "importado", e FR-4.7 o substitui pelo automático da agenda no próximo recálculo — a correção da UJ-3 some silenciosamente.
- **Automático editado vira duplicata:** FR-4.8 o transforma em manual. No próximo recálculo (FR-4.6 "apaga e recria"), a rotina recria o automático do mesmo evento. FR-4.9 só proíbe dois **automáticos ou importados**; FR-4.12 só avisa se o manual tiver "mesma … data de pagamento". Se o usuário editou justamente a data (ou o CPF/carteira), não há match: manual + automático = duplicata, violando a métrica "zero".
- **Manual congelado fica obsoleto:** se Roberto edita um provento automático (vira manual) e depois corrige a compra que o originou, o recálculo não toca no manual — o valor fica errado para sempre, sem aviso.
- **"Mesmo evento" não tem chave:** FR-4.9 fala de "mesmo … evento", mas importados do Kinvo não têm identificador de evento da agenda.

**Correção:** todo provento/evento gerado ou importado guarda `event_key` (ativo + tipo + data-com + valor/proporção da fonte) que **sobrevive à edição**; edição muda a origem para "manual (editado de automático/importado)" e o recálculo nunca recria um lançamento cuja `event_key` já exista para a combinação, em qualquer origem; quando o lançamento-base de um manual editado muda, o Kerno gera aviso "provento editado pode estar desatualizado"; FR-4.12 casa por `event_key` ou por janela de data (± N dias úteis) e valor, não por data exata.

### C3 — Rateio por carteira+CPF: venda, posição negativa e preço médio fiscal (FR-2.2, 2.4, 4.3, 5.2, 4.11, NFR-3)

- **Venda de ativo em várias carteiras/CPFs:** FR-2.2 exige que a venda pertença a uma carteira e um CPF. Nada impede vender 100 cotas na carteira A quando ela tem 30 (o resto está na B). Resultado: posição −70 em A, e o rateio de FR-4.3 gera **provento negativo** em A. O PRD não exige validação nem define comportamento.
- **Preço médio por carteira × por CPF:** FR-4.11 e FR-5.3 ajustam "o preço médio do ativo" — de quê? Para o IR (ganho de capital), o preço médio é **por CPF, somando todas as corretoras/carteiras**. Se o Kerno calcula PM por carteira, o ganho de capital mostrado diverge do fiscal; se calcula por CPF, a carteira não tem PM próprio. NFR-3 exige "ganho de capital … correto" sem dizer qual.
- **Data-com × liquidação:** "posição no fim da data-com" depende de a compra estar registrada pela **data do pregão** (não da liquidação D+2). O extrato Kinvo traz qual data? Se for liquidação, todo provento de compra na véspera da data-com é rateado errado.
- **Arredondamento:** o broker paga por CPF; o rateio em várias carteiras gera centavos de diferença. Quem fica com o resíduo?

**Correção:** proibir (ou bloquear com aviso explícito) venda acima da posição da combinação carteira+CPF na data, inclusive em importação e em edição em lote (FR-6.8); declarar dois PMs — **PM da carteira** (para desempenho/aporte) e **PM fiscal por CPF** (para ganho de capital) — e qual cada tela mostra; exigir que trades usem data de negociação; regra de rateio com arredondamento ao centavo e resíduo atribuído à combinação de maior quantidade, com soma = valor por CPF; casos de teste obrigatórios em NFR-3.

### C4 — Frações em eventos corporativos: por combinação ou por CPF? (FR-5.2, 5.3, 5.5)

- Grupamento 10:1, CPF de Roberto com 15 ações na Aposentadoria e 15 na Da filha. Por combinação: 1 + 1 = **2** ações. Na corretora (por CPF/custódia): 30 → **3** ações. O Kerno inventa uma divergência que o usuário não consegue corrigir sem lançamento artificial.
- FR-5.3 diz que o custo total não muda, mas FR-5.5 descarta frações: o custo da fração descartada fica no PM restante (inflando-o) ou sai? Se sai, para onde?
- "Valor recebido do leilão … lançado à mão" — com qual tipo? FR-4.2 não tem "leilão de frações", e ele é **venda** (ganho de capital), não provento.
- Bonificação (FR-5.4) com frações: custo atribuído é sobre ações inteiras ou sobre a proporção teórica?

**Correção:** frações calculadas **por CPF e por custódia** (a mesma regra da B3), depois distribuídas entre carteiras com regra determinística (ex.: a fração inteira vai para a carteira com maior resto); o custo da fração sai do custo total e é baixado como venda quando o usuário lança o leilão; adicionar o movimento "Leilão de frações" como **venda** sem quantidade (ou com a fração), não como provento.

### C5 — Evento importado + evento da agenda = desdobramento aplicado duas vezes (FR-1.7, 5.6, 5.7)

- O Kinvo traz linhas "Desdobramento"/"Bonificação" (FR-1.7). FR-5.7 aplica FR-4.7 aos eventos: o recálculo "substitui o importado" quando a agenda tem o evento. Se a chave de casamento falhar (data-com do Kinvo ≠ data-com da agenda, que é comum), o evento é aplicado **duas vezes** — 100 cotas viram 400 num 1:2.
- Proventos importados com data-com posterior a um desdobramento usam a quantidade do Kinvo; o replay do recálculo precisa aplicar eventos e proventos em ordem cronológica estrita (evento antes de provento na mesma data?). Não especificado.
- Não está claro se a linha de Desdobramento do Kinvo traz a **quantidade resultante** ou a **proporção** — FR-1.7 diz "proporção … lida do próprio texto"; e se o texto não tiver proporção?

**Correção:** um evento corporativo aplicado **por ativo+CPF** é único (chave ativo+tipo+data-com±janela+proporção); a importação marca eventos existentes na agenda como "já aplicado" em vez de criar um novo; ordem de replay normativa (eventos da data-com → proventos dessa data-com → trades do dia seguinte); teste de propriedade: replay do histórico inteiro duas vezes produz o mesmo estado (complementa NFR-4).

### C6 — LGPD: CPF de terceiro adulto sem aceite já virou requisito (FR-2.5, UJ-4, NFR-7, Questões em aberto)

- FR-2.5 afirma "sem aceite do titular do CPF" enquanto a própria seção Questões em aberto admite que a base legal não está definida. Em produto de lançamento, isso inverte a ordem: o requisito precisa ser condicionado à decisão jurídica.
- O titular terceiro (a esposa) tem direitos do art. 18 (acesso, eliminação, oposição). Não há canal para ele exercê-los, nem para saber que o CPF dele está cadastrado.
- **Mesmo CPF em duas contas:** Roberto cadastra o CPF da esposa e ela cria conta própria com o mesmo CPF. Expurgo por CPF de quem? A conta dela apaga dados da conta dele?
- NFR-7 omite: **tokens de push** (addendum já admite), metas/notas por carteira, avisos de duplicata, o **arquivo xlsx** enviado (contém dados de investimentos), logs da importação.
- Conteúdo do push (FR-8.1/8.4) mostra valores e ativos — inclusive de CPF de terceiro e de menor — na tela bloqueada.
- Menor que atinge a maioridade: o fluxo existente cobre?

**Correção:** transformar FR-2.5 em "cadastro de CPF de terceiro adulto mediante [base legal decidida], com declaração do usuário de que tem autorização"; adicionar FR de direitos do titular terceiro (contato de DPO, eliminação por CPF independente da conta que cadastrou); regra para CPF presente em duas contas (dados isolados por conta, expurgo de uma não afeta a outra); incluir em NFR-7 tokens de push, arquivo de upload (com retenção máxima, ex.: apagar após processar), metas/notas, avisos e logs; push com opção "ocultar valores na tela bloqueada" ligada por padrão. Bloquear o lançamento até a decisão de base legal.

---

## Altas

### A1 — Detecção de duplicata de importação sem chave e citando fonte fora do escopo (FR-1.14, NFR-4)

"Linhas que correspondem a lançamentos já existentes — … como a planilha da B3 — são ignoradas." Corresponder como? Duas compras legítimas iguais no mesmo dia (mesmo ativo, quantidade e preço, ordens fracionadas) serão descartadas. A planilha da B3 não está no escopo (Escopo/Fora: "importação de outras plataformas"), mas o PRD depende dela. A B3 usa data de liquidação e o Kinvo talvez de negociação: a mesma compra não casa e entra duplicada.
**Correção:** definir a chave (ativo + CPF + data de negociação + quantidade + preço + instituição normalizada) com contagem por multiplicidade (2 linhas iguais no arquivo × 1 no banco = importa 1); linhas "possivelmente duplicadas" vão para revisão na prévia em vez de descarte silencioso; confirmar se a importação B3 existe hoje no código ou retirar a menção.

### A2 — Downgrade: carteiras somente leitura que continuam mudando (FR-2.11, 2.9, 2.8, 4.12, UJ-3)

Carteiras somente leitura recebem proventos e eventos automáticos, mas: (a) avisos de duplicata (FR-4.12) exigem decisão do usuário, que não pode editar; (b) UJ-3 — um automático errado não pode ser corrigido; (c) a carteira principal pode conter 2+ CPFs, violando "um único CPF" do plano gratuito — qual CPF fica editável?; (d) o usuário pode mover lançamentos para a principal (FR-6.8) e contornar o limite?; (e) desfazer importação (FR-1.11) que atinge carteira somente leitura é permitido?
**Correção:** no downgrade, permitir nas somente leitura apenas: excluir lançamentos, resolver avisos de duplicata e desfazer importação (ações que reduzem dados ou corrigem erro do sistema); bloquear mover para a principal; definir qual CPF permanece editável (o do titular da conta) e o que acontece com lançamentos de outros CPFs dentro da principal.

### A3 — BDR automático "líquido" sem fonte do valor líquido (FR-4.3, FR-4.10, addendum)

FR-4.10 exige valor líquido "após câmbio e impostos no exterior"; o addendum admite que "o valor da agenda no exterior difere do que cai na conta". A rotina automática de BDR (FR-4.3) não tem como saber o líquido — vai gerar valor errado em 100% dos casos, e a métrica "sem intervenção" fica impossível para BDR.
**Correção:** ou tirar BDR da rotina automática neste ciclo (lançamento manual), ou definir a fonte do valor em BRL pago (comunicado do emissor do BDR à B3) e uma regra de estimativa marcada como "estimado" até confirmação do usuário.

### A4 — TWR indefinido para históricos sem preço e sem caixa (FR-7.2, FR-1.16, NFR-3)

TWR por cota exige valor da carteira em cada fluxo de caixa. (a) Histórico do Kinvo desde 2015 exige cotação histórica de cada ativo (inclusive deslistados/incorporados); (b) renda fixa é avaliada por FR-1.16 (sem marcação diária), então o TWR de RF é zero e depois salta; (c) **para onde vão os proventos?** O PRD não tem conceito de caixa: provento é retorno (entra na cota) ou saída? (d) carteira que zera e reabre; (e) período "mês" com patrimônio inicial zero → divisão por zero.
**Correção:** definir: proventos contam como retorno distribuído (cota ajustada); fonte e fallback de cotação histórica (último preço conhecido + marcação "sem cotação"); RF sem marcação exibida como "rentabilidade indisponível" ou excluída do TWR com aviso; regra para patrimônio inicial zero (TWR começa no primeiro aporte); "desde o início" = desde o primeiro lançamento da carteira.

### A5 — Desfazer importação com efeitos colaterais (FR-1.11)

"Remove tudo o que ela criou": e os lançamentos dela que o usuário editou depois? Os automáticos gerados a partir das posições importadas? Uma segunda importação que ignorou linhas (FR-1.14) porque já existiam na primeira — desfazer a primeira deixa a segunda incompleta. E as carteiras/CPFs criados na sessão?
**Correção:** desfazer remove lançamentos da sessão (inclusive editados, com aviso listando-os), regenera automáticos afetados, recalcula o corte (C1) e **reavalia sessões posteriores** que deduplicaram contra ela (reinserir as linhas ignoradas ou avisar); carteiras/CPFs criados não são removidos.

### A6 — Atribuição de CPF e carteira: por sessão, por ativo ou por linha? (FR-1.4, FR-1.3, UJ-4 passo 1, FR-2.10)

FR-1.4: "O usuário define o CPF titular e a carteira de destino" (singular, aparenta ser por sessão). UJ-4: "indica o CPF titular e a carteira **de cada lançamento**". O extrato do Kinvo de quem gerencia a família mistura CPFs (diferenciáveis só pela instituição/conta). Dois engenheiros fazem um seletor por sessão e um por linha.
**Correção:** atribuição em três níveis com herança — sessão (padrão) → instituição → ativo — e edição por linha só depois, na tela de lançamentos; FR-2.10 dispara o paywall no momento em que a segunda carteira/CPF é escolhida em qualquer nível.

### A7 — Correções e cancelamentos na agenda de mercado (FR-4.3, FR-5.1, NFR-5)

NFR-5 cobre só indisponibilidade. Não cobre: evento corrigido pela empresa (valor por ação muda), evento cancelado, data-com retificada, evento anunciado depois da data-com, divergência Brapi × CVM. A rotina já lançou; o que faz?
**Correção:** a rotina é reconciliadora — compara o estado da fonte com o que gerou e corrige automáticos não editados (com registro em log de auditoria e aviso ao usuário se já houve push); regra de precedência entre fontes (ex.: CVM > Brapi) e alerta ao time em divergência.

### A8 — Renda fixa não pode bater 1% com o Kinvo (FR-1.16 × métrica × FR-1.12)

Sem cálculo de juros, uma posição de CDB/Tesouro vale "aplicações + rendimentos lançados − resgates" — o Kinvo marca na curva/mercado. Para quem tem RF relevante, a métrica "< 1%" é estruturalmente inalcançável, e o aviso de FR-1.12 mente ("cotação do dólar ou data de atualização") — a causa real é a ausência de juros.
**Correção:** medir a métrica de migração **excluindo renda fixa** (ou só renda variável), declarar isso na tabela; ampliar o aviso de FR-1.12 para incluir "renda fixa sem cálculo de juros" e mostrar a diferença decomposta por macroclasse.

### A9 — Evento corporativo manual sem carteira/CPF e sem chave de duplicata (FR-5.6, FR-5.7, FR-4.12)

FR-5.6 pede "ativo, tipo, data-com e proporção" — sem carteira nem CPF. Aplica a todas as combinações do usuário? FR-5.7 herda a regra de duplicata de FR-4.12, cuja chave é "mesmo ativo, carteira, CPF e data de pagamento" — eventos não têm data de pagamento nem (pela FR-5.6) carteira/CPF. A regra é inaplicável; se o usuário lança o desdobramento à mão e a rotina o encontra no dia seguinte, aplica de novo.
**Correção:** evento manual vale por ativo para todas as combinações (declarar) ou exige escopo; chave de duplicata de evento = ativo + tipo + data-com (± janela) + proporção; evento manual compatível bloqueia o automático e gera aviso.

---

## Médias

### M1 — Contramétrica "automáticos editados" fica sem medir (FR-6.5, FR-4.8, Métricas)
Se o automático editado "passa a aparecer como manual", sem guardar a origem anterior, a contramétrica não pode ser calculada. **Correção:** guardar `original_origin` e `edited_at`; a UI mostra "manual (editado)".

### M2 — NFR-1/FR-1.10 e métrica de 30 min não testáveis
"Até 30 s" sem percentil, ambiente ou o que entra em "consolidada" (cotações? TWR? automáticos pós-corte?). "Carteira conferida" (< 30 min) não tem evento observável. **Correção:** "p95 ≤ 30 s em produção, medido de `import_confirmed` até `portfolio_consolidated` (posições + PM + patrimônio; TWR pode ser assíncrono)"; definir "conferida" como evento explícito (ex.: botão "conferi" ou 1ª visualização do patrimônio total sem desfazer em 24 h).

### M3 — Métricas manipuláveis ou sem medição
"< 1% vs Kinvo" — como medir sem o número do Kinvo? Compensação entre classes esconde erros; ignorar produtos (FR-1.5) melhora o tempo e piora a precisão sem aparecer. "Zero duplicados" — detectado como? "D+1 sem intervenção" — automáticos editados ou excluídos saem da conta? **Correção:** coletar o patrimônio Kinvo informado pelo usuário na prévia (opcional); métrica de erro por classe em fixtures de referência (extratos reais anonimizados, golden files); duplicata = 2+ lançamentos com a mesma `event_key` (C2), medido por query diária; "sem intervenção" = % de automáticos não editados nem excluídos em 30 dias.

### M4 — Push semanal conflita com o D+1 (FR-8.1, FR-4.4, UJ-2)
Proventos pagos na sexta só entram até D+1 — o push das 18h de sexta nunca os inclui. "Recebidos na semana" é por data de pagamento ou de lançamento? Inclui carteiras somente leitura, CPFs de terceiros e manuais? Múltiplos dispositivos? Push de evento corporativo (FR-8.4) às 3h da manhã, um por evento? **Correção:** semana = data de pagamento de sábado a sexta, com o push considerando lançamentos existentes às 18h e incluindo pagos na sexta pela agenda (ou mover o push para sábado); agregar todas as carteiras/CPFs; FR-8.4 envia em lote às 8h BRT, um push por dia.

### M5 — Notas e sugestão de aporte com bordas indefinidas (FR-3.5, 3.6, 3.7, 3.3)
Todas as notas = 0 → divisão por zero; ativo vendido a zero continua na meta?; ativo novo nasce com 10 quando os outros já foram alterados?; o filtro Graham/IA não se aplica a FIIs, RF, BDR — ficam sempre "mal avaliados" ou sempre aprovados?; se todos forem filtrados, não há sugestão?; aporte maior que o gap do ativo — sugere um ou vários (FR-3.3 diz "ativos", FR-3.7 sugere "o ativo")?; "mais desbalanceada" em pontos percentuais absolutos ou relativos? **Correção:** especificar cada caso, incluindo estado explícito "sem sugestão" e distribuição em cascata do aporte.

### M6 — Mapeamento de classes do Kinvo distorce metas (FR-1.6)
"Fundo" (multimercado, ações, cambial) → Renda Fixa está errado; ETF de renda fixa (ex.: IMAB11) cai em Ações BR; cripto não tem mapeamento; Previdência em RF ignora PGBL de ações. **Correção:** mapear "Fundo" para subtipo editável na prévia; ETF por lista de ETFs RF conhecidos; produto sem mapeamento vai para FR-1.5.

### M7 — Exclusão da carteira padrão/principal (FR-2.7, 2.8, 2.11)
Pode excluir/renomear "Minha carteira"? Se excluída, o que é a "principal" no downgrade e o destino pré-preenchido? **Correção:** a carteira padrão é renomeável e não excluível (ou transfere o papel para outra designada).

### M8 — Concorrência entre rotina, importação e edição (FR-4.6, FR-6.8, NFR-4)
O usuário edita em lote enquanto a rotina da madrugada recalcula a mesma combinação; duas abas confirmam a mesma importação. NFR-4 cobre reexecução, não paralelismo. **Correção:** lock por usuário (ou por combinação carteira+CPF) para recálculo/importação/rotina, com fila; confirmação de importação idempotente por hash do arquivo + sessão.

### M9 — Upload xlsx: segurança e retenção (FR-1.1, FR-1.13)
Sem limite de tamanho/linhas, proteção contra zip bomb/fórmulas, sanitização de nome (exigência do AGENTS.md) ou política de retenção do arquivo. **Correção:** NFR de upload — limite (ex.: 5 MB / 20 mil linhas), parser sem avaliação de fórmulas, nome sanitizado, arquivo apagado após processar ou em até 30 dias.

---

## Baixas

### B1 — "Rendimentos" é ambíguo (FR-8.1, FR-4.11, UJ-2)
Usado ora como tipo (FII/ETF), ora como total (dividendos + JCP + rendimentos + juros). **Correção:** glossário: "renda passiva" = todos os proventos exceto amortização e restituição de capital.

### B2 — "D+1" e "dia útil" sem calendário (FR-4.4, FR-5.1, NFR-2)
D+1 corrido ou útil? A rotina "diária" (FR-4.3) roda em fins de semana? **Correção:** "até o fim do 1º dia útil B3 após o pagamento"; rotina só em dias úteis B3, em `America/Sao_Paulo`.

### B3 — Numeração fora de ordem (FR-1.14 antes de FR-1.13; F6–F8 antes de F4; FR-3.5–3.7 antes de FR-3.2)
Prejudica rastreabilidade em épicos/histórias. **Correção:** renumerar ou declarar que IDs são estáveis e não ordinais.

### B4 — Web sem nenhuma notificação (FR-8.6)
Usuário só web não recebe o aviso de evento corporativo (UJ-5) nem o resumo semanal; o web push já existe. **Correção:** ao menos um banner/inbox in-app para os mesmos eventos, ou justificar a exclusão.

---

## Lacunas de teste sugeridas (para NFR-3)

1. Provento com data-com antes e pagamento depois do corte (C1).
2. Edição de importado/automático seguida de recálculo — sem perda e sem duplicata (C2).
3. Venda acima da posição de uma carteira com o ativo em outra (C3).
4. Grupamento com frações no mesmo CPF em duas carteiras (C4).
5. Desdobramento presente no Kinvo e na agenda com data-com divergente (C5).
6. Amortização maior que o custo remanescente (PM ≥ 0, clamp).
7. TWR com patrimônio inicial zero e carteira que zera e reabre (A4).
8. Desfazer a 1ª importação depois de uma 2ª que deduplicou contra ela (A5).
