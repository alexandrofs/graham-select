# Revisão regulatória de UX — Kerno (ux-Kerno-2026-12-06)

> **Escopo:** `DESIGN.md`, `EXPERIENCE.md`, `.memlog.md` e `mockups/*.png`, contra o PRD `prd-Kerno-2026-12-05`. Lentes: CVM (Res. 19/2021 — consultor; Res. 20/2021 — analista; Res. 30/2021 — suitability), códigos ANBIMA (publicidade/distribuição, como boa prática, já que o Kerno não é instituição aderente), LGPD (terceiros, menores, art. 14), CDC (arts. 6º III, 31, 37) e Decreto 7.962/2013.
> **Natureza:** revisão de design, **não é parecer jurídico**. Itens marcados **[JURÍDICO]** precisam de validação de advogado antes do lançamento público.
> **Referência:** revisão anterior em `../ux-graham-select-2026-11-21/review-regulatory.md`. O memlog registra que o "tratamento visual CVM" da identidade anterior **não foi herdado**. Várias proteções daquela rodada (disclaimer no ranking, vocabulário sem "Oportunidade", aviso de atraso de cotação, aceite de Termos no OAuth, declaração para menor) não reaparecem nos spines novos. Alguns achados abaixo são **regressões**.

## Veredito

**Não está pronto para lançamento público** por 3 blockers. O núcleo operacional (importação, lançamentos, proventos, eventos) tem postura factual e boa ("Editado por você", "rentabilidade indisponível", push sem chamada para aporte). O risco está nas superfícies analíticas herdadas (Kerno IA, Graham, Simular aporte), que nos mocks falam no imperativo sobre a carteira do usuário, e na landing, que mostra rentabilidade fictícia e afirmações sem lastro. O disclaimer, além disso, aparece longe do número que ele qualifica.

**Contagem:** 3 blocker · 9 major · 8 minor.

---

## Blocker (3)

### B1 — Kerno IA emite orientação personalizada de alocação ("direcione / considere direcionar")
- **Onde:** `mockups/inicio-mobile-dark.png` (card "Análise por IA"), `mockups/dashboard-web-dark.png` (card "Kerno IA"); `DESIGN.md` → Components → AI insight card; `EXPERIENCE.md` → Component Patterns (`ai-insight-card`).
- **Texto atual:** "…Considere direcionar os próximos aportes para Ações BR ou Internacional." / "Para reequilibrar sem giro tributário, direcione os próximos aportes para Ações BR ou Internacional."
- **Risco:** é um conselho sobre a carteira **deste** usuário, no imperativo e escrito pela plataforma. Isso se aproxima da definição de consultoria de valores mobiliários da Res. CVM 19/2021: orientação, recomendação ou aconselhamento personalizado. Se o conteúdo for tratado como recomendação, ele também atrai o dever de suitability da Res. CVM 30. "Sem giro tributário" acrescenta orientação fiscal. Na landing, o rodapé diz "O Kerno não realiza recomendação de investimento", e o card contradiz isso: o risco passa a ser também de oferta enganosa (CDC art. 37). A trava léxica da revisão anterior (regex pós-geração) não aparece nos spines novos. **[JURÍDICO]**
- **Correção:** o card descreve o desvio em relação à meta **que o usuário definiu** e não indica o que fazer. A ação fica com o usuário, pelo simulador.
  - Microcopy: "Renda Fixa está em 32,0%, **3,0 p.p. acima da meta de 30,0%** que você definiu para Aposentadoria. Abaixo da meta: Ações BR (−1,6 p.p.), FIIs (−1,4 p.p.)."
  - Rodapé do card (obrigatório, no próprio card): "Texto gerado por IA a partir das metas que você definiu. Descreve a carteira, não recomenda investimentos."
  - Link: "Simular aporte pela minha meta →".
  - Spine: acrescentar em Voice and Tone a regra "Kerno IA nunca usa verbos de ação dirigidos ao usuário (direcione, considere, aporte, compre, venda, reduza, aumente) nem menciona tributação". Reinstituir no backend a lista proibida (`direcion|consider[ae]|sugir|recomend|compr|vend|sobreponder|subponder|imperd|garantid|giro tribut`) com fallback para o texto descritivo. Registrar esse contrato no `EXPERIENCE.md`.

