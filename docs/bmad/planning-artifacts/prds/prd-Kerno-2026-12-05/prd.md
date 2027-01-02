---
title: "PRD — Kerno: Gestão Operacional de Carteiras"
status: final
created: 2026-12-05
updated: 2026-12-31
inputs:
  - ../../briefs/brief-Kerno-2026-12-05/brief.md
  - ../../briefs/brief-Kerno-2026-12-05/addendum.md
---

# PRD — Kerno: Gestão Operacional de Carteiras

## Visão geral

O Kerno disputa usuários com o Kinvo. Já tem o que falta ao Kinvo — análise por IA, Diagrama do Cerrado e oportunidades de valor Graham —, mas não tem a base operacional que faz alguém trocar de app: trazer o histórico inteiro sem esforço, organizar o patrimônio em carteiras com objetivos próprios e confiar nos números, inclusive nos proventos.

Este ciclo entrega essa base e é pré-requisito do lançamento público. Complementa o PRD do Kerno 2.0 (2026-11-21), que trata de marca, design system, Cerrado e mobile.

**Para quem:** o investidor pessoa física de longo prazo que hoje usa o Kinvo (ou planilha) — desde quem tem um único CPF e só quer trocar de app até quem organiza o patrimônio da família (cônjuge, filhos, inclusive menores) por objetivo. Para ele, sucesso é migrar numa tarde, ver o patrimônio bater e não precisar mais lançar provento de FII à mão.

**Plataformas:** app Flutter na web e no celular. As notificações deste ciclo são só nativas (Android e iPhone): quem usa só a web não recebe o push semanal nem o aviso de evento corporativo, e vê as mesmas informações ao abrir o app. A restrição se justifica porque o push é o momento de engajamento semanal (UJ-2) e o uso recorrente do público é no celular.

## O problema

- **Migrar é caro.** Quem usa o Kinvo há anos tem milhares de movimentações, e cerca de 74% das linhas do extrato são proventos. Hoje o Kerno não lê o Kinvo, importa tudo ou nada e não registra proventos do usuário: o migrante chegaria com o patrimônio incompleto e o histórico de renda zerado.
- **O patrimônio real não cabe numa lista única.** Investidores separam o dinheiro por objetivo e por titular. As tags do Kerno funcionam como "carteiras virtuais" ligadas ao ticker e não dividem quantidade: não dá para ter 60 PETR4 numa carteira e 40 em outra.
- **Dados errados sem correção possível.** As principais reclamações contra o Kinvo são valores inflados, duplicatas, proventos desatualizados e histórico alterado depois de atualizações, com correção só pelo suporte. No Kerno, desdobramentos, bonificações e grupamentos são ignorados, e não há tela para corrigir lançamentos.

## Princípios

- **O usuário tem a última palavra.** O que ele edita, nenhuma rotina desfaz.
- **O histórico nunca se perde.** Um dado importado só é substituído quando há fonte melhor para recriá-lo.
- **Números confiáveis, que o usuário corrige sozinho**, sem depender do suporte.

## O que diferencia

- Carteiras por objetivo com vários CPFs na mesma carteira; os concorrentes isolam a família em carteiras separadas.
- Seleção ativo a ativo na importação, que nenhum concorrente pesquisado documenta.
- Proventos e eventos automáticos por carteira, com regra de data-com explícita e tela de correção.
- IA, Cerrado e Graham já em produção, que o Kinvo não tem.

O diferencial é de execução e integração, não tecnológico: o Kinvo pode copiar qualquer item isolado. A aposta está na combinação e na confiabilidade.

## Glossário

- **Lançamento:** qualquer movimento registrado — compra, venda, provento ou evento corporativo —, sempre ligado a ativo, carteira, CPF e corretora.
- **Provento:** valor pago pelo ativo ao investidor (dividendos, JCP, rendimentos, juros, amortização, restituição de capital).
- **Renda recebida:** proventos que são renda — todos, exceto amortização e restituição de capital, que devolvem capital (FR-4.11).
- **Rendimentos:** o tipo de provento de FIIs, ETFs, fundos, poupança e conta corrente (FR-4.2).
- **Evento corporativo:** desdobramento, bonificação ou grupamento, que mudam a quantidade.
- **Data-com:** último dia em que ter o ativo dá direito ao provento ou ao evento.
- **Agenda de mercado:** as fontes externas de proventos e eventos anunciados pelas empresas (FR-4.14): a CVM como fonte-alvo e a Brapi como fonte secundária de proventos até a fonte CVM ser validada.
- **Origem:** de onde veio o lançamento — manual, importado ou automático. Um lançamento editado pelo usuário recebe ainda a marca **editado pelo usuário** (trava).
- **Combinação:** carteira + CPF + ativo; é a unidade de posição, preço médio e ganho de capital.
- **Posição na corretora:** CPF + corretora + ativo; todos os lançamentos dela ficam numa única carteira (FR-2.4).
- **Chave de evento:** anúncio + CPF + corretora; identifica um provento ou evento automático para duplicata, substituição e recálculo (FR-4.9).
- **Corte da migração:** por CPF, o primeiro dia útil depois da última data coberta pela primeira importação que trouxe o histórico de proventos e eventos daquele CPF (FR-4.5).
- **Importação limpa:** importação de quem ainda não tem carteira, ou tem uma única carteira e um único CPF.
- **Carteira padrão (principal):** "Minha carteira", criada para todo usuário; não pode ser excluída.
- **Macroclasse / subtipo:** as cinco classes do Kerno (Ações BR, FIIs, Renda Fixa, Internacional, Cripto) e o tipo de ativo dentro delas.

