---
title: "Product Brief: Kerno — Gestão Operacional de Carteiras"
status: "final"
created: "2026-12-05"
updated: "2026-12-05"
author: "Alex"
related: "../brief-graham-select-2026-11-21/brief.md"
---

# Product Brief: Kerno — Gestão Operacional de Carteiras

## Resumo executivo

O Kerno vai ao mercado disputando usuários com o Kinvo. O Kerno já oferece a inteligência que falta ao Kinvo: análise por IA, Diagrama do Cerrado e oportunidades de valor Graham. Falta a base operacional que faz alguém **trocar de app**: trazer o histórico inteiro sem esforço, organizar o patrimônio em carteiras com objetivos próprios e confiar nos números, inclusive nos proventos.

Este ciclo entrega essa base em cinco frentes:
1. migração em um único passo a partir do extrato do Kinvo, com seleção dos ativos a importar;
2. carteiras com nome, cada uma com suas metas, que podem reunir ativos de vários CPFs;
3. proventos e eventos corporativos ligados aos ativos, com uma rotina que gera os lançamentos de proventos nas carteiras certas;
4. uma tela de lançamentos com filtros, edição e exclusão;
5. uma visão consolidada de todas as carteiras.

Este brief complementa o brief do Kerno 2.0 (2026-11-21), que trata de marca, design system, Cerrado e mobile. O que ele descreve é pré-requisito para o lançamento público do aplicativo.

## O problema

**Migrar é caro.** Quem usa o Kinvo há anos tem milhares de movimentações. No extrato real analisado, cerca de 74% das linhas são proventos e rendimentos; compras e vendas são minoria. Hoje o Kerno importa só a planilha da B3, a nota SINACOR e o Open Finance. Ele não lê o Kinvo, importa tudo ou nada e não tem como registrar proventos do usuário. Um migrante chegaria com o patrimônio incompleto e o histórico de renda zerado, e a primeira impressão seria a de que o Kerno está errado.

**O patrimônio real não cabe numa lista única.** Investidores separam o dinheiro por objetivo (aposentadoria, filhos, reserva) e por titular. O caso do Alex mostra isso: ele compra ativos usando a conta da filha para um objetivo que é dele. Hoje as tags do Kerno funcionam como "carteiras virtuais" ligadas ao ticker. Elas não dividem quantidade: não dá para representar 60 PETR4 numa carteira e 40 em outra, e as somas não fecham com o patrimônio.

**Dados errados sem correção possível.** As principais reclamações contra o Kinvo são valores inflados, duplicatas, proventos desatualizados e histórico alterado depois de atualizações, com correção só pelo suporte. No Kerno, a edição e a exclusão de lançamentos existem no backend, mas a única tela é uma lista sem filtros dentro do painel de upload. Desdobramentos, bonificações e grupamentos são ignorados, e a posição fica errada depois de cada um.

## A solução

**1. Migração do Kinvo em um passo.** O usuário envia o extrato do Kinvo (xlsx). O Kerno mostra uma prévia agrupada por ativo, e o usuário:
- escolhe o que importar;
- define o CPF titular e a carteira de destino, já que o arquivo não traz nenhum dos dois;
- confirma o mapeamento de produto para ativo.

Todos os tipos do Kinvo (poupança, fundo, previdência, conta corrente, Tesouro, CDB, ações, BDRs e FIIs) entram nas cinco macroclasses atuais, com subtipo; os que não são de renda variável vão para Renda Fixa. Proventos e eventos do histórico entram com a origem **importado**. A sessão de importação pode ser desfeita por inteiro, como no Smartfolio.

**2. Carteiras como recipientes.** Cada lançamento pertence a uma carteira e a um CPF. Uma carteira pode reunir ativos de vários CPFs, e o mesmo ativo pode estar em várias carteiras com quantidades diferentes. A soma das carteiras é o patrimônio. **Metas de alocação e o Diagrama do Cerrado passam a ser por carteira**, e a sugestão de aporte responde "onde colocar o dinheiro *desta* carteira". As tags continuam como lente transversal, servindo só de filtro e agrupamento entre carteiras e CPFs.