### B2 — Sugestão de aporte e Graham apresentados como indicação de ativos ("Oportunidades Graham", "preço justo", "mal avaliado")
- **Onde:** `mockups/landing-dark.png` / `landing-light.png` (card "Oportunidades Graham — Cálculo automático de preço justo e margem de segurança…"); `EXPERIENCE.md` #11 Sugestão de aporte, UJ-4 passo 5 ("ações mal avaliadas por Graham excluídas"), Voice and Tone ("a sugestão de aporte diz 'sugestão'"); PRD FR-3.3/FR-3.7.
- **Risco:** a sugestão de aporte devolve **tickers específicos e valores em R$** para a carteira do usuário. É a superfície mais próxima de recomendação individualizada (Res. CVM 19) e de juízo de valor sobre valor mobiliário (Res. CVM 20: "preço justo", "mal avaliado", "oportunidade"). O spine diz que a tela usa a palavra "sugestão", mas isso não basta. A defesa possível é ela ser uma **calculadora determinística parametrizada pelo usuário** (meta e notas dele, fórmula pública), e a UI precisa provar isso. "Oportunidade" já tinha sido apontado como High na revisão anterior: é regressão. **[JURÍDICO]**
- **Correção:**
  - Renomear a superfície para "**Simulação de aporte**". Título: "Distribuição do aporte pela sua meta". Botão: "Simular". Nunca "Sugestão", "Recomendação" ou "Onde investir".
  - Cabeçalho fixo acima do resultado: "Cálculo automático com as metas e notas que você definiu para *Aposentadoria*. O Kerno não avalia se estes ativos são adequados ao seu perfil e não recomenda compra."
  - Explicar o critério por linha: "ITUB4 — R$ 1.200,00 · leva Ações BR de 38,4% para 39,6% (meta 40,0%)".
  - Exclusão Graham, em linguagem matemática: "Fora da simulação: VALE3 — cotação acima do valor calculado pela fórmula de Graham (filtro ativo nas suas configurações)". Evitar "mal avaliado".
  - Landing: título do card "**Fórmula de Graham**". Texto: "Calcula o valor pela fórmula de Benjamin Graham (√22,5 × LPA × VPA) e a margem em relação à cotação, com os dados contábeis públicos de cada ação." Trocar "preço justo" por "valor pela fórmula de Graham" em todo o produto. Rodapé "Margem mínima: 25,0%" → "Margem configurável (ex.: 25%)".
  - Deixar o filtro Graham visível e desligável pelo usuário (reforça que o parâmetro é dele). Mock necessário para #11 (já listado em Open Questions 4).

### B3 — CPF de outro adulto sem aceite: base legal em aberto e declaração sem desenho de UX
- **Onde:** PRD FR-2.5, FR-2.14, FR-2.15 e "Questões em aberto"; `EXPERIENCE.md` UJ-4 passo 2 e #15 ("Titulares (CPFs + declaração)"). Não há microcopy, estado nem registro especificados.
- **Risco:** os dados patrimoniais de um terceiro identificado pelo CPF são tratados sem consentimento dele. A base legal candidata (legítimo interesse, art. 7º IX, ou execução de mandato, art. 7º V) depende de avaliação jurídica e, no caso do legítimo interesse, de LIA documentada. O próprio PRD diz "validar com o jurídico antes do lançamento público". FR-2.15 permite cadastrar o mesmo CPF em várias contas, o que abre espaço para abuso: alguém pode cadastrar o CPF de uma pessoa sem vínculo com ela. **[JURÍDICO — bloqueia lançamento público, não a arquitetura.]**
- **Correção (UX mínima, a confirmar com o jurídico):**
  - No cadastro de titular adulto, uma checkbox obrigatória, desmarcada por padrão, com texto versionado: "Declaro que administro os investimentos de **[Nome]** e tenho autorização dela para registrar no Kerno os dados de investimento ligados a este CPF. Ela pode pedir a exclusão desses dados a qualquer momento em kerno.app/privacidade." Gravar a versão do texto e o carimbo UTC.
  - Logo abaixo, uma linha informativa: "Só usamos este CPF para separar os lançamentos. Ele não é consultado em bureaus nem compartilhado."
  - Minimização: perguntar se o CPF completo é necessário. Se a função é separar titulares, um apelido + últimos dígitos pode bastar. Se o CPF for mantido, exibi-lo sempre mascarado (como no mock: "•***.123") e nunca revelar que ele existe em outra conta (FR-2.15).
  - Tornar o canal do titular (FR-2.14) uma superfície real: link "Privacidade" no rodapé da landing e em Perfil, com o formulário "Sou titular de um CPF cadastrado por outra pessoa".