## Métricas de sucesso

| ID | Métrica | Meta |
|---|---|---|
| SM-1 | Patrimônio de **renda variável** após importação limpa vs. Kinvo na mesma data, medido num conjunto de extratos de teste com o valor do Kinvo anotado | diferença < 1% |
| SM-2 | Proventos duplicados entre histórico importado e rotina automática | zero |
| SM-3 | Proventos de ações e FIIs da agenda na carteira certa | até D+1 útil após o pagamento, sem intervenção |
| SM-4 | Tempo da confirmação da importação até a carteira consolidada (~2,2 mil linhas) | ≤ 30 s |
| SM-5 | Tempo do upload até a confirmação da importação, para quem migra | < 30 min |
| SM-6 | Novos usuários que concluem a importação | ≥ 70% |
| SM-7 | Usuários ativos 30 dias depois de importar | ≥ 50% |
| SM-8 | Critério de aceitação: extrato real do Alex (~2,2 mil linhas, 9 tipos de ativo, vários CPFs) importado com atribuição por corretora | patrimônio de renda variável a < 1% do Kinvo na mesma data |

**Contramétricas:**
- **CM-1** Taxa de importações desfeitas.
- **CM-2** Proporção de produtos ignorados na importação.
- **CM-3** Volume de avisos de possível duplicata e de automáticos editados pelo usuário (sinal de rotina errada).
- **CM-4** Taxa de desligamento do push semanal.

## Jornadas de usuário

### UJ-1 — Marcos troca de app numa tarde

Marcos tem um único CPF e algumas dezenas de lançamentos no Kinvo (ações, FIIs, um pouco de Tesouro). Não quer "organizar patrimônio": quer sair do Kinvo sem perder nada.

1. Exporta o "Extrato Carteira" (xlsx) do Kinvo e envia ao Kerno.
2. O Kerno mostra a prévia agrupada por ativo. Como a importação é limpa, o CPF titular e a carteira de destino vêm pré-preenchidos. Com poucos produtos, o mapeamento produto→ticker vem resolvido e Marcos apenas confere.
3. Clica em **confirmar importação**. Em até 30 segundos a carteira aparece consolidada.
4. Compara o **patrimônio total** com o mostrado no Kinvo.
5. **Vitória:** bate — "posso largar o Kinvo".
6. **Se houver diferença:** o Kerno mostra a diferença por macroclasse e explica as causas possíveis: cotação do dólar, data de atualização das cotações e renda fixa sem cálculo de juros.

**Onde o Kerno perde Marcos:** erro na importação, consolidação demorada, patrimônio que não bate, ou ganho de capital e renda recebida calculados errados.

### UJ-2 — A sexta-feira da renda

Semanas depois da migração, Marcos não lança mais nada à mão. Os proventos dos FIIs e ações caem sozinhos na carteira.

1. Sexta-feira, às 18h, chega um push no celular: o total de renda recebida na semana e a lista dos ativos que pagaram.
2. Ao tocar, o Kerno abre o detalhe da renda da semana — sem chamada para aporte neste momento.
3. Em semana sem renda recebida, o push não é enviado.
4. **Vitória:** ver a renda recebida entrando anima Marcos a investir mais para aumentar a própria renda.

### UJ-3 — O número que não confere

1. Marcos nota que um valor no Kerno difere do que caiu na corretora.
2. Vai à tela de lançamentos, filtra pelo ativo e encontra o lançamento errado.
3. Edita ou exclui o lançamento.
4. A correção dispara o recálculo e a consolidação da carteira. O lançamento editado fica travado: nenhuma rotina mexe mais nele.
5. **Vitória:** Marcos resolve sozinho, sem suporte, e o número passa a bater com a corretora.