**3. Proventos e eventos ligados aos ativos.** Uma estrutura de proventos por ativo alimenta uma rotina de consolidação com estas regras:
- **Direito:** tem direito quem tinha a posição no fim da **data-com**. O lançamento é feito na data de pagamento, **rateado** pela quantidade de cada combinação de carteira e CPF.
- **Lançamento direto:** o lançamento gerado entra sem confirmação, e o usuário corrige se precisar.
- **Corte da migração:** o histórico importado vale até a data da migração, e a rotina só gera lançamentos dali em diante.
- **Recálculo:** quando um dado do passado muda, o Kerno apaga e recria os lançamentos automáticos a partir da data alterada. O recálculo também substitui proventos importados, mas só quando a agenda de mercado tem o evento correspondente para recriá-los. Sem evento na agenda (FIIs e BDRs antigos, poupança e renda fixa), o lançamento importado é preservado e o histórico nunca se perde. Um lançamento automático que o usuário editou deixa de ser automático, e o recálculo não mexe mais nele: o usuário tem a última palavra.
- **Eventos corporativos:** desdobramentos, bonificações e grupamentos da agenda de mercado ajustam a quantidade automaticamente, com a mesma regra de data-com e rateio.

Proventos de renda fixa (poupança, CDB, cupons) são lançados à mão por enquanto.

**4. Tela de lançamentos.** Lista todos os lançamentos, com filtros por período, carteira, CPF, ativo, classe, tipo de movimento e origem (manual, importado ou automático), além de edição e exclusão. É o lugar onde o usuário corrige o próprio dado, sem depender do suporte.

**5. Visão de todas as carteiras.** Um painel consolidado com o patrimônio total e cada carteira com valor, alocação contra a meta e proventos do período. Pode ser agrupado por carteira, por CPF ou por tag.

## O que diferencia

- **Carteiras por objetivo com vários CPFs na mesma carteira.** Segundo a pesquisa, os concorrentes isolam a família em carteiras separadas.
- **Seleção item a item na importação.** Nenhum concorrente pesquisado documenta isso.
- **Proventos automáticos por carteira com regra de data-com explícita, mais uma tela de correção.** Isso responde à maior dor dos usuários do Kinvo: números em que não dá para confiar nem corrigir.
- **IA, Cerrado e Graham já em produção.** O Kinvo não tem esses recursos.

O diferencial é de execução e integração, não tecnológico: o Kinvo pode copiar qualquer item isolado. A aposta está na combinação e na confiabilidade.

## Para quem

O investidor pessoa física de longo prazo que hoje usa o Kinvo (ou planilha) e gerencia o patrimônio da família: dele, do cônjuge e dos filhos, inclusive contas de menores, distribuído por objetivos. Para ele, sucesso é migrar numa tarde, ver o patrimônio bater e não precisar mais lançar provento de FII à mão.

## Critérios de sucesso

- O Alex migra o próprio extrato do Kinvo (cerca de 2,2 mil linhas, 9 tipos de ativo e vários CPFs) e o patrimônio por classe fica a menos de 1% do mostrado no Kinvo na mesma data.
- Zero proventos duplicados entre o histórico importado e a rotina automática.
- Proventos de ações e FIIs da agenda de mercado aparecem nas carteiras corretas até D+1 após o pagamento, sem intervenção.
- Para quem migra, o tempo do upload até a carteira conferida fica abaixo de 30 minutos.

## Escopo

**Dentro:**
- importação do extrato do Kinvo (xlsx) com prévia, seleção, atribuição de CPF e carteira, e desfazer;
- cadastro de carteiras, com lançamentos ligados a carteira e CPF;
- metas e Cerrado por carteira;
- tipo de provento por classe;
- lançamento manual de proventos e eventos;
- rotina de consolidação de proventos da agenda de mercado, com recálculo;
- tela de lançamentos com filtros, edição e exclusão;
- visão de todas as carteiras;
- migração dos dados atuais: lançamentos sem carteira e metas por tag.

**Fora (backlog):**
- cálculo automático de juros de renda fixa, poupança e cupons;
- sincronização contínua com o Kinvo;
- importação de outras plataformas (Gorila, Status Invest);
- câmbio e ativos no exterior além do que já existe;
- IR sobre proventos.

## Visão

Com a base operacional confiável, o Kerno deixa de ser "mais um consolidador" e vira o lugar onde a família organiza o patrimônio por objetivo, e onde a IA e o Cerrado trabalham sobre dados em que o usuário confia. Os próximos passos naturais são o cálculo automático de renda fixa, IR por CPF e a importação de outras plataformas, cada um reduzindo um pouco mais o custo de trocar.