---

## Major (9)

### M1 — Disclaimer longe do número e ausente nas superfícies analíticas
- **Onde:** `DESIGN.md` → Regulatory footnote ("discreto, ao fim de toda tela"); `inicio-mobile-dark.png` (rodapé só depois do card de IA, fora da primeira dobra); `carteira-lancamentos-mobile-light.png` ("RENTABILIDADE 12M +13,1%" sem rodapé visível); `landing-dark.png` (disclaimer na última linha, depois do rodapé de links, em mono 13 px).
- **Risco:** o contraste passa (5,6:1 dark; 9,2:1 light). O problema é **proximidade e destaque**. A boa prática ANBIMA e o dever de informação clara do CDC (art. 6º III, art. 31) pedem o aviso junto do dado de rentabilidade, e não no fim de uma rolagem longa. "O Kerno não realiza recomendação" só existe na landing, e não aparece onde há maior risco (Kerno IA, Graham, Simulação de aporte).
- **Correção:**
  - Regra no spine: em todo `kpi-tile`/hero que mostra rentabilidade, colocar um ícone ⓘ (alvo ≥44 px) ao lado do percentual, que abre: "Rentabilidade ponderada no tempo (TWR), com proventos, sem renda fixa. Rentabilidade passada não é garantia de rentabilidade futura." Manter o rodapé.
  - Criar o componente `regulatory-banner` (body-sm, `text-muted`, fundo surface, sem ícone de alerta), fixo no topo de Análises › Graham, Diagrama do Cerrado, Kerno IA e Simulação de aporte: "Ferramentas de cálculo sobre parâmetros definidos por você. O Kerno não é consultor nem analista de valores mobiliários e não recomenda investimentos."
  - Na landing, levar os avisos para logo abaixo do mockup do hero e manter a versão completa no rodapé.
  - Promover `regulatory-footnote` de `number-sm` (mono) para `body-sm`: texto corrido é Space Grotesk, segundo o próprio spine, e mono em caixa espaçada dificulta a leitura.

### M2 — Comparação com benchmark: escopo diferente (TWR sem RF vs CDI), "Alpha" e IBOV sem fonte
- **Onde:** `dashboard-web-dark.png` ("+14,2% vs CDI 11,9% · **Alpha: +2,30 p.p.**"; legenda "Carteira / CDI / IBOV"); `inicio-mobile-dark.png`; `landing-dark.png` (gráfico "Carteira +14,2% · CDI 11,9%" e "TESOURO IPCA+ … VAR. 12M +11,2%"); PRD FR-7.2 (renda fixa fora do TWR).
- **Risco:** a carteira exclui renda fixa (32% no exemplo) e mesmo assim é comparada ao CDI, que é benchmark de renda fixa. A comparação induz a erro (CDC art. 37 §1º). "Alpha" é termo técnico de retorno ajustado ao risco, e aqui é só uma subtração. A landing mostra variação de Tesouro IPCA+, que o produto diz não calcular. Benchmarks sem fonte, sem período e sem data.
- **Correção:**
  - Trocar "Alpha: +2,30 p.p." por "Diferença vs CDI: +2,3 p.p.".
  - Rótulo do KPI: "Rentabilidade 12M (sem renda fixa)". Quando houver RF, uma linha de apoio: "Renda fixa (R$ 410 mil, 32%) fora do cálculo."
  - Legenda do gráfico com fonte e período: "CDI acumulado (fonte: B3/BCB) e Ibovespa (fonte: B3), 06/12/2025–06/12/2026".
  - Comparar com benchmark só em períodos ≥ 12 meses ou "desde o início". Em 1M/6M/YTD, mostrar o benchmark sem o rótulo de diferença.
  - Landing: trocar a coluna "VAR. 12M" do Tesouro IPCA+ por "—" ou tirar a linha.
  - Validar com o jurídico se exibir IBOV exige licença de índice da B3. **[JURÍDICO]**