### UJ-4 — Roberto e as duas carteiras da família

Roberto organiza o patrimônio da família por objetivo, não por conta. Tem duas carteiras:
- **Aposentadoria:** ativos no CPF dele e no da esposa.
- **Da filha:** ativos no CPF dele e no da filha, que pode ser menor de idade.

O mesmo ativo pode estar nas duas carteiras, com quantidades diferentes. A divisão resulta dos próprios lançamentos — normalmente compras feitas em corretoras diferentes —, sem transferência entre carteiras. A esposa não precisa aceitar nada; Roberto declara que administra os investimentos dela.

1. Ao importar o extrato do Kinvo, Roberto atribui CPF e carteira por corretora (cada corretora costuma ser a conta de um CPF) e ajusta ativo a ativo onde precisar. Ao lançar uma compra, indica CPF, corretora e carteira. Se errar, edita o lançamento depois.
2. No dia a dia, abre a visão de todas as carteiras para comparar o desempenho de cada uma.
3. No dia do aporte, abre a carteira que vai receber o dinheiro e vê em qual ativo aportar, com base no desbalanceamento em relação à meta **daquela carteira** e na análise dos balanços.
4. **Vitória:** cada objetivo tem a sua própria fotografia, e a decisão de aporte responde "onde colocar o dinheiro desta carteira", não do patrimônio inteiro.

### UJ-5 — O desdobramento que ninguém precisou lançar

Roberto tem HGLG11 nas duas carteiras, em CPFs diferentes. O fundo anuncia um desdobramento.

1. Todo dia útil, de madrugada, o Kerno consulta na agenda de mercado os eventos dos ativos.
2. Ao encontrar o desdobramento, gera um lançamento em cada carteira + CPF + corretora que tinha o ativo na data-com, recalcula a quantidade de cada uma e reconsolida as carteiras.
3. Roberto recebe um push avisando que houve o desdobramento e que as posições já estão ajustadas. Ao abrir o Kerno, vê as quantidades novas, com o preço médio ajustado e o patrimônio inalterado.
4. **Vitória:** a posição continua certa sem que Roberto precise lançar nada nem chamar o suporte.

## Funcionalidades

### F1 — Importação do extrato do Kinvo

