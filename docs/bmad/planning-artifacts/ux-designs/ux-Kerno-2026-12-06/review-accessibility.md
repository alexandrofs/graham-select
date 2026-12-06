---
title: Revisão de acessibilidade — Kerno Terminal (WCAG 2.2 AA)
reviewed: docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/ (DESIGN.md, EXPERIENCE.md, .memlog.md, mockups/*.png)
date: 2026-12-06
lens: acessibilidade (Reviewer Gate do bmad-ux)
floor: WCAG 2.2 AA · texto 4,5:1 · UI/gráficos 3:1 · alvos ≥ 44 px (escolha do produto; 2.5.8 AA exige 24 × 24) · escala de fonte do sistema · dark + light seguindo o SO
summary: 2 blockers · 11 majors · 10 minors
---

# Revisão de acessibilidade — Kerno Terminal

## Método

- **Contraste recalculado por script** (luminância relativa WCAG 2.x) para todos os tokens de texto, marca e controle sobre `canvas`, `surface` e `hairline`, nos dois temas. As pills tingidas foram compostas por alpha (fill 10% e 15%, borda 25% e 30%) sobre `canvas` e `surface` antes do cálculo.
- **Daltonismo:** simulação Machado et al. 2009 (severidade 1,0) para protanopia, deuteranopia e tritanopia; distância entre cores medida em CIEDE2000 (ΔE00). Abaixo de ~10, a distinção é difícil em marcas pequenas; abaixo de ~6, as cores se confundem.
- Leitura dos 8 mocks oficiais. Os spines prevalecem sobre os mocks, então só cito um mock quando ele mostra um risco que os spines não fecham.

### O que os spines já resolvem bem (não mexer)

Os números da tabela "Contraste" de `DESIGN.md` conferem com o recálculo, com diferença máxima de 0,05. Também estão bem resolvidos:

- O token `control-border` (3,4/3,2 dark; 4,2/4,6 light).
- As variantes `-text-light`.
- A regra "sinal sempre acompanha a cor".
- Os rótulos de texto nas type-pills.
- O resumo textual dos gráficos.
- O limite de transições em ≤ 200 ms com "Reduzir movimento".
- A regra "sem modal sobre modal".
- O formulário que não perde o que foi digitado no convite de plano, o que já atende 3.3.7.
- O upload por arrastar com seletor alternativo, o que já atende 2.5.7.
- A troca de tema ao vivo.

### Tabela de contraste recalculada (pontos relevantes)

| Par | Dark canvas / surface | Light canvas / surface | Veredito |
|---|---|---|---|
| `text-muted` sobre `hairline` (texto do **origin-badge**, `number-sm` 13 px) | **4,40** | 7,16 | ✗ dark |
| `data-neutral` (barras de Renda recebida) vs fundo | **1,87 / 1,74** | **1,32 / 1,43** | ✗ ambos (alvo 3:1) |
| `accent` vs `data-neutral` (barra destacada vs demais) | 5,42 | 3,69 | ✓ |
| `accent-light` #047857 como texto em pill 10% / 15% (canvas) | — | 4,25 / **3,97** | ✗: só passa com `accent-text-light` |
| `accent-text-light` em pill 15% canvas | — | 4,60 | ✓ (margem de 0,1) |
| `negative-light` em pill 10% / 15% canvas | — | 4,71 / **4,32** | ✓ / ✗: 15% proibido no light |
| `info-light` em pill 10% / 15% canvas | — | 4,58 / **4,26** | ✓ (margem de 0,08) / ✗ |
| `data-fiis-light` #B45309 como texto (canvas) | — | **4,46** | ✗: já restrito a marca ✓ |
| `data-cripto-light` #64748B como texto (canvas) | — | **4,22** | ✗: já restrito a marca ✓ |
| Fill de pill/nav ativa vs fundo (indicador de estado) | 1,12–1,33 | 1,12–1,30 | ✗ se for a única pista de estado |
| Borda de pill 30% (inclui filter-chip ativo e nav ativa) | 1,61–1,93 | 1,44–1,71 | ✗ para controle (regra do próprio spine pede ≥ 3:1) |
| `accent` vs `text-muted` (item ativo vs inativo) | 1,82 | 1,88 | só matiz |
| Foco: 2px `accent` vs 1px `control-border` (mudança de estado) | 2,98 | **1,15** | fraco no light (2.4.13, AAA) |
| `rf` dark sobre surface | 4,90 | — | ✓ (marca) |
| Segmentos adjacentes da allocation-bar entre si | 1,06–1,93 | 1,03–1,49 | só o gap de 2px separa |
| `accent` vs `negative` (luminância), deuteranopia | 1,18 | 1,10 | indistinguíveis sem sinal |

### Daltonismo — paleta de alocação (ΔE00 mínimo entre pares)

| Tema | Normal | Protanopia | Deuteranopia | Tritanopia |
|---|---|---|---|---|
| Dark atual | 12,4 (Intl × Cripto) | **5,3 (RF × Intl)** | 10,5 (RF × Intl) | 12,7 (Intl × Cripto) |
| Light atual | 13,5 (RF × Cripto) | 10,2 (RF × Intl) | **5,7 (RF × Intl)** | 11,0 (RF × Cripto) |
| Dark com Intl `#C4B5FD` (sugestão) | 13,8 | 13,4 | 12,9 | 13,6 |
| Light com RF `#1D4ED8` + Intl `#8B5CF6` (sugestão) | 15,3 | 9,4 | 13,2 | 10,8 |

Nas cores sugeridas, a razão de contraste sobre `canvas` e `surface` fica assim:

- **Intl `#C4B5FD`:** 10,5 e 9,8 (dark).
- **RF `#1D4ED8`:** 5,95 e 6,47 (light).
- **Intl `#8B5CF6`:** 3,76 e 4,09 (light).

Todas passam 3:1. Trocar o matiz de Internacional para rosa ou fúcsia não resolve: aparecem novas colisões com Ações BR, FIIs ou o coral `negative`. A separação deve vir da **luminância**.

---

## Blockers

### B1 — Texto do `origin-badge` reprova no dark (4,40:1)
- **Critério:** 1.4.3 Contraste (mínimo).
- **Local:** `DESIGN.md` → `components.origin-badge` (`fill: hairline`, `foreground: text-muted`, `number-sm` 13 px). Aparece em **toda** `ledger-row` ("Importado", "Manual", "Automático").
- **Problema:** `#7C8B9E` sobre `#1E2630` dá 4,40:1, abaixo de 4,5:1. A tabela de contraste do spine não lista esse par.
- **Correção:** escolher uma das três saídas:
  - Criar o token `badge-text` em `#8796A9`, com 5,07 sobre hairline e 6,42 sobre canvas.
  - Fazer o badge usar fill transparente com borda `hairline`, ficando `text-muted` sobre surface (5,18).
  - Subir `text-muted` globalmente para `#8292A5`, com 4,80 sobre hairline. Esta é a opção mais simples, mas reavalie a hierarquia visual.

  Acrescente o par à tabela de contraste.

### B2 — Valores negativos podem ser lidos como positivos por leitores de tela
- **Critério:** 1.3.1 Informações e relações; 1.4.1 Uso de cor; 4.1.2 Nome, função, valor.
- **Local:** `DESIGN.md` → Colors ("Sinal (`+`/`−`) sempre acompanha a cor") e `EXPERIENCE.md` → Accessibility Floor.
- **Problema:** o spine adota o sinal tipográfico `−` (U+2212). VoiceOver e TalkBack em pt-BR costumam ignorar esse sinal ou lê-lo em inglês ("minus"), e Flutter web o expõe tal qual. "−0,37%" vira "0,37 por cento". Em produto financeiro, isso inverte o significado.
- **Correção:**
  - Exigir `Semantics(label: ...)` gerado por um formatador único (Dart) que produza "menos 0,37 por cento" e "mais 14,2 por cento".
  - Proibir que o leitor leia o texto visual cru de qualquer número com sinal.
  - Cobrir o formatador com teste de unidade (+, −, zero, NaN mostrado como "indisponível").
  - Corrigir o exemplo do spine "R$ 1.284.530 reais e 12 centavos", que duplica a moeda. O certo é "1 milhão, 284 mil, 530 reais e 12 centavos".

---

## Majors

### M1 — Barras não destacadas de "Renda recebida" abaixo de 3:1
- **Critério:** 1.4.11 Contraste não textual.
- **Local:** `colors.data-neutral` / `data-neutral-light`, usado em `components.bar-chart`.
- **Problema:** o contraste fica em 1,74–1,87 no dark e 1,32–1,43 no light. A altura das barras é a informação, e o mock dark mostra um cinza mais claro que o token.
- **Correção:** subir o contraste do token. No dark, use algo como `#5A6878` (o mesmo `control-border`, 3,2–3,4) e mantenha `accent` como destaque, que ainda dá ≥ 1,6 contra ele mais o rótulo. No light, use `#94A3B8` ou mais escuro e confira ≥ 3:1. Alternativa: mostrar o valor sobre cada barra ou oferecer tabela.

### M2 — Renda Fixa × Internacional se confundem em protanopia e deuteranopia
- **Critério:** 1.4.1 Uso de cor, mais a meta do produto de "matiz claramente distinto".
- **Local:** paleta de dados (`data-renda-fixa*`, `data-internacional*`), `allocation-bar`, legenda.
- **Problema:** a distância cai para ΔE00 5,3 (dark, protan) e 5,7 (light, deutan). Na allocation-bar o segmento só é identificado pela cor; a legenda com nome resolve a identidade da classe, mas não diz qual segmento é qual.
- **Correção:** separar as duas classes por luminância (dark: Intl `#C4B5FD`; light: RF `#1D4ED8` + Intl `#8B5CF6`; valores na tabela acima). Além disso:
  - Manter a ordem fixa.
  - Expor a barra como lista semântica ("Ações BR 34 por cento, Renda Fixa 32 por cento…").
  - No web, mostrar no hover ou foco do segmento o nome da classe e o percentual.

### M3 — Estado selecionado indicado só por tint de baixo contraste e mudança de matiz
- **Critério:** 1.4.1; 1.4.11 (estado); 4.1.2.
- **Local:** `components.nav-item-active`, que vale para bottom-nav, sidebar e `segmented-control`, e `filter-chip` ativo.
- **Problema:** o fill de 10–15% contra o fundo dá ≤ 1,33. A borda de 30% dá ≤ 1,93. A troca de cor do texto (`accent` vs `text-muted`) dá 1,82. Em deuteranopia, accent e muted ficam quase iguais. O chip ativo ainda **perde** a borda ≥ 3:1 que o próprio spine exige para controles.
- **Correção:**
  - Acrescentar uma pista não cromática ao item ativo: indicador sólido de 2–3 px em `accent` (≥ 3:1) ou peso 600 no rótulo e ícone preenchido.
  - No filter-chip ativo, manter a borda em `control-border` ou `accent` sólido.
  - Expor `selected: true` em `Semantics`.

### M4 — Flutter web não expõe semântica por padrão (web desktop e talvez a landing)
- **Critério:** 1.3.1, 4.1.2 e 2.1.1 (praticamente tudo).
- **Local:** `EXPERIENCE.md` → Foundation (Flutter web) e Responsive & Platform. A tecnologia da landing não está definida.
- **Problema:** no Flutter web, a árvore de semântica só é gerada após o usuário ativar o botão invisível "Enable accessibility", ou se o app chamar `SemanticsBinding.instance.ensureSemantics()`. O renderer em canvas também ignora user stylesheets (1.4.12) e o zoom de texto do navegador.
- **Correção:**
  - Definir no spine que o web chama `ensureSemantics()` no boot.
  - Testar com NVDA, VoiceOver macOS e navegação só por teclado.
  - Fazer a **landing em HTML/CSS estático** (melhor para SEO, leitores de tela e 1.4.12) ou documentar a exceção.
  - Validar o zoom do navegador a 200% e 400% (1.4.4 e 1.4.10).

### M5 — Bottom-nav com 5 rótulos não cabe em 360 px nem a 100%, e o fallback viola a escala de fonte
- **Critério:** 1.4.4 Redimensionar texto; 2.5.3 Rótulo no nome; 1.3.1.
- **Local:** `DESIGN.md` → Layout (mobile) e `EXPERIENCE.md` → Accessibility Floor.
- **Problema:** "Lançamentos" em JetBrains Mono 12 px tem cerca de 82 px de largura, para cerca de 72 px de slot (360/5). O spine propõe "reduzir até o mínimo legível", o que anula a escala do sistema. No fallback "só ícone", a pessoa com baixa visão, que é quem aumenta a fonte, perde o texto.
- **Correção:**
  - Permitir rótulo em 2 linhas ou usar Space Grotesk na nav, que é mais estreita.
  - Nunca reduzir o tamanho abaixo do que o usuário pediu.
  - Quando houver fallback para ícone, oferecer rótulo por long-press (equivalente ao *Large Content Viewer* do iOS).
  - Manter o nome acessível igual ao rótulo visível.

### M6 — Reflow com fonte grande: display-number, ledger-row e tabelas densas
- **Critério:** 1.4.4; 1.4.10 Reflow (web); 1.3.2.
- **Local:** `typography.display-number`, `components.ledger-row` e `components.data-table`.
- **Problema:**
  - **Display-number:** "R$ 1.284.530,12" em 32 px a 200% ocupa cerca de 600 px em mono, mais que a coluna de 328 px. "Quebrar o card em mais linhas" não diz *onde* quebrar um número.
  - **Ledger-row:** os badges ficam alinhados à direita nas linhas 2–3 e colidem com o metadado; no mock light, "Editado por você" e "Manual" já disputam espaço a 100%.
  - **Data-table:** as 7 colunas `nowrap` em mono não cabem.
- **Correção:**
  - Display-number: definir a regra de quebra (prefixo "R$" numa linha e valor na seguinte; depois, quebra só entre grupos de milhar). Não usar `FittedBox` que reduz abaixo da escala.
  - Ledger-row: a partir de `textScaler` ≥ 1,3, empilhar os badges abaixo do metadado em linha própria.
  - Data-table: a partir de 1,3, ou com viewport ≤ 1023 px, virar `ledger-row` (já previsto para tablet). No desktop com zoom, rolagem horizontal com a coluna "Ativo" fixa é aceitável (exceção de 1.4.10 para tabelas de dados), mas a tabela precisa ter foco de teclado e rolar com o teclado.

### M7 — Alvos de toque abaixo de 44 px (e alguns abaixo de 24 px) em componentes interativos
- **Critério:** 2.5.8 Tamanho do alvo (mínimo, 24 × 24) e piso de produto de 44 px.
- **Local:** `components.filter-chip`, `segmented-control`, `global-selector`, `lock-badge` (interativo: "toque mostra explicação"), pill de período "12M" no hero, períodos "1M…MAX", cabeçalho ordenável de `data-table`, link "Simular aporte →", `sync-status`, checkbox da linha (web). Só botões, FAB e input têm `minHeight` no spine. Nos mocks, chips e badges medem cerca de 20–24 pt de altura.
- **Correção:**
  - Adicionar `minHeight: {spacing.touch-target}` (área de toque, que pode ser invisível com o visual compacto mantido) a todos esses componentes.
  - Fazer o `lock-badge` abrir a explicação por um alvo de 44 px (a linha inteira ou um botão de info) ou torná-lo não interativo, com a explicação no editor.
  - Garantir espaçamento ≥ 8 px entre alvos adjacentes.

### M8 — Foco: anel `accent` some em botões `accent` e o foco fica encoberto por elementos fixos
- **Critério:** 2.4.7 Foco visível; 2.4.11 Foco não encoberto (mínimo); 2.4.13 (AAA, como referência).
- **Local:** `EXPERIENCE.md` → Accessibility Floor ("anel em accent"); `button-primary`, `fab-lancamento`, `nav-item-active`; `bottom-nav`, FAB, topbar web, faixas "Recalculando…" e "Sem conexão".
- **Problema:**
  - Um anel `accent` sem afastamento é invisível sobre fill `accent`.
  - No light, a troca de borda do input no foco (`control-border` para `accent`) tem contraste de 1,15 entre os estados.
  - No mock, o FAB cobre o último badge da lista; com teclado ou switch, o item focado pode ficar sob o FAB ou a nav.
- **Correção:**
  - Definir um token de foco: anel de 2 px `{colors.text}` / `{colors.text-light}`, com afastamento (offset) de 2 px na cor do fundo, dando ≥ 3:1 em qualquer componente.
  - Usar `scrollPadding` ou `ensureVisible` com inset da bottom-nav, do FAB e da topbar.
  - Esconder o FAB quando o foco estiver na última linha.

### M9 — Gestos sem alternativa e conteúdo só em hover/toque no gráfico
- **Critério:** 2.5.7 Movimentos de arrastar; 2.1.1 Teclado; 1.4.13 Conteúdo em hover ou foco.
- **Local:**
  - `line-chart`: "toque/hover mostra data + valor"; o scrubbing é arrasto.
  - Pull-to-refresh.
  - Bottom sheet em tela cheia, que costuma fechar por arrasto.
  - Long-press para seleção múltipla.
  - FAB que "some ao rolar".
- **Problema:** a tabela alternativa existe só no web. No mobile, quem não arrasta ou usa leitor de tela não chega aos pontos.
- **Correção:**
  - Gráfico: expor o gráfico como `Semantics` ajustável (`onIncrease`/`onDecrease` percorre os pontos e lê "março de 2026, 1 milhão 284 mil reais") e oferecer "Ver como tabela" também no mobile.
  - Pull-to-refresh: botão "Atualizar" ou ação semântica.
  - Bottom sheet: botão "Fechar" visível.
  - Long-press: ação "Selecionar" no menu da linha ou `customSemanticsActions`.
  - FAB: manter alcançável por foco ou leitor mesmo escondido, ou oferecer "+ Lançamento" também no header.
  - Tooltips do web (nome truncado, valores): dispensáveis com `Esc`, com hover persistente e sem desaparecer sozinhos.

### M10 — Mensagens de status não anunciadas
- **Critério:** 4.1.3 Mensagens de status.
- **Local:** `EXPERIENCE.md` → State Patterns: "Recalculando carteira…", progresso de importação por etapa, "Carteira consolidada", "Sem conexão", erro local de card, banners de duplicata e pendência, "Atualizado dd/mm hh:mm".
- **Correção:**
  - Especificar `SemanticsService.announce` / live region (polite) para recálculo, progresso de importação (por etapa, sem anunciar cada %), resultado da importação e perda ou retorno de conexão. Erros locais de card também vão como polite.
  - Valores "em `text-muted` até concluir" precisam de estado semântico ("valor sendo recalculado"), não só da mudança de cor.

### M11 — Pronúncia de dados financeiros sem especificação
- **Critério:** 1.3.1; 3.1.1/3.1.2 Idioma; 2.4.6.
- **Local:** `EXPERIENCE.md` → Accessibility Floor; `ledger-row`, `type-pill`, `micro-label`, `data-table`.
- **Problema:** sem rótulos semânticos dedicados, estes formatos são lidos de forma errada:
  - `18/03` é lido como "18 barra 03" ou como fração.
  - `100 × R$ 36,40` é lido como "100 multiplication sign".
  - CPF `•***.123` é lido como "asterisco asterisco…".
  - DIV / JCP / REND são lidos como siglas soltas.
  - O texto do `micro-label` vem em CAIXA ALTA real; o VoiceOver soletra palavras curtas em caixa alta ("REND", "VS").
  - Os tickers ficam ambíguos: soletrar "P E T R 4" está certo, mas "HGLG11" precisa ler "H G L G 11", não "H G L G 1 1".
- **Correção:** criar o formatador semântico único (o mesmo de B2), com estas regras:
  - Datas: "18 de março".
  - Quantidade × preço: "100 a 36 reais e 40 centavos".
  - CPF: "CPF final 123".
  - DIV → "Dividendos"; JCP → "Juros sobre capital próprio"; REND → "Rendimentos".
  - Ticker: letras soletradas mais número por extenso.
  - Caixa alta aplicada só visualmente (`textTransform`), com o texto-fonte em caixa normal.
  - `locale: pt-BR` declarado na semântica. No web, `lang="pt-BR"`.

---

## Minors

### m1 — Margens estreitas no light
- **Critério:** 1.4.3.
- **Local:** `pill-tinted` light.
- **Problema:** `info-light` (4,58) e `accent-text-light` em fill 15% (4,60) passam por menos de 0,1. Qualquer arredondamento do Flutter, fill sobre `hairline` ou opacidade extra reprova.
- **Correção:** fixar no spine que no light a pill usa fill **exatamente 10%**, nunca sobre `hairline`; considerar `info-text-light` `#035A8A`.

### m2 — Lacunas de 1.4.1 em pontos menores
- **Critério:** 1.4.1.
- **Local e correção:**
  - Mês corrente no bar-chart, hoje marcado só pela cor `accent` e pelo rótulo `accent`: adicionar peso 600 ou o rótulo "atual".
  - Estados não-ok do `sync-status`: usar texto explícito ("ATRASADO", "FALHA"), não só a cor do ponto.
  - Links no texto da Kerno IA e "Simular aporte" em `info`/`accent` no meio de body: sublinhar.
  - "Realces" de números em `accent`/`info` no card de IA: não podem carregar significado sozinhos.

### m3 — Âmbar com significados sobrepostos
- **Critério:** 1.4.1 e consistência.
- **Problema:** âmbar = FIIs = evento corporativo = "Editado por você" = sync atrasado. O texto desambigua, mas a cor perde valor como pista (já é a Open Question 1).
- **Correção:** dar ao lock-badge o ícone de cadeado com borda e evitar âmbar em evento, ou documentar que âmbar é "atenção/neutro" e nunca dado de classe fora de gráfico.

### m4 — Séries de comparação do line-chart
- **Critério:** 1.4.1; 1.4.11.
- **Problema:** o mock web desenha o IBOV como linha sólida bege. O spine pede tracejado.
- **Correção:** fixar padrões de traço distintos (Carteira sólida, CDI pontilhado, IBOV tracejado longo), com legenda incluindo o traço e ≥ 3:1 para cada série.

### m5 — Movimento residual
- **Critério:** 2.3.3 (AAA, referência); 2.2.2 Pausar, parar, ocultar.
- **Problema:** o shimmer do skeleton, a animação do FAB ao rolar e uma eventual animação de desenho do gráfico não estão cobertos.
- **Correção:** com `MediaQuery.disableAnimations` / `prefers-reduced-motion`, usar skeleton estático, FAB sem slide (só aparece ou some) e gráfico sem animação de entrada. Nenhuma animação em loop com mais de 5 s.

### m6 — Ajuda consistente no mobile
- **Critério:** 3.2.6 Ajuda consistente.
- **Problema:** o web tem o "?" na topbar (mock). O mobile não define onde fica a ajuda ou o contato, e a landing não tem link de suporte.
- **Correção:** fixar um único ponto, por exemplo "Ajuda e suporte" em Perfil, na mesma posição relativa em todas as telas, e o mesmo link no rodapé da landing e do web.

### m7 — Autenticação acessível
- **Critério:** 3.3.8 Autenticação acessível (mínimo).
- **Problema:** os spines não descrevem login nem cadastro (o produto usa OAuth). A Open Question 2 cita desbloqueio biométrico.
- **Correção:**
  - Registrar que login, cadastro e qualquer confirmação destrutiva não exigem teste cognitivo: sem CAPTCHA de transcrição e sem "digite o nome da carteira para excluir", a menos que colar seja permitido.
  - Permitir gerenciador de senhas e passkeys.
  - Se houver biometria, sempre oferecer fallback por PIN do SO.

### m8 — Hierarquia e semântica de títulos e regiões
- **Critério:** 1.3.1; 2.4.6.
- **Problema:** cards com `title` precisam ser cabeçalhos semânticos (`Semantics(header: true)`). No web, também são necessários landmarks de navegação (sidebar), main e rodapé regulatório. Além disso, o rodapé regulatório em `number-sm` 13 px muted no fim da página deve ser alcançável e não `ExcludeSemantics`.
- **Correção:** especificar no Accessibility Floor.

### m9 — Hero da landing: mockup do terminal
- **Critério:** 1.1.1; 1.3.1.
- **Problema:** a tabela, os KPIs e o gráfico falsos do hero ("LIVE · B3") seriam lidos como dados reais.
- **Correção:** tratar o mockup como imagem decorativa com alt curto ("Exemplo da tela do Kerno com patrimônio consolidado") e ocultar os elementos internos da árvore acessível.

### m10 — Alto contraste do sistema
- **Critério:** boas práticas, além de 1.4.11.
- **Problema:** não há variante para "Aumentar contraste" (iOS) / `MediaQuery.highContrast` nem para `forced-colors` (o web em canvas não respeita).
- **Correção:** opcional — mapear `highContrast` para `hairline` igual a `control-border`, `text-muted` igual a `text` e fills de pill em 20% com texto `text`.

---

## Checklist para fechar a revisão

1. Corrigir B1 e B2 nos spines: token de badge e formatador semântico de números.
2. Acrescentar à tabela de contraste os pares origin-badge, data-neutral, estado ativo e foco.
3. Adicionar ao Accessibility Floor: token de foco com offset, `minHeight` de alvo em todos os interativos, `ensureSemantics()` no web, live regions, regras de reflow em `textScaler` ≥ 1,3 e alternativas a gestos.
4. Revalidar a paleta de dados com as luminâncias sugeridas (ou equivalentes) e repetir a simulação de CVD.
5. Testar em dispositivo: VoiceOver (iOS), TalkBack (Android), NVDA e VoiceOver no web, fonte do sistema a 200% e navegação só por teclado no web desktop.