### M3 — Afirmações da landing sem lastro ou exageradas
- **Onde:** `landing-dark.png` / `landing-light.png`.
- **Risco (CDC art. 37; Código CONAR, art. 27 — comprovação):**
  - "74% das linhas de um extrato são proventos — o Kerno lança todos": o 74% vem do extrato de **um** usuário (PRD, Problema; SM-8) e é apresentado como regra geral. "Lança todos" é falso: proventos de renda fixa, poupança e cupons são só manuais (FR-4.1), e frações de leilão também (FR-5.5).
  - "Migração ativo a ativo em < 1 tarde" e "sem perder histórico ou precisão": o PRD admite diferenças por cotação do dólar e por renda fixa sem juros (FR-1.12), e linhas não importadas (FR-1.13).
  - "Seu patrimônio inteiro, com a precisão de um terminal": é exagero publicitário aceitável isoladamente, mas, junto do mockup "LIVE · B3", sugere dado em tempo real e exatidão garantida.
- **Correção:**
  - "Em extratos de quem investe em dividendos, a maioria das linhas é provento. O Kerno lança automaticamente os de ações, FIIs e ETFs." (Se o número for mantido, ele precisa de base amostral documentada e nota: "*Média de N extratos analisados em mm/aaaa.*")
  - "Migração pensada para caber numa tarde" (sem "<").
  - Hero: "Seu patrimônio inteiro, organizado com rigor de terminal." Subtítulo: "…e tenha proventos de ações e FIIs lançados automaticamente, com histórico preservado e diferenças explicadas."
  - Card 01: "Importação ativo a ativo do Kinvo, com conferência do preço médio e das datas." Tirar "ou planilhas antigas" se o ciclo só lê o Kinvo e a planilha B3.

### M4 — Rentabilidade fictícia na publicidade sem marcação de "ilustrativo"
- **Onde:** mockup do hero da landing (Patrimônio R$ 1.284.530,12; Carteira +14,2% vs CDI; WEGE3 +22,1%…).
- **Risco:** desempenho apresentado em peça publicitária sem aviso de que os números são fictícios pode ser lido como resultado obtido com o produto (CDC art. 37). Ativos reais com variação inventada também expõem a terceiros.
- **Correção:** um selo fixo sobre o mockup, "DADOS ILUSTRATIVOS", e legenda abaixo: "Valores fictícios, apenas para demonstrar a interface. Não representam resultados de usuários." De preferência, usar variações neutras e coerentes com o período ou trocar os tickers por "ATIVO A/B/C".

### M5 — "LIVE · B3" e "B3 / CVM Sync · ONLINE" sugerem tempo real e vínculo institucional
- **Onde:** hero da landing ("LIVE · B3"); `sync-status` em `DESIGN.md` e `dashboard-web-dark.png`.
- **Risco:** o nome de regulador (CVM) e de bolsa (B3) num selo "ONLINE" pode ser lido como integração oficial ou endosso. "LIVE" indica cotação em tempo real, mas cotações de varejo costumam ter atraso, e a redistribuição de market data da B3 é licenciada. O aviso de atraso intradiário, que era High na revisão anterior, não foi herdado (o spine só tem "Atualizado dd/mm hh:mm"). **[JURÍDICO: licença de dados B3 e uso de marca]**
- **Correção:** `sync-status` → "● Agenda de mercado · Atualizada 06/12 05:12" e, ao tocar: "Fontes: dados públicos da CVM e Brapi. Cotações com atraso de até 15 min durante o pregão." No hero, "LIVE · B3" → "EXEMPLO". Junto de "Atualizado dd/mm hh:mm", durante o pregão: "Cotações com atraso".

### M6 — Consentimento de menores citado, mas sem superfície no UX
- **Onde:** `EXPERIENCE.md` UJ-4 passo 2 ("segue o fluxo de consentimento de menores"); #15 Perfil; PRD FR-2.5, NFR-7.
- **Risco:** o art. 14 §1º da LGPD exige consentimento específico e em destaque de pelo menos um dos pais ou do responsável. O §6º exige informação clara sobre o tratamento. O spine não diz onde, quando nem com que texto o fluxo aparece. A landing promete "educação dos filhos", e isso torna o fluxo central para a proposta "Para famílias".
- **Correção:** acrescentar um passo explícito em #15 e no ponto de atribuição de CPF na importação. Quando a data de nascimento indicar menor de 18 anos, abrir um sheet (1 nível) com:
  - checkbox obrigatória: "Sou pai, mãe ou responsável legal de **[Nome]** e autorizo, em destaque, o tratamento dos dados de investimento ligados ao CPF dele(a) no Kerno, para consolidar a carteira da família."
  - link para "Como tratamos dados de menores";
  - registro da versão e do carimbo UTC.

  Ao completar 18 anos, avisar o responsável e oferecer passar a conta ao titular ou excluir os dados. [ASSUMPTION — validar com o fluxo existente do backend] **[JURÍDICO]**