- **FR-1.1** O usuário envia o "Extrato Carteira" do Kinvo (xlsx). O Kerno lê o arquivo mesmo com acentos corrompidos no cabeçalho.
- **FR-1.2** O Kerno mostra uma prévia agrupada por ativo, com quantidade de movimentações, período coberto e posição resultante de cada um.
- **FR-1.3** O usuário escolhe, ativo a ativo, o que importar.
- **FR-1.4** O usuário atribui CPF titular e carteira em três níveis, com herança: a sessão inteira (padrão), cada corretora e cada ativo. Na importação limpa, CPF e carteira vêm pré-preenchidos. Se a posição na corretora já estiver em outra carteira (FR-2.4), as linhas entram nessa carteira, e a prévia mostra isso. Ajustes de CPF e corretora são feitos depois, na tela de lançamentos; a mudança de carteira segue a FR-6.3.
- **FR-1.5** O Kerno sugere o ticker de cada produto de renda variável, e o usuário confirma ou corrige. Para produto de renda variável sem ticker reconhecido, o Kerno pede que o usuário informe o ativo ou clique em **ignorar**; produto ignorado não é importado, e o patrimônio deixa de bater com o Kinvo. Produtos de renda fixa (Tesouro, CDB, poupança, fundos, previdência, conta corrente) entram como ativos identificados pelo nome, sem ticker.
- **FR-1.6** Cada tipo do Kinvo entra numa das cinco macroclasses, com subtipo: Ação (inclusive ETF) → Ações BR; Fundo Imobiliário → FIIs; BDR → Internacional; Tesouro Direto, Renda Fixa Pós-Fixada (inclusive CDB), Fundo, Previdência, Poupança e Conta Corrente → Renda Fixa. Fundo vai para Renda Fixa por decisão consciente deste ciclo. Tipo fora dessa lista vai para o relatório de linhas não importadas (FR-1.13).
- **FR-1.7** O Kerno deduz a direção de cada movimento da descrição (Aplicação, Resgate, Dividendos, JCP, Rendimentos, Aniversário, Bonificação, Desdobramento, Grupamento) e lê a proporção dos eventos do próprio texto.
- **FR-1.8** O Kerno normaliza grafias diferentes da mesma instituição (ex.: "Clear Corretora" e "Clear CTVM S/A") e usa a instituição normalizada como corretora do lançamento.
- **FR-1.9** Proventos e eventos do histórico entram com origem **importado**. A primeira importação de cada CPF que traz proventos e eventos define o corte da migração daquele CPF (FR-4.5).
- **FR-1.10** Após a confirmação, a carteira aparece consolidada em até 30 segundos para um extrato de até cerca de 2,2 mil linhas (NFR-1).
- **FR-1.11** O usuário desfaz uma sessão de importação inteira. O Kerno remove todos os lançamentos da sessão — inclusive os que o usuário editou depois, listados num aviso antes da confirmação —, regenera os automáticos afetados, recalcula o corte da migração e reavalia as importações posteriores que deixaram de importar linhas por duplicata com ela. Carteiras e CPFs criados na sessão continuam existindo.
- **FR-1.12** Depois da importação, o Kerno mostra o patrimônio total consolidado e a diferença por macroclasse, com um aviso de que diferenças em relação ao Kinvo podem vir da cotação do dólar, da data de atualização das cotações ou da renda fixa sem cálculo de juros.
- **FR-1.13** Arquivo inválido ou linha que não pode ser lida não derruba a importação: o Kerno informa quais linhas ficaram de fora e por quê, e importa o restante.
- **FR-1.14** Uma linha corresponde a um lançamento existente — de uma importação anterior do Kinvo ou da planilha da B3, que o Kerno já importa — quando coincidem ativo, CPF, corretora, data, tipo, quantidade e preço, contados por multiplicidade (duas linhas iguais no arquivo e uma no Kerno importam uma). Linhas que correspondem são ignoradas; linhas **possivelmente duplicadas** (mesmos campos, exceto data a até 3 dias úteis de distância, como negociação × liquidação) aparecem na prévia para o usuário decidir. A correspondência considera tanto o lançamento como ele está quanto como veio da importação original: editar ou excluir um lançamento importado não faz o arquivo trazê-lo de volta.
- **FR-1.15** Aplicações de renda fixa sem indexador ou vencimento vão para uma tela de **pendências**, onde o usuário informa esses dados. Neste ciclo, o Kerno apenas guarda esses dados para o cálculo automático de juros, que está no backlog.
- **FR-1.16** Enquanto não houver cálculo automático, o valor de uma aplicação de renda fixa é aplicações + rendimentos que ficam na aplicação (ex.: aniversário da poupança) − resgates − amortizações. Juros (cupom) pagos em conta são renda recebida e não alteram o valor da aplicação.

### F2 — Carteiras

