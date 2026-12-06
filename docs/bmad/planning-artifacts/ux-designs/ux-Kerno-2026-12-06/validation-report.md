# Relatório de Validação — Kerno

- **DESIGN.md:** `docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/DESIGN.md`
- **EXPERIENCE.md:** `docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/EXPERIENCE.md`
- **Gerado em:** 2026-12-06T14:51:54Z

## Veredito geral

O par está bem estruturado e quase todo rastreável. Todas as cores têm hex e par light/dark, todas as referências `{path.to.token}` resolvem, as cinco UJs do PRD aparecem com protagonista, passos numerados e clímax, e as decisões do memlog estão refletidas na maior parte. Duas combinações de cor, porém, contradizem o piso WCAG 2.2 AA fixado no memlog: o texto do origin-badge no dark e as barras `data-neutral`. Há lacunas de superfície e de estado em áreas financeiras sensíveis (reconciliação da agenda, criação de carteira/CPF na importação, bordas da sugestão de aporte) e faltam specs dos componentes transversais (banner, dialog, bottom sheet). Nada exige refazer o trabalho, mas tudo precisa ser resolvido antes de `status: final`.

Os revisores extras mudam o quadro de “quase pronto” para “não lançável como está”. A lente regulatória encontra três bloqueios que o rubric só tocou de leve: a Kerno IA e a Sugestão de aporte falam no imperativo sobre a carteira do usuário (risco Res. CVM 19/20), e o CPF de outro adulto entra sem aceite nem desenho de declaração (LGPD) — várias proteções da rodada 2026-11-21 regrediram. A lente de acessibilidade acrescenta um bloqueio semântico que nenhuma paleta resolve: negativos com U+2212 podem ser lidos como positivos por leitores de tela, e o Flutter web não expõe semântica sem `ensureSemantics()`. O trabalho de spine é sólido; o que falta é contrato de linguagem, semântica e consentimento.

## Vereditos por categoria

- Cobertura de fluxos — adequate
- Completude de tokens — thin
- Cobertura de componentes — thin
- Cobertura de estados — thin
- Cobertura de referências visuais — adequate
- Bloat e sobrespecificação — strong
- Disciplina de herança — adequate
- Aderência de forma — adequate

**Contagem total:** 7 críticos · 29 altos · 0 médios · 29 baixos (65 achados).

## Achados por severidade

### Crítico (7)