### M7 — Push com valores e dados de terceiros na tela bloqueada
- **Onde:** `EXPERIENCE.md` Voice and Tone (push "Renda da semana: R$ 1.058,50 — HGLG11, KNRI11, PETR4"), UJ-2, UJ-5, #17; PRD F8.
- **Risco:** o push semanal soma a renda de **todos os CPFs** da conta, inclusive do cônjuge e de filhos menores, e aparece na tela bloqueada por padrão. Isso expõe dado patrimonial de terceiros a quem estiver perto do aparelho (LGPD art. 46, segurança). O conteúdo é transacional e não marketing, o que está bom, e deve continuar assim.
- **Correção:**
  - Padrão sem valor: "Renda da semana disponível — 3 ativos pagaram." Opção em Perfil › Notificações: "Mostrar valores nas notificações" (desligada por padrão).
  - Evento: "Desdobramento de HGLG11 — posições já ajustadas." (já está ok, sem valor).
  - Pedido de permissão do SO (após a primeira importação, já previsto) precedido de uma tela de contexto: "Avisamos às sextas quando houver renda recebida e quando um evento corporativo ajustar suas posições. Nada de ofertas."
  - Regra no spine: os pushes deste ciclo nunca contêm oferta, plano pago nem ativo que o usuário não tenha.

### M8 — Transparência da IA e fluxo de dados para o provedor não especificados
- **Onde:** `EXPERIENCE.md` #14 Kerno IA, `ai-insight-card`; ausência de qualquer menção ao sanitizador LGPD da revisão anterior.
- **Risco:** o usuário não é informado de que o texto é gerado por IA (transparência; boa prática ANPD). Também não sabe se os dados da carteira, inclusive dos CPFs de terceiros e de menores, vão para um provedor externo (LGPD arts. 6º VI, 33, se houver transferência internacional).
- **Correção:**
  - Pill "GERADO POR IA" ao lado de "DIAGNÓSTICO".
  - No primeiro uso: "O Kerno IA analisa a alocação desta carteira sem enviar nomes, CPFs ou corretoras ao provedor de IA. Pode conter imprecisões; confira os números na carteira."
  - Spine: registrar que o prompt só leva percentuais por classe e metas (sem PII nem CPF de terceiros) e que existe um toggle "Usar Kerno IA" em Perfil. **[JURÍDICO: transferência internacional]**

### M9 — Landing sem identificação do fornecedor e cadastro sem aceite de Termos/Privacidade
- **Onde:** rodapé de `landing-dark.png` ("© 2025 Kerno Terminal. Todos os direitos reservados." — sem razão social, CNPJ ou contato); UJ-1 passo 1 ("cria a conta") sem aceite especificado.
- **Risco:** o Decreto 7.962/2013 (art. 2º) exige razão social, CNPJ, endereço e contato em sites que vendem serviço (há plano pago). O aceite de Termos e Política no cadastro (Critical na revisão anterior) não foi reespecificado.
- **Correção:**
  - Rodapé: "Kerno Tecnologia Ltda. · CNPJ 00.000.000/0001-00 · [endereço] · contato@kerno.app · Privacidade · Termos · Canal do titular de dados".
  - Abaixo do CTA de cadastro (Google/OAuth): "Ao continuar, você aceita os **Termos de Uso** e declara ciência da **Política de Privacidade**." Gravar a versão e o UTC.

---

## Minor (8)

### m1 — Frase de rentabilidade passada fora do padrão de mercado
- **Onde:** `regulatory-footnote`.
- **Correção:** usar a redação consagrada: "Rentabilidade passada não é garantia de rentabilidade futura."

### m2 — Diagnóstico inconsistente e fora de contexto
- **Onde:** o mobile diz "3 p.p.", o web diz "+4,0 p.p." para o mesmo cenário (Renda Fixa 32%). Os dois cards aparecem com "Todas as carteiras" selecionado, mas citam a meta de Aposentadoria, o que contradiz `EXPERIENCE.md` (análises exigem uma carteira específica, FR-3.4).
- **Correção:** com "Todas", o card mostra "Escolha uma carteira para ver o diagnóstico em relação à meta dela." e não gera texto. Número sempre com uma casa e com a meta explícita.