- **FR-2.1** O usuário cria, renomeia e exclui carteiras. Cada carteira tem um nome e, opcionalmente, um objetivo.
- **FR-2.2** Todo lançamento pertence a exatamente uma carteira, a um CPF titular e a uma corretora (instituição de custódia), escolhidos no lançamento manual ou na importação e alteráveis depois pela edição do lançamento.
- **FR-2.3** Uma carteira pode reunir lançamentos de vários CPFs, e o mesmo ativo pode estar em várias carteiras, com quantidades diferentes.
- **FR-2.4** Cada combinação carteira + CPF + ativo é uma posição própria, com quantidade, custo total e preço médio. Vendas, proventos, eventos e ganho de capital são calculados nessa combinação; a carteira é a soma das suas combinações, e a soma de todas as carteiras é o patrimônio do usuário. Todos os lançamentos de uma posição na corretora (mesmo CPF, mesma corretora, mesmo ativo) ficam numa única carteira; outro ativo da mesma corretora pode ficar em outra carteira, e uma carteira pode reunir vários CPFs e corretoras.
- **FR-2.5** O usuário pode cadastrar CPFs de terceiros (cônjuge, filhos) sem aceite do titular do CPF. Ao cadastrar o CPF de outro adulto, declara que administra os investimentos daquela pessoa e tem autorização dela. CPF de menor segue o fluxo de consentimento de menores que já existe.
- **FR-2.6** As tags continuam existindo apenas como filtro e agrupamento transversal entre carteiras e CPFs; deixam de carregar metas.
- **FR-2.7** Todo usuário começa com uma carteira padrão ("Minha carteira"), usada como destino pré-preenchido na importação limpa. A carteira padrão não pode ser excluída.
- **FR-2.8** Uma carteira com lançamentos só pode ser excluída depois que o usuário move ou exclui os lançamentos dela. Proventos e eventos automáticos e lançamentos excluídos pelo usuário não impedem a exclusão: passam para a carteira padrão.
- **FR-2.9** No plano gratuito, o usuário tem uma única carteira e um único CPF. No plano pago, carteiras e CPFs são ilimitados.
- **FR-2.10** Quando o usuário gratuito escolhe uma segunda carteira ou um segundo CPF — ao criar, ao lançar ou em qualquer nível da atribuição na importação —, o Kerno mostra o convite para o plano pago.
- **FR-2.11** Se o usuário pago volta para o plano gratuito, todas as carteiras continuam visíveis, e só a carteira padrão pode ser editada, apenas com o CPF do titular da conta. Nas carteiras somente leitura, o usuário ainda pode excluir lançamentos, resolver avisos de duplicata e desfazer importações, mas não pode mover lançamentos para a carteira padrão. Uma posição na corretora que está numa carteira somente leitura não aceita lançamento novo (compra, provento ou evento manual) até o usuário reassinar ou excluir os lançamentos dela; vendas, manuais ou importadas, continuam sendo aceitas nessa carteira, para registrar o que aconteceu de fato. Na importação, as demais linhas ficam de fora e aparecem no relatório da FR-1.13. Proventos e eventos automáticos continuam sendo aplicados a todas as carteiras. Se uma compra importada for recusada por essa regra, as vendas posteriores da mesma posição no mesmo arquivo também ficam de fora, com o motivo no relatório.
- **FR-2.12** O Kerno bloqueia uma venda maior que a posição da combinação carteira + CPF + ativo e mostra quanto o usuário tem do ativo em cada carteira, para que corrija o lançamento. Na importação, uma venda nessa condição vai para o relatório de linhas não importadas (FR-1.13). Na importação, a validação considera o arquivo inteiro em ordem de data, não a ordem das linhas. No mesmo dia, a ordem é: evento, compra, amortização ou restituição, venda, leilão de frações. A venda numa corretora sem saldo, coberta pelo saldo da combinação carteira + CPF + ativo, é aceita com aviso, e proventos e eventos nunca passam desse saldo. Mudar um lançamento de carteira, CPF, corretora ou ativo é bloqueado se deixar alguma combinação negativa.
- **FR-2.13** O preço médio fiscal por CPF (somando as carteiras) não é exibido nas telas de carteira neste ciclo. Os relatórios de IR existentes (ganho de capital mensal, Bens e Direitos) continuam calculados por CPF + ativo, somando carteiras e corretoras.
- **FR-2.14** O titular de um CPF cadastrado por outra pessoa pode pedir, pelo canal de privacidade do Kerno, a lista dos dados guardados sobre ele ou a exclusão deles; a exclusão expurga os lançamentos daquele CPF em todas as contas.
- **FR-2.15** O mesmo CPF pode estar cadastrado em mais de uma conta; cada conta mantém os próprios registros, independentes.

### F3 — Metas, Cerrado e sugestão de aporte por carteira

- **FR-3.1** Cada carteira tem a própria meta de alocação por macroclasse e o próprio Diagrama do Cerrado.
- **FR-3.2** A carteira mostra o desbalanceamento entre a alocação atual e a meta dela.
- **FR-3.3** O usuário informa o valor do aporte de uma carteira, e o Kerno sugere em quais ativos aportar, seguindo a FR-3.7.
- **FR-3.4** As metas por tag deixam de existir; o escopo das metas e das recomendações Graham passa a ser a carteira.
- **FR-3.5** Dentro de cada carteira, o usuário define metas por ativo atribuindo uma nota (peso) a cada ativo da classe, como no método do Diagrama do Cerrado; o Kerno converte as notas no percentual-alvo de cada ativo dentro da meta da classe.
- **FR-3.6** Todo ativo nasce com nota 10, que o usuário pode alterar. Enquanto ninguém alterar as notas de uma classe, a meta dela fica dividida igualmente entre os ativos.
- **FR-3.7** A sugestão de aporte distribui o valor entre vários ativos, levando a carteira o mais perto possível da meta:
  - o desbalanceamento é medido em reais — quanto falta para cada classe e cada ativo atingir a meta, já contando o valor do aporte;
  - a classe mais desbalanceada recebe primeiro; dentro dela, cada ativo recebe até atingir a meta dele, e o que sobra passa ao próximo ativo e depois à próxima classe;
  - o valor que um ativo não pode receber (bloqueado por nota baixa, mal avaliado ou com cotação em quarentena) vai primeiro aos outros ativos da mesma classe, até o teto de risco de cada um, e só depois à próxima classe; o que não couber em lugar nenhum aparece na sugestão como valor sem destino;
  - em ações, um ativo **mal avaliado** pelo critério Graham existente (preço acima do valor intrínseco, ou valor intrínseco indisponível por LPA ou VPA ≤ 0) não é sugerido; em FIIs, ETFs e renda fixa não há filtro, e vale só a meta.

### F4 — Proventos