**[Rubric · Completude de tokens]** R-B1 — Texto do origin-badge no dark reprova AA (4,40:1) (§ DESIGN.md L178–184, L407; tabela de contraste L330–345)  
#7C8B9E sobre #1E2630 ≈ 4,40:1, abaixo de 4,5:1 para texto de 13px. O badge aparece em toda linha de lançamento (FR-6.5) e contradiz o memlog L19 e EXPERIENCE L149.  
Correção: Clarear o texto do badge no dark (token `origin-badge-text` ≈ #8A99AC) ou usar fill transparente com borda hairline; incluir o par na tabela de contraste.

**[Rubric · Completude de tokens]** R-B2 — Barras `data-neutral` abaixo de 3:1 nos dois temas (§ DESIGN.md L30, L47, L245–247, L402; EXPERIENCE.md L149)  
As barras dos meses anteriores em Renda recebida informam valor (1.4.11): ≈1,7:1 no dark e ≈1,4:1 no light. Os tokens estão marcados `[ASSUMPTION]` e não foram decididos no memlog.  
Correção: Subir `data-neutral` para ≥3:1 (dark ≈ #5A6878; light ≈ #8492A6) ou acrescentar rótulo/contorno por barra; registrar no memlog e na tabela de contraste.

**[Acessibilidade]** A-B1 — Texto do origin-badge reprova no dark (4,40:1) — 1.4.3 (§ DESIGN.md `components.origin-badge`)  
#7C8B9E sobre #1E2630 dá 4,40:1 em toda `ledger-row`. A tabela de contraste nem lista o par. (Mesmo achado que R-B1.)  
Correção: Token `badge-text` #8796A9 (5,07 sobre hairline), ou fill transparente com borda hairline (5,18), ou subir `text-muted` para #8292A5. Acrescentar o par à tabela.

**[Acessibilidade]** A-B2 — Valores negativos podem ser lidos como positivos por leitores de tela — 1.3.1, 1.4.1, 4.1.2 (§ DESIGN.md Colors; EXPERIENCE.md Accessibility Floor)  
O sinal tipográfico − (U+2212) é ignorado ou lido em inglês. Em produto financeiro, isso inverte o significado. O exemplo do spine “R$ 1.284.530 reais e 12 centavos” ainda duplica a moeda.  
Correção: Exigir `Semantics(label:)` gerado por um formatador único (“menos 0,37 por cento”), proibir leitura do texto cru de números com sinal, testar +, −, zero e NaN, e corrigir o exemplo.

**[Regulatório]** G-B1 — Kerno IA emite orientação personalizada de alocação (“direcione / considere direcionar”) [JURÍDICO] (§ `mockups/inicio-mobile-dark.png`, `mockups/dashboard-web-dark.png`; DESIGN.md AI insight card; EXPERIENCE.md `ai-insight-card`)  
Conselho no imperativo sobre a carteira deste usuário, escrito pela plataforma: aproxima-se de consultoria (Res. CVM 19) e atrai suitability (Res. CVM 30). “Sem giro tributário” adiciona orientação fiscal. Contradiz o rodapé da landing (“não realiza recomendação”) — risco de oferta enganosa (CDC art. 37). A trava léxica da revisão anterior sumiu.  
Correção: Card descreve o desvio em relação à meta que o usuário definiu, sem indicar ação; rodapé obrigatório no card; link “Simular aporte pela minha meta →”; regra em Voice and Tone proibindo verbos de ação e menção tributária; lista proibida no backend com fallback descritivo.

**[Regulatório]** G-B2 — Sugestão de aporte e Graham apresentados como indicação de ativos (“Oportunidades”, “preço justo”, “mal avaliado”) [JURÍDICO] (§ `mockups/landing-*.png`; EXPERIENCE.md #11, UJ-4 passo 5, Voice and Tone; PRD FR-3.3, FR-3.7)  
Tickers específicos e valores em R$ para a carteira do usuário: a superfície mais próxima de recomendação individualizada (Res. CVM 19) e de juízo de valor (Res. CVM 20). Chamar de “sugestão” não basta. “Oportunidade” já era High na revisão anterior: regressão.  
Correção: Renomear para “Simulação de aporte”, cabeçalho fixo explicando que o cálculo usa metas e notas do usuário, critério por linha, exclusão Graham em linguagem matemática, “valor pela fórmula de Graham” em vez de “preço justo”, filtro visível e desligável.

**[Regulatório]** G-B3 — CPF de outro adulto sem aceite: base legal em aberto e declaração sem desenho de UX [JURÍDICO] (§ PRD FR-2.5, FR-2.14, FR-2.15; EXPERIENCE.md UJ-4 passo 2, #15)  
Dados patrimoniais de terceiro identificado por CPF sem consentimento; base legal depende de avaliação (e de LIA, se legítimo interesse). FR-2.15 permite o mesmo CPF em várias contas, abrindo espaço para abuso. Bloqueia lançamento público, não a arquitetura.  
Correção: Checkbox obrigatória com texto versionado e carimbo UTC, linha de minimização, CPF sempre mascarado sem revelar existência em outra conta, e canal do titular (FR-2.14) como superfície real em Perfil e na landing.

### Alto (29)

**[Rubric · Cobertura de fluxos]** R-M2 — Criação de carteira/CPF durante a atribuição na importação não especificada (§ EXPERIENCE.md L56 (#10), UJ-4 L196–197; PRD FR-1.4, FR-1.11, FR-2.5, FR-2.10)  
O passo 1 da UJ-4 atribui carteira e titular por corretora antes de o passo 2 cadastrar o CPF da esposa. O spine não diz se a importação cria carteira/CPF inline, onde fica a declaração de administração nem como o convite #16 preserva a atribuição.  
Correção: Detalhar em #10 as ações “+ Nova carteira” / “+ Novo titular” inline (com declaração FR-2.5 e fluxo de menores), reordenar a UJ-4 e declarar que o convite #16 preserva o estado da prévia.

**[Rubric · Cobertura de fluxos]** R-M9 — Superfícies sem entrada: autenticação/onboarding e edição de carteira/meta (§ EXPERIENCE.md UJ-1 L165, IA L45–63, #3 L49; PRD FR-2.1, FR-3.1, FR-3.5)  
A UJ-1 passa por criação de conta sem superfície na IA. Criar/renomear carteira e definir meta por macroclasse aparecem só como verbo; a UJ-4 pressupõe a meta já definida.  
Correção: Acrescentar “Entrar/Criar conta” e “Editor de carteira (nome, objetivo, meta por macroclasse)” à tabela de superfícies e ligá-los à UJ-4, ou abrir Open Question se a jornada não existir no PRD.

**[Rubric · Completude de tokens]** R-M3 — Tokens de componente em prosa, não resolvíveis, e sem variante light (§ DESIGN.md L162–177, L190–195, L242, L253, L256)  
`pill-tinted`, `nav-item-active`, `line-chart.area`, `allocation-bar.segments` e `allocation-meta-row.fill` usam opacidades e cores em prosa. `card`, `global-selector`, `bottom-nav`, `sidebar-nav`, `text-input` e `dropdown-menu` só referenciam tokens dark. Quem gera `ThemeData` não consegue resolver.  
Correção: Criar tokens de opacidade (`opacity.tint-dark`, `opacity.tint-light`, `opacity.tint-border`), listar segmentos como referências e declarar que `{colors.x}` em componente resolve para `{colors.x-light}` no tema claro, com exceções explícitas.

**[Rubric · Cobertura de componentes]** R-M4 — Componentes transversais sem spec visual nem comportamental (§ EXPERIENCE.md L98, L103, L107, L115–133, L141, L56; DESIGN.md L400, L417)  
Banner, dialog de confirmação, bottom sheet, skeleton, faixas “Recalculando…”/“Sem conexão”, selo “Somente leitura”, barra de seleção múltipla, toggle, botão destrutivo `[ASSUMPTION]`, dropzone, progresso por etapa e hero de patrimônio não têm linha em DESIGN.Components nem em EXPERIENCE.Component Patterns. Banner e dialog sustentam FR-6.6, FR-6.7 e FR-1.11.  
Correção: Adicionar `banner`, `dialog`, `bottom-sheet`, `skeleton`, `status-strip`, `selection-action-bar`, `toggle`, `file-dropzone`, `step-progress`, `button-destructive`, `readonly-badge` e `hero-patrimonio` ao frontmatter e às duas seções.

**[Rubric · Cobertura de estados]** R-M1 — Avisos de reconciliação da agenda sem superfície (§ EXPERIENCE.md IA L45–63, State Patterns L127–128; PRD FR-4.14, FR-5.7)  
Quando a agenda corrige ou cancela provento/evento já lançado, o PRD exige avisar o usuário. Nenhuma superfície, estado ou jornada cobre isso; o lançamento muda “sozinho”, contra o princípio de confiança.  
Correção: Criar o estado “Provento/evento ajustado pela agenda” em Lançamentos (banner da família de #7, valor anterior → novo e motivo), ligá-lo à UJ-3 ou UJ-5 e declarar se gera push.

**[Rubric · Cobertura de estados]** R-M5 — Estados de borda ausentes em superfícies financeiras e de importação (§ EXPERIENCE.md State Patterns L111–133; #3, #10–#15)  
Faltam: #11 valor ≤ 0 ou não finito, carteira sem meta, nenhum ativo elegível, aporte maior que o desbalanceamento; #13 LPA/VPA ≤ 0; #12 classe sem notas; #14 carregando/erro/vazio; #10 arquivo inválido e confirmação de “Desfazer”; #3 excluir carteira padrão/com lançamentos e lista vazia; push negado pelo SO; patrimônio zero / TWR indefinido.  
Correção: Uma linha por estado, com copy em tom terminal e cor neutra (não coral) quando não for erro.

**[Rubric · Cobertura de referências visuais]** R-M7 — Mock de IA recomenda, e o rodapé da IA e da sugestão não está definido (§ `mockups/inicio-mobile-dark.png`; EXPERIENCE.md L81, L106; DESIGN.md L419, L422)  
O card de IA do mock diz “Considere direcionar os próximos aportes…”, contra a regra da Voice. O `ai-insight-card` exige “rodapé regulatório” sem texto definido, e o `regulatory-footnote` não cobre IA nem #11.  
Correção: Registrar a divergência em DESIGN L296, definir o rodapé da IA e da #11 e estender a regra do `regulatory-footnote`; a lente regulatória confirma o texto.

**[Rubric · Cobertura de referências visuais]** R-M8 — Escopo do seletor global no mobile ambíguo; mock sem o chip de titular (§ EXPERIENCE.md L39; DESIGN.md L376; memlog L29; `mockups/inicio-mobile-*.png`)  
Não se sabe se o seletor do Início persiste e filtra Lançamentos e Análises no mobile. O mock mostra só “Todas as carteiras”, sem o chip de titular decidido no memlog, e a divergência não está registrada.  
Correção: Declarar se o seletor mobile é global (com indicador nas outras abas) ou local ao Início e registrar a ausência do chip como defeito do mock.

**[Rubric · Aderência de forma]** R-M6 — Regra “sem modal sobre modal” conflita com os fluxos (§ EXPERIENCE.md L41, L143, L103, L141, L91, L132, L97)  
Excluir de dentro do editor, escolher 2º CPF no editor (dispara convite #16) ou escolher carteira/CPF por bottom sheet a partir do editor geram dois níveis de modal.  
Correção: Definir a exceção (confirmação e convite substituem o editor preservando o rascunho) ou tornar o editor mobile uma rota de tela cheia; registrar no memlog.

**[Acessibilidade]** A-M1 — Barras não destacadas de Renda recebida abaixo de 3:1 — 1.4.11 (§ `colors.data-neutral(-light)`, `components.bar-chart`)  
1,74–1,87 no dark e 1,32–1,43 no light; a altura das barras é a informação. (Mesmo achado que R-B2, aqui como major.)  
Correção: Dark #5A6878, light #94A3B8 ou mais escuro com ≥3:1; alternativa: valor sobre cada barra ou tabela.

**[Acessibilidade]** A-M2 — Renda Fixa × Internacional se confundem em protanopia e deuteranopia — 1.4.1 (§ `data-renda-fixa*`, `data-internacional*`, `allocation-bar`)  
ΔE00 cai para 5,3 (dark, protan) e 5,7 (light, deutan). Trocar o matiz não resolve: a separação tem de vir da luminância.  
Correção: Dark: Intl #C4B5FD; light: RF #1D4ED8 + Intl #8B5CF6. Ordem fixa, barra exposta como lista semântica e hover/foco com nome e percentual no web.

**[Acessibilidade]** A-M3 — Estado selecionado indicado só por tint de baixo contraste e matiz — 1.4.1, 1.4.11, 4.1.2 (§ `nav-item-active`, `segmented-control`, `filter-chip`)  
Fill ≤1,33, borda 30% ≤1,93, texto accent vs muted 1,82; em deuteranopia accent e muted quase se igualam. O chip ativo perde a borda ≥3:1 que o próprio spine exige.  
Correção: Indicador sólido de 2–3 px em `accent` ou peso 600 + ícone preenchido; manter borda sólida no chip ativo; `selected: true` em `Semantics`.

**[Acessibilidade]** A-M4 — Flutter web não expõe semântica por padrão — 1.3.1, 4.1.2, 2.1.1 (§ EXPERIENCE.md Foundation, Responsive & Platform)  
Sem `ensureSemantics()`, a árvore só existe após o usuário ativar um botão invisível; o renderer canvas ignora user stylesheets e zoom de texto.  
Correção: Chamar `ensureSemantics()` no boot, testar com NVDA/VoiceOver/teclado, fazer a landing em HTML/CSS estático e validar zoom 200%/400%.

**[Acessibilidade]** A-M5 — Bottom-nav com 5 rótulos não cabe em 360 px, e o fallback viola a escala de fonte — 1.4.4, 2.5.3 (§ DESIGN.md Layout; EXPERIENCE.md Accessibility Floor)  
“Lançamentos” em mono 12 px ocupa ~82 px num slot de ~72 px. “Reduzir até o mínimo legível” anula a escala do sistema; “só ícone” tira o texto justamente de quem aumentou a fonte.  
Correção: Rótulo em 2 linhas ou Space Grotesk na nav; nunca reduzir abaixo do pedido; long-press com rótulo; nome acessível igual ao visível.

**[Acessibilidade]** A-M6 — Reflow com fonte grande: display-number, ledger-row e data-table — 1.4.4, 1.4.10 (§ `typography.display-number`, `ledger-row`, `data-table`)  
“R$ 1.284.530,12” a 200% ocupa ~600 px numa coluna de 328 px; badges colidem com o metadado; 7 colunas `nowrap` em mono não cabem.  
Correção: Regra de quebra do número (R$ numa linha, valor na seguinte), sem `FittedBox`; empilhar badges a partir de `textScaler` ≥ 1,3; data-table vira ledger-row ou rola com coluna “Ativo” fixa e foco de teclado.

**[Acessibilidade]** A-M7 — Alvos de toque abaixo de 44 px (alguns abaixo de 24 px) — 2.5.8 (§ `filter-chip`, `segmented-control`, `global-selector`, `lock-badge`, períodos, cabeçalho ordenável, `sync-status`)  
Só botões, FAB e input têm `minHeight`; nos mocks, chips e badges medem ~20–24 pt.  
Correção: `minHeight: {spacing.touch-target}` em todos os interativos, `lock-badge` não interativo ou com alvo de 44 px, espaçamento ≥8 px entre alvos.

**[Acessibilidade]** A-M8 — Foco: anel `accent` some em botões `accent` e fica encoberto — 2.4.7, 2.4.11 (§ EXPERIENCE.md Accessibility Floor; `button-primary`, FAB, bottom-nav, topbar)  
Anel accent sobre fill accent é invisível; no light a troca de borda do input no foco dá 1,15; o FAB cobre o último item.  
Correção: Token de foco: anel 2 px `{colors.text}` com offset de 2 px na cor do fundo; `ensureVisible` com inset da nav/FAB/topbar; esconder o FAB quando o foco estiver na última linha.

**[Acessibilidade]** A-M9 — Gestos sem alternativa e conteúdo só em hover/toque — 2.5.7, 2.1.1, 1.4.13 (§ `line-chart`, pull-to-refresh, bottom sheet, long-press, FAB)  
A tabela alternativa ao gráfico só existe no web; no mobile, quem não arrasta ou usa leitor de tela não chega aos pontos.  
Correção: Gráfico como `Semantics` ajustável e “Ver como tabela” no mobile; botão Atualizar; botão Fechar no sheet; ação “Selecionar”; FAB alcançável por foco; tooltips dispensáveis com Esc.

**[Acessibilidade]** A-M10 — Mensagens de status não anunciadas — 4.1.3 (§ EXPERIENCE.md State Patterns)  
Recalculando, progresso de importação, “Carteira consolidada”, “Sem conexão”, banners e “Atualizado dd/mm hh:mm” mudam sem anúncio; “valor em text-muted” é só cor.  
Correção: `SemanticsService.announce`/live region polite para recálculo, etapas de importação, resultado e conexão; estado semântico “valor sendo recalculado”.

**[Acessibilidade]** A-M11 — Pronúncia de dados financeiros sem especificação — 1.3.1, 3.1.1 (§ `ledger-row`, `type-pill`, `micro-label`, `data-table`)  
“18/03”, “100 × R$ 36,40”, “•***.123”, DIV/JCP/REND, CAIXA ALTA real e tickers como “HGLG11” são lidos errado.  
Correção: Formatador semântico único: “18 de março”, “100 a 36 reais e 40 centavos”, “CPF final 123”, siglas por extenso, ticker soletrado + número por extenso, caixa alta só visual, `locale: pt-BR`.

**[Regulatório]** G-M1 — Disclaimer longe do número e ausente nas superfícies analíticas (§ DESIGN.md Regulatory footnote; `inicio-mobile-dark.png`, `carteira-lancamentos-mobile-light.png`, `landing-dark.png`)  
O contraste passa; falta proximidade e destaque (CDC arts. 6º III, 31; boa prática ANBIMA). “Não realiza recomendação” só existe na landing, não onde o risco é maior.  
Correção: ⓘ ao lado de todo percentual de rentabilidade; `regulatory-banner` fixo em Graham, Cerrado, Kerno IA e Simulação; avisos logo abaixo do hero da landing; footnote em `body-sm` em vez de mono.

**[Regulatório]** G-M2 — Benchmark com escopo diferente (TWR sem RF vs CDI), “Alpha” e IBOV sem fonte [JURÍDICO] (§ `dashboard-web-dark.png`, `inicio-mobile-dark.png`, `landing-dark.png`; PRD FR-7.2)  
Carteira sem renda fixa comparada ao CDI induz a erro (CDC art. 37 §1º); “Alpha” é só uma subtração; a landing mostra variação de Tesouro IPCA+ que o produto não calcula; benchmarks sem fonte, período ou data.  
Correção: “Diferença vs CDI”, rótulo “Rentabilidade 12M (sem renda fixa)”, legenda com fonte e período, diferença só em períodos ≥12 meses, tirar a variação do Tesouro e validar licença de índice B3.

**[Regulatório]** G-M3 — Afirmações da landing sem lastro ou exageradas (§ `mockups/landing-*.png`)  
“74% das linhas são proventos — o Kerno lança todos” generaliza o extrato de um usuário e é falso (RF, poupança, frações são manuais). “Migração em < 1 tarde” e “sem perder precisão” contradizem FR-1.12/FR-1.13. “Precisão de um terminal” + “LIVE · B3” sugere tempo real.  
Correção: Reescrever com escopo real (“proventos de ações, FIIs e ETFs”), sem “<”, hero “organizado com rigor de terminal” e número só com base amostral documentada.

**[Regulatório]** G-M4 — Rentabilidade fictícia na publicidade sem marcação de “ilustrativo” (§ Mockup do hero da landing)  
Desempenho em peça publicitária sem aviso de ficção pode ser lido como resultado obtido (CDC art. 37); tickers reais com variação inventada expõem terceiros.  
Correção: Selo “DADOS ILUSTRATIVOS” e legenda; preferir variações neutras ou tickers “ATIVO A/B/C”.

**[Regulatório]** G-M5 — “LIVE · B3” e “B3 / CVM Sync · ONLINE” sugerem tempo real e vínculo institucional [JURÍDICO] (§ Hero da landing; DESIGN.md `sync-status`; `dashboard-web-dark.png`)  
Nome de regulador e bolsa num selo “ONLINE” sugere endosso; “LIVE” sugere cotação em tempo real; o aviso de atraso intradiário da revisão anterior não foi herdado.  
Correção: “Agenda de mercado · Atualizada …” com fontes ao tocar e “Cotações com atraso” durante o pregão; “LIVE · B3” → “EXEMPLO”.

**[Regulatório]** G-M6 — Consentimento de menores citado, mas sem superfície [JURÍDICO] (§ EXPERIENCE.md UJ-4 passo 2, #15; PRD FR-2.5, NFR-7)  
LGPD art. 14 exige consentimento específico e em destaque do responsável; o spine não diz onde, quando nem com que texto. A landing promete “educação dos filhos”.  
Correção: Sheet de 1 nível em #15 e na atribuição de CPF da importação, com checkbox, link explicativo, versão e UTC; aviso ao completar 18 anos.

**[Regulatório]** G-M7 — Push com valores e dados de terceiros na tela bloqueada (§ EXPERIENCE.md Voice and Tone, UJ-2, UJ-5, #17; PRD F8)  
O push semanal soma a renda de todos os CPFs, inclusive cônjuge e menores, e aparece na tela bloqueada (LGPD art. 46).  
Correção: Padrão sem valor; opção “Mostrar valores nas notificações” desligada; tela de contexto antes do pedido do SO; regra de que push nunca contém oferta.

**[Regulatório]** G-M8 — Transparência da IA e fluxo de dados ao provedor não especificados [JURÍDICO] (§ EXPERIENCE.md #14, `ai-insight-card`)  
O usuário não é informado de que o texto é gerado por IA nem se dados da carteira, inclusive de terceiros e menores, vão a provedor externo (LGPD arts. 6º VI, 33).  
Correção: Pill “GERADO POR IA”, aviso no primeiro uso, prompt só com percentuais e metas (sem PII) e toggle “Usar Kerno IA” em Perfil.

**[Regulatório]** G-M9 — Landing sem identificação do fornecedor e cadastro sem aceite de Termos/Privacidade (§ Rodapé de `landing-dark.png`; UJ-1 passo 1)  
Decreto 7.962/2013 art. 2º exige razão social, CNPJ, endereço e contato; o aceite no cadastro (Critical na revisão anterior) não foi reespecificado.  
Correção: Rodapé com dados do fornecedor e canal do titular; linha de aceite abaixo do CTA OAuth com versão e UTC.

### Médio (0)

Nenhum.

### Baixo (29)

**[Rubric · Cobertura de fluxos]** R-m1 — UJ-2: clímax deslocado (§ EXPERIENCE.md L176–179)  
O passo 2 abre o detalhe da renda da semana, mas o clímax descreve o card do Início, que não está na tela.  
Correção: Colocar o clímax no detalhe (#9) com o total em `display-number` e o comparativo da semana; citar o card do Início como desdobramento.

**[Rubric · Completude de tokens]** R-m2 — Chaves de tipografia fora do spec (§ DESIGN.md L89, L95, L101, L108)  
`fontFeature` e `textTransform` não são chaves admitidas pelo design-md-spec.  
Correção: Mover `tnum` e caixa alta para a prosa de Typography ou confirmar que o lint e os consumidores aceitam as chaves.

**[Rubric · Completude de tokens]** R-m8 — Cores não decididas que afetam implementação (§ DESIGN.md L176, L401, L406; Open Q1)  
Evento em âmbar = FIIs (Open Q1) e séries CDI/IBOV sem token (`[ASSUMPTION]`).  
Correção: Tokenizar `series-benchmark-1/2` e resolver a Open Q1 no memlog antes de finalizar.

**[Rubric · Completude de tokens]** R-m9 — Valores sem token (§ DESIGN.md L384, L420)  
Sombra light `rgba(17,24,39,.12)` e estados âmbar/coral do `sync-status` não têm token.  
Correção: Adicionar `components.dropdown-menu.shadow-light` e `sync-status.dot-warn/dot-error`.

**[Rubric · Cobertura de componentes]** R-m6 — Tags e agrupamento sem superfície (§ EXPERIENCE.md L48; PRD FR-2.6, FR-7.3)  
Não há controle de agrupamento, filtro por tag em Lançamentos nem lugar para gerir tags.  
Correção: Especificar o controle de agrupamento e onde as tags são geridas, ou registrar como Open Question.

**[Rubric · Cobertura de componentes]** R-m7 — Componentes de DESIGN sem regra comportamental (§ EXPERIENCE.md Component Patterns; DESIGN.md `bar-chart`, `card`, `ticker`, `button-secondary`, `dropdown-menu`)  
Não se sabe se tocar num mês do `bar-chart` leva ao #9 nem se tocar no `ticker` abre o ativo.  
Correção: Acrescentar linhas curtas em Component Patterns.

**[Rubric · Cobertura de estados]** R-m11 — Volume de `[ASSUMPTION]` e Open Questions não triados (§ EXPERIENCE.md (13 tags), DESIGN.md (10 tags))  
Persistência do seletor, badge da nav, comportamento offline, momento do pedido de push, prioridade de colunas e override de tema seguem em aberto.  
Correção: Triar no Finalize; offline e momento do pedido de push bloqueiam fase, o resto vai para o memlog.

**[Rubric · Cobertura de referências visuais]** R-m4 — Mock da carteira (light) diverge sem registro (§ `mockups/carteira-lancamentos-mobile-light.png`; EXPERIENCE.md L98; DESIGN.md L409, L435)  
“Editado por você” aparece num lançamento Manual (o spine fala de importado/automático), a linha 3 do ITUB4 quebra e o FAB tem “+” duplicado (já registrado).  
Correção: Registrar (a) e (b) em DESIGN L296 e decidir no memlog se manual editado recebe a trava.

**[Rubric · Disciplina de herança]** R-m3 — Terminologia inconsistente (§ DESIGN.md L406, L416, L419; EXPERIENCE.md L39; mocks)  
“Todos os CPFs” × “Todos os titulares”; “Análise por IA” × “Kerno IA”; type-pill “Evento corporativo” × rótulo “Desdobramento” no mock.  
Correção: Fixar um termo por conceito (glossário “Titular/CPF”) e declarar que o type-pill mostra o subtipo do evento.

**[Rubric · Disciplina de herança]** R-m5 — Foundation × IA (§ EXPERIENCE.md L20 × L29–37)  
“Mesma IA em app e web” contradiz a tabela, em que Proventos e Importar mudam de lugar.  
Correção: Reescrever como “mesmas superfícies; navegação difere (ver tabela)”.

**[Rubric · Aderência de forma]** R-m10 — Seção “Inspiration & Anti-patterns” ausente, embora acionada (§ memlog L12–13; EXPERIENCE.md L143)  
O memlog registra direções rejeitadas (A Warm Stone, C Private-Banking, D Swiss) e o Kinvo como referência competitiva; a lista “Banidos” cobre só parte disso.  
Correção: Criar a seção curta com o que foi rejeitado e por quê, e o que não copiar do Kinvo.

**[Acessibilidade]** A-m1 — Margens estreitas no light — 1.4.3 (§ `pill-tinted` light)  
`info-light` (4,58) e `accent-text-light` em 15% (4,60) passam por menos de 0,1.  
Correção: Fixar fill exatamente 10% no light, nunca sobre `hairline`; considerar `info-text-light` #035A8A.

**[Acessibilidade]** A-m2 — Lacunas de 1.4.1 em pontos menores (§ bar-chart (mês corrente), `sync-status`, links da Kerno IA)  
Mês corrente marcado só pela cor; estados do sync só pela cor do ponto; links em `info`/`accent` no meio do texto.  
Correção: Peso 600 ou rótulo “atual”; texto “ATRASADO”/“FALHA”; sublinhar links; realces não podem carregar significado sozinhos.

**[Acessibilidade]** A-m3 — Âmbar com significados sobrepostos — 1.4.1 (§ Paleta; Open Q1)  
Âmbar = FIIs = evento corporativo = “Editado por você” = sync atrasado.  
Correção: Cadeado com borda no lock-badge e evitar âmbar em evento, ou documentar âmbar como “atenção/neutro”.

**[Acessibilidade]** A-m4 — Séries de comparação do line-chart (§ `mockups/dashboard-web-dark.png`)  
O mock desenha o IBOV como linha sólida; o spine pede tracejado.  
Correção: Fixar traços distintos (sólido, pontilhado, tracejado longo), legenda com o traço e ≥3:1 por série.

**[Acessibilidade]** A-m5 — Movimento residual — 2.2.2 (§ Skeleton, FAB, gráfico)  
Shimmer, slide do FAB e animação de entrada do gráfico não estão cobertos por “Reduzir movimento”.  
Correção: Skeleton estático, FAB sem slide e gráfico sem animação com `disableAnimations`; nada em loop >5 s.

**[Acessibilidade]** A-m6 — Ajuda consistente no mobile — 3.2.6 (§ Perfil; landing)  
O web tem “?” na topbar; o mobile e a landing não definem onde fica a ajuda.  
Correção: “Ajuda e suporte” em Perfil, na mesma posição, e o mesmo link no rodapé da landing e do web.

**[Acessibilidade]** A-m7 — Autenticação acessível — 3.3.8 (§ Spines (login/cadastro ausentes); Open Q2)  
Login e cadastro não estão descritos.  
Correção: Sem teste cognitivo (nem “digite o nome para excluir” sem colar), gerenciador de senhas e passkeys, fallback por PIN do SO se houver biometria.

**[Acessibilidade]** A-m8 — Hierarquia e semântica de títulos e regiões — 1.3.1, 2.4.6 (§ EXPERIENCE.md Accessibility Floor)  
Cards com título precisam ser cabeçalhos semânticos; o web precisa de landmarks; o rodapé regulatório não pode ser `ExcludeSemantics`.  
Correção: Especificar no Accessibility Floor.

**[Acessibilidade]** A-m9 — Hero da landing: mockup do terminal — 1.1.1 (§ `mockups/landing-*.png`)  
Tabela, KPIs e gráfico falsos (“LIVE · B3”) seriam lidos como dados reais.  
Correção: Imagem decorativa com alt curto e elementos internos fora da árvore acessível.

**[Acessibilidade]** A-m10 — Alto contraste do sistema (§ `MediaQuery.highContrast`, `forced-colors`)  
Não há variante para “Aumentar contraste” nem para forced-colors.  
Correção: Opcional: `hairline` = `control-border`, `text-muted` = `text`, pills 20% com texto `text`.

**[Regulatório]** G-m1 — Frase de rentabilidade passada fora do padrão de mercado (§ `regulatory-footnote`)  
A redação diverge da consagrada.  
Correção: “Rentabilidade passada não é garantia de rentabilidade futura.”

**[Regulatório]** G-m2 — Diagnóstico inconsistente e fora de contexto (§ `inicio-mobile-dark.png` × `dashboard-web-dark.png`)  
Mobile diz “3 p.p.”, web diz “+4,0 p.p.” para o mesmo cenário; ambos com “Todas as carteiras” citam a meta de Aposentadoria (contra FR-3.4).  
Correção: Com “Todas”, pedir para escolher uma carteira; número com uma casa e meta explícita.

**[Regulatório]** G-m3 — “Aderência ao plano/alvo” sem definição (§ Início, dashboard)  
Métrica proprietária pode ser lida como nota de qualidade da carteira.  
Correção: ⓘ com a definição e rótulo “Aderência à sua meta”.

**[Regulatório]** G-m4 — Renda recebida bruta ou líquida não informada (§ Card Renda recebida, push, landing)  
JCP tem IR retido; somar bruto e líquido sem dizer compromete a informação clara.  
Correção: Micro-label “LÍQUIDA DE IR RETIDO” (ou “BRUTA”), coluna “IR retido” no detalhe; decidir no PRD.

**[Regulatório]** G-m5 — CPF mascarado só no mock (§ DESIGN.md Ledger row; seletor e sheet de titulares)  
Não há padrão de máscara definido.  
Correção: Padrão “•••.•••.•••-23” em toda a UI e leitores de tela; CPF completo só na edição, atrás de “Mostrar”.

**[Regulatório]** G-m6 — Convite para o plano pago sem informações obrigatórias de oferta (§ #16)  
Faltam preço, periodicidade, renovação e cancelamento antes do CTA (CDC art. 31; Decreto 7.962 art. 4º).  
Correção: Microcopy com preço, renovação automática e caminho de cancelamento.

**[Regulatório]** G-m7 — Ano do copyright e versão expostos (§ Landing (“© 2025”); dashboard (“Kerno Terminal v2.4”))  
Copyright desatualizado e nome de design system como marca pública.  
Correção: Copyright dinâmico e “Kerno” no rodapé.

**[Regulatório]** G-m8 — Diagrama do Cerrado: “Avalie governança, lucros consistentes…” (§ Card da landing)  
Sugere, levemente, que o Kerno avalia empresas.  
Correção: “Dê notas aos seus ativos com critérios que você escolhe… e transforme-as em metas de alocação.”

## Notas mecânicas

- Severidade dos revisores (blocker/major/minor) mapeada para critical/high/low; majors foram todos classificados como high e minors como low. Os IDs (R- rubric, A- acessibilidade, G- regulatório) apontam para os arquivos de origem.
- Sobreposições entre revisores: R-B1 = A-B1 (origin-badge); R-B2 ≈ A-M1 (`data-neutral`, crítico no rubric por violar decisão do memlog, high na acessibilidade); R-M7 ≈ G-B1 (copy recomendatório da IA). Contados separadamente nas contagens.
- Frontmatter de DESIGN.md em `status: draft`; não há Mermaid nos spines.
- `components.type-pill` mistura sufixos (`compra-light-text`, `evento-light-text`) num padrão diferente de `lock-badge.text-light` e `origin-badge.foreground-light`.
- `typography.headline` cita “escala maior na landing” (DESIGN L359), mas não há token para o headline da landing.
- Memlog L19 (WCAG 2.2 AA) violado em R-B1 e R-B2; memlog L29 (chip de titular no Início) não refletido nos mocks e não registrado. `info-light` #0369A1 vem de B6 — aceitável, mas vale registrar a procedência.
- Contraste por amostragem: `control-border` dark 3,40:1 ✓; origin-badge dark 4,40:1 ✗; `data-neutral` 1,7:1 (dark) e 1,4:1 (light) ✗.

## Arquivos dos revisores
- `review-rubric.md`
- `review-accessibility.md`
- `review-regulatory.md`
