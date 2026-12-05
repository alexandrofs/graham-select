---
title: "Addendum: Kerno — Gestão Operacional de Carteiras"
status: "final"
author: "Alex"
related: "./brief.md"
created: "2026-12-05"
updated: "2026-12-05"
---

# Addendum: Kerno — Gestão Operacional de Carteiras

## Panorama competitivo (pesquisa web em 2026-12-05)

> Fontes de terceiros; itens [NC] não foram confirmados. A central de ajuda oficial do Kinvo não estava acessível.

### Kinvo
- **Carteiras:** tem várias carteiras, por estratégia ou objetivo, com metas por carteira. A importação vai para a carteira selecionada. Importar na carteira errada gera duplicatas que só o suporte corrige. Não se sabe se o mesmo ativo pode estar em mais de uma carteira [NC].
- **Multi-CPF:** nenhuma evidência. O fluxo conecta um CPF à B3; o "consultor" é um terceiro autorizado, não multi-CPF [NC].
- **Proventos:** agenda e notificação de dividendos, JCP e rendimentos; parecem automáticos para ações e FIIs via B3. Come-cotas às vezes é manual. Há reclamações de proventos desatualizados.
- **Eventos corporativos** (desdobramento, bonificação, grupamento): sem documentação pública. O suporte corrige caso a caso com ajustes manuais.
- **Importação:** B3 (ações, ETFs, FIIs, BDRs, Tesouro), Open Finance e conexões BTG, Itaú, XP e Órama. A sincronização com o CEI foi descontinuada em 2022. Renda fixa privada é manual ou via conexão direta; cripto não é consolidado.
- **Exportação:** relatórios em PDF e Excel só no Premium. Formato e colunas não confirmados [NC].
- **Preço:** Premium a R$ 179,90/ano; Free limitado a ~10 ativos detalhados (fonte ligada ao BTG, controlador do Kinvo).
- **Notas:** App Store 4,5 (~19 mil avaliações), Google Play ~3,8, Reclame Aqui 6,2–7,4.
- **Principais dores:** sincronização B3/BTG instável (valores inflados, duplicatas), perda de histórico depois de atualizações, migração forçada para Open Finance, suporte lento ou só por bot.
- **O que retém usuários:** interface simples, consolidação de várias corretoras, relatórios e benchmarks.

### Concorrentes
- **Gorila:** várias carteiras, B3 por consentimento; a IA importa notas de corretagem, planilhas e prints.
- **Investidor10:** gerenciador gratuito, B3 só no PRO (~R$ 238,80/ano); dividendos automáticos.
- **TradeMap:** B3 automática com atraso de ~2 dias úteis, além de cadastro manual (inclui cripto e renda fixa); planos de R$ 25 a R$ 290/mês.
- **Status Invest:** integração B3 nos planos pagos; carteira montada a partir das transações.
- **Smartfolio/Meus Dividendos:** importação B3 por carteira de destino, com "Desfazer" por sessão de importação; não deduplica; um CPF por conta; carteiras de família isoladas.

### Lacunas observadas no mercado
- Nenhum concorrente documenta tags como alternativa a carteiras.
- Nenhum oferece seleção de ativos item a item na importação.
- Multi-CPF real é raro: a família fica em carteiras isoladas.
- Eventos corporativos e correções de importação acabam no suporte.

## Estrutura do extrato do Kinvo ("Extrato Carteira", xlsx; análise em 2026-12-05)

> Só a estrutura do arquivo real do Alex; nenhum valor foi copiado. O arquivo não foi versionado.

- **Formato:** uma aba ("Extrato"), cabeçalho na linha 1 e cerca de 2,2 mil linhas cobrindo vários anos. Os acentos do cabeçalho chegam corrompidos, então o parser precisa ser tolerante a encoding.
- **Colunas:** Data (texto `dd/mm/aaaa`), Produto (nome livre, 88 distintos), Tipo, Descrição, Instituição, Conexão (vazia), Valor, Quantidade, Custo (raro), Câmbio (vazio) e Valor Total.
- **Tipo (9 valores):** Ação, BDR, Fundo Imobiliário, Tesouro Direto, Renda Fixa Pós-Fixada, Fundo, Previdência, Poupança e Conta Corrente. As quatro últimas não existem nas cinco macroclasses atuais do Kerno.
- **Descrição (movimento, inclusive eventos):** Aplicação, Resgate, Dividendos, Juros sobre capital, Rendimentos, Aniversário (poupança), `Bonificação X%`, `Desdobramento 1 para N` e `Grupamento N para 1`. Bonificação, desdobramento e grupamento vêm parametrizados no próprio texto.
- **Sinais:** todos os valores são positivos. A direção sai da Descrição.
- **Instituição:** grafias inconsistentes para a mesma casa (ex.: "Banco Inter" e "BANCO INTER "; "Clear Corretora" e "Clear CTVM S/A"). É preciso normalizá-las.
- **Proporção:** cerca de 74% das linhas são proventos ou rendimentos (rendimentos de FII, aniversário da poupança, dividendos, JCP). Compra e venda são minoria. Uma migração sem suporte a proventos perderia a maior parte do histórico.
- **O que falta no arquivo:**
  - **CPF:** não há coluna; o titular precisa ser atribuído na importação.
  - **Carteira:** também não há coluna.
  - **Ticker:** só o nome do produto, que precisa ser mapeado.
  - **Renda fixa:** sem taxa, indexador nem vencimento.

## Notas para PRD e arquitetura (capturadas no discovery)

- **Metas por carteira:** hoje `allocation_goals` e `graham_recommendations` têm escopo de tag (changelog 31). É preciso migrar o escopo para carteira e definir o destino das metas por tag que já existem.
- **Carteira com vários CPFs:** o CPF do lançamento é o titular legal, que importa para IR e LGPD; a carteira representa a intenção do investidor. Carteiras com CPF de menor reaproveitam o consentimento de menores (changelog 43).
- **Rotina de consolidação de proventos:** usa `dividend_announcements` como fonte de eventos de mercado, cruza com a posição de cada carteira e CPF na data-com e gera os lançamentos. É um cálculo financeiro e passa pelas regras de aprovação humana e E2E do AGENTS.md.