Todo provento é um lançamento ligado a ativo, carteira, CPF e corretora, com origem **manual**, **importado** ou **automático**.

- **FR-4.1** O usuário registra manualmente um provento informando ativo, CPF, corretora, tipo, data de pagamento e valor; a carteira é a da posição na corretora (FR-2.4) ou, se ela ainda não existir, a escolhida pelo usuário. Proventos de renda fixa (poupança, CDB, cupons) só entram assim neste ciclo.
- **FR-4.2** Os tipos de provento disponíveis dependem da classe do ativo:

  | Macroclasse / subtipo | Tipos de provento |
  |---|---|
  | Ações BR | Dividendos; JCP; Restituição de capital |
  | Ações BR — ETF de distribuição | Rendimentos |
  | FIIs | Rendimentos; Amortização |
  | Internacional — BDRs | Dividendos |
  | Renda Fixa — Tesouro Direto, CDB e RF pós-fixada | Juros (cupom); Amortização |
  | Renda Fixa — Fundos | Rendimentos; Amortização |
  | Renda Fixa — Poupança | Rendimentos (aniversário) |
  | Renda Fixa — Conta corrente | Rendimentos |
  | Renda Fixa — Previdência | — |
  | Cripto | — |

- **FR-4.3** Uma rotina diária gera os proventos automáticos de ações (inclusive ETFs) e FIIs a partir da agenda de mercado. Cada anúncio pertence ao ativo (um anúncio da PETR4 vale para todos que a tinham). Tem direito quem tinha posição no fim da data-com. O Kerno lança o provento na data de pagamento, com um lançamento para cada posição na corretora (CPF + corretora) que tinha o ativo, na carteira dela, calculado sobre a quantidade de cada uma.
- **FR-4.4** Os proventos automáticos entram sem confirmação e aparecem na carteira certa até D+1 útil após o pagamento.
- **FR-4.5** O corte da migração é por CPF: o primeiro dia útil depois da última data coberta pela primeira importação que trouxe o histórico de proventos e eventos daquele CPF (a planilha da B3, que só traz negociações, não define corte). A prévia da importação mostra o corte calculado. A rotina gera os proventos com **data de pagamento** a partir do corte; antes dele vale o histórico importado. Se o extrato já trouxe o mesmo provento, a chave de evento (FR-4.9) descarta o automático. O corte prevalece sobre o recálculo: editar um lançamento anterior ao corte não gera automáticos antes dele.
- **FR-4.6** Quando um lançamento do passado é criado, editado ou excluído, o Kerno apaga e recria os proventos automáticos afetados a partir da data alterada e reconsolida a carteira.
- **FR-4.7** O recálculo substitui um provento importado só quando a agenda de mercado tem o evento correspondente para recriá-lo. Sem evento na agenda (BDRs, FIIs antigos, poupança, renda fixa), o importado é preservado. A substituição vale só para proventos com data de pagamento a partir do corte (FR-4.5); o histórico anterior nunca é reescrito.
- **FR-4.8** Qualquer lançamento editado pelo usuário — importado ou automático — fica marcado como **editado pelo usuário**, sem perder a indicação de origem. O recálculo nunca altera um lançamento travado e nunca cria um automático para uma chave de evento que já tem um lançamento travado.
- **FR-4.9** Todo provento e evento corporativo automático tem uma **chave de evento** estável: o anúncio que o originou + CPF + corretora (a carteira é a da posição na corretora, FR-2.4). Dois anúncios distintos do mesmo ativo, tipo e data (por exemplo, dois JCP com a mesma data-com) geram lançamentos distintos. Quando a agenda corrige um anúncio (valor ou data), o lançamento continua o mesmo e é ajustado, sem duplicar. O Kerno nunca mantém dois automáticos com a mesma chave; duplicata, substituição e recálculo usam essa chave. Proventos importados ou manuais, que não trazem data-com, correspondem a um anúncio por ativo + tipo + data de pagamento + CPF + corretora. Se houver mais de um candidato, a correspondência é feita um a um, pelo valor mais próximo, e o que sobrar gera automático com aviso de possível duplicata (FR-4.12).
- **FR-4.10** Todo provento é registrado pelo valor **líquido**, o que efetivamente caiu na conta: JCP e rendimentos de ETF após o IR retido, BDRs após câmbio e impostos no exterior.
- **FR-4.11** Amortização e restituição de capital devolvem capital: reduzem o preço médio do ativo e não contam como renda recebida (nem no total de renda, nem no push semanal).
- **FR-4.12** Quando a rotina encontra um evento para o qual já existe um provento manual compatível (mesmo ativo, carteira, CPF e data de pagamento), não gera o automático e avisa o usuário da possível duplicata, para que ele decida.
- **FR-4.13** Dividendos de BDR ficam fora da rotina automática neste ciclo, porque a agenda não traz o valor líquido em reais: o usuário os lança à mão (FR-4.1).
- **FR-4.14** A rotina é reconciliadora: quando a agenda corrige ou cancela um provento já lançado (valor, data-com, cancelamento), o Kerno ajusta ou remove os automáticos não travados e avisa o usuário. A CVM é a fonte-alvo da agenda; a Brapi segue como fonte secundária de proventos até um spike validar uma fonte CVM estruturada (proporção, custo atribuído, grupamento), e só então sai da agenda. Falha de uma fonte gera alerta ao time e nunca cancela um anúncio.