### m3 — "Aderência ao plano: 91%" / "Aderência ao alvo: 94,2%" sem definição
- **Risco:** métrica proprietária sem explicação. Pode ser lida como nota de qualidade da carteira.
- **Correção:** ⓘ com: "Quanto da carteira está alocado conforme a meta que você definiu (100% = igual à meta)." Rótulo: "Aderência à sua meta".

### m4 — Renda recebida bruta ou líquida não informada
- **Onde:** card "Renda recebida", push semanal, landing "Renda recebida 12M".
- **Risco:** JCP tem IR retido na fonte. Somar bruto e líquido sem dizer qual é qual compromete a informação clara (CDC art. 6º III) e a conferência com a corretora.
- **Correção:** micro-label "LÍQUIDA DE IR RETIDO" (ou "BRUTA") e, no detalhe da semana, coluna "IR retido" para JCP. Decidir no PRD.

### m5 — CPF mascarado só no mock
- **Onde:** `DESIGN.md` → Ledger row diz "CPF mascarado", mas sem padrão definido. Seletor de titular, sheet de titulares e exportações não especificados.
- **Correção:** fixar o padrão "•••.•••.•••-23" (só os 2 dígitos verificadores) em toda a UI, leitores de tela inclusive ("CPF final 23"). CPF completo só na tela de edição do titular, atrás de "Mostrar".

### m6 — Convite para o plano pago sem informações obrigatórias de oferta
- **Onde:** #16 (spine-only).
- **Correção:** o convite mostra preço, periodicidade, renovação automática e como cancelar antes do CTA (CDC art. 31; Decreto 7.962 art. 4º). Microcopy: "Kerno Pro — R$ xx/mês, renovação mensal automática. Cancele quando quiser em Perfil › Plano."

### m7 — Ano do copyright e versão expostos
- **Onde:** "© 2025" na landing de 2026-12; "Kerno Terminal v2.4" no dashboard.
- **Correção:** copyright dinâmico. "Kerno Terminal" no rodapé é nome de design system, não marca pública: usar "Kerno".

### m8 — Diagrama do Cerrado: "Avalie governança, lucros consistentes…"
- **Onde:** card da landing.
- **Risco:** leve, mas sugere que o Kerno avalia empresas.
- **Correção:** "Dê notas aos seus ativos com critérios que você escolhe (governança, lucros, endividamento) e transforme-as em metas de alocação."

---

## Matriz resumida

| Domínio | Norma | Status | Ação principal |
|---|---|---|---|
| Recomendação personalizada | Res. CVM 19/2021; Res. CVM 30/2021 | **Não conforme** | B1, B2 — linguagem descritiva, simulação parametrizada pelo usuário, banner em Análises |
| Juízo sobre valor mobiliário | Res. CVM 20/2021 | **Não conforme** | B2 — tirar "oportunidade", "preço justo", "mal avaliado" |
| Publicidade e claims | CDC arts. 6º III, 31, 37; CONAR; boa prática ANBIMA | **Parcial** | M3, M4, M1, m1 |
| Benchmarks e rentabilidade | CDC art. 37; boa prática ANBIMA | **Parcial** | M2 |
| Dados de mercado e marca | Licenciamento B3; uso de nome CVM | **A validar** | M5 |
| Terceiros adultos | LGPD arts. 7º, 9º, 18 | **Em aberto** | B3 |
| Menores | LGPD art. 14 | **Parcial** | M6 |
| Notificações | LGPD art. 46 | **Parcial** | M7 |
| IA | LGPD arts. 6º, 33; transparência | **Não especificado** | M8 |
| Identificação e aceite | Decreto 7.962/2013; LGPD art. 8º | **Não conforme** | M9, m6 |

## Itens para o jurídico

1. Enquadramento do Kerno IA e da Simulação de aporte fora das Res. CVM 19/20 com a linguagem proposta (B1, B2).
2. Base legal e texto da declaração para CPF de adulto sem aceite, incluindo LIA se a base for legítimo interesse (B3, questão aberta do PRD).
3. Texto do consentimento parental e conduta aos 18 anos (M6).
4. Licença de cotações/índices B3 e uso dos nomes "B3" e "CVM" na UI (M2, M5).
5. Transferência internacional de dados para o provedor de IA (M8).
6. Comprovação do dado "74%" se ele for mantido na landing (M3).