### F5 — Eventos corporativos

- **FR-5.1** Todo dia útil, de madrugada, o Kerno consulta a agenda de mercado e identifica desdobramentos, bonificações e grupamentos dos ativos que algum usuário possui.
- **FR-5.2** Para cada evento, o Kerno gera um lançamento para cada **carteira + CPF + corretora** que tinha o ativo no fim da data-com e calcula a nova quantidade sobre a posição desse CPF na corretora; uma carteira com o ativo em dois CPFs recebe dois lançamentos. Como o mesmo CPF + corretora + ativo fica numa única carteira (FR-2.4), o cálculo é o mesmo da corretora. Depois reconsolida cada carteira afetada.
- **FR-5.3** Desdobramento e grupamento não alteram o custo total da posição: o preço médio é ajustado na proporção inversa da quantidade.
- **FR-5.4** Bonificação soma ao custo total o custo atribuído informado pela empresa, e o preço médio é recalculado.
- **FR-5.5** A fração que não forma uma ação inteira na posição do CPF + corretora não entra na quantidade, e o custo proporcional dela sai do custo da posição e fica como fração pendente de leilão. Quando a empresa leiloa as frações, o usuário lança à mão o valor recebido, que é tratado como venda da fração contra esse custo.
- **FR-5.6** O usuário registra manualmente um evento corporativo informando ativo, tipo, data-com, proporção, CPF e corretora; o evento entra na carteira da posição na corretora (FR-2.4) ou, se ela ainda não existir, na escolhida pelo usuário. Eventos do histórico do Kinvo entram com origem **importado**, na carteira atribuída pela FR-1.4.
- **FR-5.7** Eventos seguem as mesmas regras dos proventos: corte da migração por CPF (FR-4.5) — como eventos não têm data de pagamento, a rotina aplica os eventos com data-com a partir de 5 dias úteis antes do corte, para não perder um evento creditado depois do fim do extrato —, recálculo, preservação do importado, chave de evento, trava de edição, aviso de duplicata e reconciliação com a agenda (FR-4.6 a FR-4.9, FR-4.12 e FR-4.14). Um evento que já veio no histórico importado nunca é reaplicado pela rotina: ele corresponde ao anúncio do mesmo ativo, tipo e proporção, na mesma carteira + CPF + corretora, quando a data do extrato cai entre a data-com e 5 dias úteis depois. Um evento importado sem anúncio correspondente impede o automático equivalente na mesma carteira + CPF + corretora e gera um aviso.
- **FR-5.8** Após ajustar as posições, o Kerno envia o push de evento corporativo (FR-8.4).

### F6 — Tela de lançamentos

- **FR-6.1** Uma tela lista todos os lançamentos do usuário: compras, vendas, proventos e eventos corporativos.
- **FR-6.2** O usuário filtra por período, carteira, CPF, corretora, ativo, classe, tipo de movimento, origem (manual, importado, automático) e marca **editado pelo usuário**, combinando filtros.
- **FR-6.3** O usuário edita qualquer campo de um lançamento, inclusive carteira, CPF e corretora, e exclui lançamentos. Mudar a carteira move juntos todos os lançamentos daquele CPF + corretora + ativo, inclusive proventos e eventos (FR-2.4).
- **FR-6.4** Editar ou excluir um lançamento dispara o recálculo dos proventos e eventos automáticos afetados e a reconsolidação das carteiras (FR-4.6).
- **FR-6.5** Cada lançamento mostra a sua origem e, quando for o caso, a marca **editado pelo usuário** (FR-4.8).
- **FR-6.6** Os avisos de possível duplicata (FR-1.14, FR-4.12) e as pendências de renda fixa (FR-1.15) ficam acessíveis a partir desta tela.
- **FR-6.7** Antes de excluir, o Kerno pede confirmação e informa o que será recalculado.
- **FR-6.8** O usuário seleciona vários lançamentos para excluí-los de uma vez ou para mudá-los de carteira (pela regra da FR-6.3), com um único recálculo ao final.

### F7 — Visão de todas as carteiras

- **FR-7.1** Um painel mostra o patrimônio total e, para cada carteira, valor, desempenho, alocação contra a meta e renda recebida no período.
- **FR-7.2** O painel compara o desempenho das carteiras pela rentabilidade ponderada no tempo (TWR, por cota), que neutraliza aportes e resgates, nos períodos mês, ano, 12 meses e desde o início. Regras:
  - proventos contam como retorno da carteira;
  - o cálculo começa no primeiro lançamento da carteira ("desde o início");
  - sem cotação histórica de um ativo numa data, o Kerno usa o último preço conhecido, e o período é marcado "sem cotação";
  - renda fixa fica fora do TWR neste ciclo, com o aviso "rentabilidade indisponível" para essa parcela.
- **FR-7.3** O usuário agrupa o painel por carteira, por CPF ou por tag.

### F8 — Notificações

- **FR-8.1** Toda sexta-feira, às 18h (horário de Brasília), o Kerno envia um push com o total de renda recebida na semana e a lista dos ativos que pagaram.
- **FR-8.2** Semana sem renda recebida não gera push.
- **FR-8.3** Tocar no push abre o detalhe da renda recebida na semana.
- **FR-8.4** Após ajustar posições por um evento corporativo, o Kerno envia um push informando o evento e que as posições já foram ajustadas.
- **FR-8.5** O usuário pode desligar cada tipo de push separadamente.
- **FR-8.6** Os pushes deste ciclo são notificações nativas do app Android e iPhone; a web não os recebe.

## Requisitos não funcionais

- **NFR-1 — Desempenho da importação:** carteira consolidada em até 30 s após a confirmação, para extratos de até ~2,2 mil linhas.
- **NFR-2 — Pontualidade das rotinas:** a rotina diária de proventos e eventos roda de madrugada em dias úteis do calendário B3 e termina antes da abertura do pregão.
- **NFR-3 — Correção financeira:** ganho de capital e renda recebida precisam estar corretos, mesmo fora da conferência com o Kinvo. Leitura do extrato (sinais, quantidades, proporções no texto), rateio, data-com, eventos corporativos, frações, preço médio, TWR e recálculo rejeitam entradas não finitas, nunca dividem por zero e convertem estados inválidos em estados explícitos antes da UI. Mudanças nesses cálculos exigem aprovação humana e teste ponta a ponta antes do merge.
- **NFR-4 — Idempotência:** reexecutar a rotina diária, o recálculo ou a importação do mesmo arquivo não cria lançamentos duplicados.
- **NFR-5 — Resiliência à agenda de mercado:** se a agenda de mercado estiver indisponível, a rotina tenta de novo no ciclo seguinte e processa o que ficou pendente, sem perder eventos, e alerta o time.
- **NFR-6 — Rastreabilidade:** todo lançamento registra a origem, a trava de edição e, quando importado, a sessão de importação.
- **NFR-7 — LGPD:** carteiras, lançamentos, proventos, eventos, sessões de importação, pendências de renda fixa e tokens de push entram no expurgo de conta e no expurgo por CPF. O arquivo xlsx enviado é descartado depois que a importação é processada. CPFs de menores seguem o consentimento já existente. Quando um CPF é expurgado, os lançamentos dele saem das carteiras que divide com outros CPFs, e as carteiras continuam com os demais.

## Escopo

**Dentro:** F1 a F8.

**Fora (backlog):**
- cálculo automático de juros de renda fixa, poupança e cupons (os dados de indexador e vencimento já são guardados);
- agente de IA de diagnóstico de problemas;
- exportação de lançamentos;
- transferência entre carteiras;
- sincronização contínua com o Kinvo e importação de outras plataformas (Gorila, Status Invest);
- câmbio e ativos no exterior além do que já existe;
- IR por CPF (inclusive preço médio fiscal por CPF).

## Visão

Com a base operacional confiável, o Kerno deixa de ser "mais um consolidador" e vira o lugar onde a família organiza o patrimônio por objetivo, e onde a IA e o Cerrado trabalham sobre dados em que o usuário confia. Os próximos passos naturais — cálculo automático de renda fixa, IR por CPF e importação de outras plataformas — reduzem, cada um, um pouco mais o custo de trocar.

## Questões em aberto

- **Base legal (LGPD) do CPF de outro adulto sem aceite dele** (UJ-4, FR-2.5). Responsável: Alex. Prazo: validar com o jurídico antes do lançamento público. Não bloqueia a arquitetura.
